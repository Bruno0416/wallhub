package io.github.bruno0416.app.core.platform

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.security.spec.MGF1ParameterSpec
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

class SecretStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val alias = "secret_store_test_" + System.nanoTime()
    private val prefsName = "secret_store_test_prefs_" + alias
    private fun prefs() = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private fun store(legacy: LegacySecretSource? = null) =
        KeystoreSecretStore(context, legacy, keyAlias = alias, prefsName = prefsName)

    @Before
    fun clean() {
        prefs().edit().clear().commit()
    }

    @After
    fun cleanup() {
        prefs().edit().clear().commit()
        context.deleteSharedPreferences(prefsName)
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias) }
    }

    @Test
    fun roundTripAbsentOverwriteRemove() = runBlocking {
        val s = store()
        assertNull(s.get("wallhaven"))
        s.set("wallhaven", "key-one")
        assertEquals("key-one", s.get("wallhaven"))
        s.set("wallhaven", "key-two")
        assertEquals("key-two", s.get("wallhaven"))
        assertNull(s.get("other"))
        assertEquals("key-two", store().get("wallhaven"))
        s.remove("wallhaven")
        assertNull(s.get("wallhaven"))
    }

    @Test
    fun plaintextIsNotStoredAndToStringIsSafe() = runBlocking {
        val s = store()
        s.set("wallhaven", "SUPER-SECRET-VALUE")
        assertFalse(prefs().all.toString().contains("SUPER-SECRET-VALUE"))
        assertFalse(s.toString().contains("SUPER"))
    }

    @Test
    fun lostKeyIsTreatedAsAbsentAndCleared() = runBlocking {
        val s = store()
        s.set("wallhaven", "key-one")
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias)
        assertNull(s.get("wallhaven"))
        assertTrue(prefs().all.isEmpty())
        s.set("wallhaven", "key-new")
        assertEquals("key-new", s.get("wallhaven"))
    }

    @Test
    fun corruptRecordIsDropped() = runBlocking {
        prefs().edit().putString("secret.wallhaven", "junk").commit()
        assertNull(store().get("wallhaven"))
        assertFalse(prefs().contains("secret.wallhaven"))
    }

    @Test
    fun recordIsBoundToProviderId() = runBlocking {
        val s = store()
        s.set("wallhaven", "key-one")
        prefs().edit().putString("secret.other", prefs().getString("secret.wallhaven", null)).commit()
        assertNull(s.get("other"))
    }

    @Test
    fun importsSecretWrittenByFlutterSecureStorage() = runBlocking {
        val legacyAlias = context.packageName + ".FlutterSecureStoragePluginKeyOAEP"
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val dataPrefs = context.getSharedPreferences("FlutterSecureStorage", Context.MODE_PRIVATE)
        val keyPrefs = context.getSharedPreferences("FlutterSecureKeyStorage", Context.MODE_PRIVATE)
        assumeTrue("real Flutter key present; not touching it", !ks.containsAlias(legacyAlias))
        assumeTrue("real Flutter data present; not touching it", dataPrefs.all.isEmpty() && keyPrefs.all.isEmpty())
        val dataKey = "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBhIHNlY3VyZSBzdG9yYWdlCg_credential.wallhaven"
        try {
            // Reproduce what flutter_secure_storage 11.2.0 writes with default options.
            KeyPairGenerator.getInstance("RSA", "AndroidKeyStore").apply {
                initialize(
                    KeyGenParameterSpec.Builder(legacyAlias, KeyProperties.PURPOSE_DECRYPT or KeyProperties.PURPOSE_ENCRYPT)
                        .setDigests(KeyProperties.DIGEST_SHA256)
                        .setBlockModes(KeyProperties.BLOCK_MODE_ECB)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
                        .build(),
                )
            }.generateKeyPair()
            val aes = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val spec = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)
            val rsa = Cipher.getInstance("RSA/ECB/OAEPPadding", "AndroidKeyStoreBCWorkaround")
            rsa.init(Cipher.WRAP_MODE, ks.getCertificate(legacyAlias).publicKey, spec)
            val wrapped = rsa.wrap(SecretKeySpec(aes, "AES"))
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val gcm = Cipher.getInstance("AES/GCM/NoPadding")
            gcm.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aes, "AES"), GCMParameterSpec(128, iv))
            val payload = iv + gcm.doFinal("legacy-key".toByteArray())
            keyPrefs.edit().putString(
                "AESVGhpcyBpcyB0aGUga2V5IGZvciBhIHNlY3VyZSBzdG9yYWdlIEFFUyBLZXkK",
                Base64.encodeToString(wrapped, Base64.DEFAULT),
            ).commit()
            dataPrefs.edit().putString(dataKey, Base64.encodeToString(payload, 0)).commit()

            val s = store(FlutterSecureStorageLegacySource(context))
            assertEquals("legacy-key", s.get("wallhaven"))
            assertFalse(dataPrefs.contains(dataKey))
            assertEquals("legacy-key", store().get("wallhaven"))
        } finally {
            dataPrefs.edit().clear().commit()
            keyPrefs.edit().clear().commit()
            runCatching { ks.deleteEntry(legacyAlias) }
        }
    }
}
