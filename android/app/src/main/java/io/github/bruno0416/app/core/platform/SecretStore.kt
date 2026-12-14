package io.github.bruno0416.app.core.platform

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import io.github.bruno0416.app.core.model.ErrorKind
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Secure storage for provider credentials (ADR-0009). Values never reach logs, SQLite or Git.
 * [id] is the provider id; implementations never include it or the secret in exceptions.
 */
interface SecretStore {
    /** The stored secret, or null when absent or unrecoverable (Keystore key lost). */
    suspend fun get(id: String): String?
    suspend fun set(id: String, secret: String)
    suspend fun remove(id: String)
}

/** Pure encoding of the stored record: `v1:<base64 iv>:<base64 ciphertext+tag>`. */
internal object SecretRecord {
    private const val VERSION = "v1"

    fun encode(iv: ByteArray, ciphertext: ByteArray): String =
        "$VERSION:${Base64.getEncoder().encodeToString(iv)}:${Base64.getEncoder().encodeToString(ciphertext)}"

    /** Returns iv and ciphertext, or null for a malformed record. */
    fun decode(record: String): Pair<ByteArray, ByteArray>? {
        val parts = record.split(':')
        if (parts.size != 3 || parts[0] != VERSION) return null
        return try {
            Base64.getDecoder().decode(parts[1]) to Base64.getDecoder().decode(parts[2])
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}

/**
 * AES-256-GCM with a non-exportable AndroidKeyStore key. Ciphertext and IV live in the private
 * preferences file [PREFS_NAME]; the provider id is bound as AAD so records cannot be swapped.
 *
 * If the key is lost (restore to another device, OS update, lock-screen reset) or a record is
 * corrupt, the entry is treated as absent and cleared so the user simply re-enters it.
 *
 * [legacy] optionally imports a secret written by the previous Flutter app on first read.
 */
class KeystoreSecretStore(
    context: Context,
    private val legacy: LegacySecretSource? = null,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val keyAlias: String = KEY_ALIAS,
    prefsName: String = PREFS_NAME,
) : SecretStore {

    private val prefs = context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private val lock = Any()

    override suspend fun get(id: String): String? = withContext(io) {
        synchronized(lock) {
            readOwn(id) ?: importLegacy(id)
        }
    }

    override suspend fun set(id: String, secret: String) = withContext(io) {
        synchronized(lock) { write(id, secret) }
    }

    override suspend fun remove(id: String) = withContext(io) {
        synchronized(lock) {
            prefs.edit().remove(prefKey(id)).commit()
            legacy?.discard(id)
        }
        Unit
    }

    override fun toString(): String = "KeystoreSecretStore(redacted)"

    private fun prefKey(id: String) = "secret.$id"

    private fun readOwn(id: String): String? {
        val record = prefs.getString(prefKey(id), null) ?: return null
        val (iv, ciphertext) = SecretRecord.decode(record) ?: return dropEntry(id)
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, existingKey() ?: return resetAll(), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(id.toByteArray(Charsets.UTF_8))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            // Key invalidated or record tampered with: unrecoverable, treat as absent.
            resetAll()
        }
    }

    private fun write(id: String, secret: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        try {
            cipher.init(Cipher.ENCRYPT_MODE, existingKey() ?: createKey())
        } catch (e: GeneralSecurityException) {
            // Stale key that can no longer be used: replace it.
            deleteKey()
            cipher.init(Cipher.ENCRYPT_MODE, createKey())
        }
        cipher.updateAAD(id.toByteArray(Charsets.UTF_8))
        val encrypted = cipher.doFinal(secret.toByteArray(Charsets.UTF_8))
        val ok = prefs.edit().putString(prefKey(id), SecretRecord.encode(cipher.iv, encrypted)).commit()
        if (!ok) throw PlatformException(ErrorKind.StorageFailure, "secret_write_failed")
    }

    private fun importLegacy(id: String): String? {
        val source = legacy ?: return null
        val secret = source.read(id) ?: return null
        return try {
            write(id, secret)
            source.discard(id)
            secret
        } catch (e: Exception) {
            // Could not persist natively: keep the legacy entry for the next attempt.
            secret
        }
    }

    private fun dropEntry(id: String): String? {
        prefs.edit().remove(prefKey(id)).commit()
        return null
    }

    /** The key is gone or unusable: drop every record, they can no longer be decrypted. */
    private fun resetAll(): String? {
        prefs.edit().clear().commit()
        deleteKey()
        return null
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun existingKey(): SecretKey? = try {
        keyStore().getKey(keyAlias, null) as? SecretKey
    } catch (e: GeneralSecurityException) {
        null
    }

    private fun deleteKey() {
        runCatching { keyStore().deleteEntry(keyAlias) }
    }

    private fun createKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    companion object {
        const val PREFS_NAME = "secret_store"
        const val KEY_ALIAS = "secret_store_aes_v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128
    }
}
