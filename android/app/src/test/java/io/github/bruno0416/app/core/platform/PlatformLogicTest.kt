package io.github.bruno0416.app.core.platform

import io.github.bruno0416.app.core.model.ErrorKind
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformLogicTest {
    @Test
    fun secretRecordRoundTrips() {
        val iv = ByteArray(12) { it.toByte() }
        val ct = ByteArray(40) { (it * 3).toByte() }
        val (iv2, ct2) = SecretRecord.decode(SecretRecord.encode(iv, ct))!!
        assertArrayEquals(iv, iv2)
        assertArrayEquals(ct, ct2)
    }

    @Test
    fun secretRecordRejectsMalformed() {
        assertNull(SecretRecord.decode("garbage"))
        assertNull(SecretRecord.decode("v2:AA==:AA=="))
        assertNull(SecretRecord.decode("v1:***:AA=="))
    }

    @Test
    fun noSpaceFailuresMapToInsufficientSpace() {
        assertEquals(ErrorKind.InsufficientSpace, FailureClassifier.classify(IOException("write failed: ENOSPC (No space left on device)")))
        assertEquals(ErrorKind.InsufficientSpace, FailureClassifier.classify(RuntimeException("x", IOException("No space left on device"))))
        assertEquals(ErrorKind.StorageFailure, FailureClassifier.classify(IOException("denied")))
    }

    @Test
    fun networkStateRequiresValidatedInternet() {
        assertTrue(NetworkState.from(hasInternet = true, validated = true, notMetered = true).unmetered)
        assertFalse(NetworkState.from(hasInternet = true, validated = false, notMetered = true).online)
        assertFalse(NetworkState.from(hasInternet = true, validated = false, notMetered = true).unmetered)
        val cellular = NetworkState.from(hasInternet = true, validated = true, notMetered = false)
        assertTrue(cellular.online)
        assertFalse(cellular.unmetered)
    }

    @Test
    fun localeNormalizeKeepsSupportedLanguagesOnly() {
        assertEquals("es", LocaleController.normalize("es-MX"))
        assertEquals("en", LocaleController.normalize("en"))
        assertNull(LocaleController.normalize(null))
        assertNull(LocaleController.normalize(" "))
        assertNull(LocaleController.normalize("fr"))
        assertNull(LocaleController.normalize("!!"))
    }

    @Test
    fun screenSpecIsPortraitNormalised() {
        val spec = AndroidScreenSpecProvider.portrait(2400, 1080)
        assertEquals(1080, spec.widthPx)
        assertEquals(2400, spec.heightPx)
    }

    @Test
    fun onlyWebUrlsAreLaunchable() {
        assertTrue(AndroidExternalLinks.isWebUrl("https://wallhaven.cc/w/abc"))
        assertTrue(AndroidExternalLinks.isWebUrl(" http://example.com/x "))
        assertFalse(AndroidExternalLinks.isWebUrl("file:///etc/passwd"))
        assertFalse(AndroidExternalLinks.isWebUrl("intent://x#Intent;end"))
        assertFalse(AndroidExternalLinks.isWebUrl("https://"))
        assertFalse(AndroidExternalLinks.isWebUrl("not a url"))
    }
}
