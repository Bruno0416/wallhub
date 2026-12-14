package io.github.bruno0416.app.core.platform

import android.content.Context
import android.util.Base64
import java.security.KeyStore
import java.security.PrivateKey
import java.security.spec.MGF1ParameterSpec
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource

/** Read-once source of secrets left behind by a previous app version. */
interface LegacySecretSource {
    /** The legacy secret for [id], or null if absent or unreadable. Never throws. */
    fun read(id: String): String?

    /** Removes the legacy entry for [id] after a successful import. */
    fun discard(id: String)
}

/**
 * Reads provider keys written by the Flutter app through `flutter_secure_storage` 11.x with its
 * default options (RSA-OAEP wrapped AES-128-GCM key, no namespace, no biometrics). Same
 * applicationId, so the RSA key in AndroidKeyStore and the private prefs survive an in-place
 * update. Platform APIs only; layout verified against flutter_secure_storage 11.2.0:
 * - data prefs `FlutterSecureStorage`, entry `<PREFIX>_credential.<id>` = Base64(iv12 + ct + tag)
 * - wrapped AES key in prefs `FlutterSecureKeyStorage`, entry [WRAPPED_KEY_PREF]
 * - RSA key alias `<packageName>.FlutterSecureStoragePluginKeyOAEP`
 *
 * Any deviation (other algorithm markers, missing key) yields null: the user re-enters the key.
 */
class FlutterSecureStorageLegacySource(context: Context) : LegacySecretSource {
    private val app = context.applicationContext

    override fun read(id: String): String? = try {
        val data = app.getSharedPreferences(DATA_PREFS, Context.MODE_PRIVATE)
        val raw = data.getString(dataKey(id), null)
        val wrapped = app.getSharedPreferences(KEY_PREFS, Context.MODE_PRIVATE).getString(WRAPPED_KEY_PREF, null)
        if (raw == null || wrapped == null || !usesDefaultAlgorithms()) {
            null
        } else {
            val keyBytes = unwrapAesKey(Base64.decode(wrapped, Base64.DEFAULT))
            val payload = Base64.decode(raw, Base64.DEFAULT)
            decrypt(keyBytes, payload)
        }
    } catch (e: Exception) {
        null
    }

    override fun discard(id: String) {
        app.getSharedPreferences(DATA_PREFS, Context.MODE_PRIVATE).edit().remove(dataKey(id)).commit()
    }

    private fun dataKey(id: String) = "${PREFIX}_credential.$id"

    private fun usesDefaultAlgorithms(): Boolean {
        val config = app.getSharedPreferences("FlutterSecureStorageConfiguration:FlutterSecureStorage", Context.MODE_PRIVATE)
        val legacy = app.getSharedPreferences("FlutterSecureStorageConfiguration", Context.MODE_PRIVATE)
        val key = config.getString(ALGORITHM_KEY, null) ?: legacy.getString(ALGORITHM_KEY, null)
        val storage = config.getString(ALGORITHM_STORAGE, null) ?: legacy.getString(ALGORITHM_STORAGE, null)
        // Missing markers mean defaults (see the plugin's StorageCipherFactory).
        return (key == null || key == "RSA_ECB_OAEPwithSHA_256andMGF1Padding") &&
            (storage == null || storage == "AES_GCM_NoPadding")
    }

    private fun unwrapAesKey(wrapped: ByteArray): ByteArray {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val private = store.getKey("${app.packageName}.FlutterSecureStoragePluginKeyOAEP", null) as PrivateKey
        val spec = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)
        val cipher = try {
            Cipher.getInstance("RSA/ECB/OAEPPadding", "AndroidKeyStoreBCWorkaround")
        } catch (e: Exception) {
            Cipher.getInstance("RSA/ECB/OAEPPadding")
        }
        cipher.init(Cipher.UNWRAP_MODE, private, spec)
        return cipher.unwrap(wrapped, "AES", Cipher.SECRET_KEY).encoded
            ?: error("legacy key not extractable")
    }

    private fun decrypt(keyBytes: ByteArray, payload: ByteArray): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            javax.crypto.spec.SecretKeySpec(keyBytes, "AES"),
            GCMParameterSpec(128, payload, 0, IV_BYTES),
        )
        return String(cipher.doFinal(payload, IV_BYTES, payload.size - IV_BYTES), Charsets.UTF_8)
    }

    private companion object {
        const val DATA_PREFS = "FlutterSecureStorage"
        const val KEY_PREFS = "FlutterSecureKeyStorage"
        const val PREFIX = "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBhIHNlY3VyZSBzdG9yYWdlCg"
        const val WRAPPED_KEY_PREF = "AESVGhpcyBpcyB0aGUga2V5IGZvciBhIHNlY3VyZSBzdG9yYWdlIEFFUyBLZXkK"
        const val ALGORITHM_KEY = "FlutterSecureSAlgorithmKey"
        const val ALGORITHM_STORAGE = "FlutterSecureSAlgorithmStorage"
        const val IV_BYTES = 12
    }
}
