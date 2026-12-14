package io.github.bruno0416.app.shared.formatting

import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormattersTest {
    private val en = Locale.forLanguageTag("en")
    private val es = Locale.forLanguageTag("es")

    @Test
    fun fileSizeUsesLocaleDecimals() {
        assertEquals("0 B", formatFileSize(0, en))
        assertEquals("512 B", formatFileSize(512, en))
        assertEquals("340 KB", formatFileSize(340 * 1024L, en))
        assertEquals("2.4 MB", formatFileSize((2.4 * 1024 * 1024).toLong(), en))
        assertEquals("2,4 MB", formatFileSize((2.4 * 1024 * 1024).toLong(), es))
        assertEquals("1.5 GB", formatFileSize((1.5 * 1024 * 1024 * 1024).toLong(), en))
        assertEquals("0 B", formatFileSize(-5, en))
    }

    @Test
    fun compactCountsTruncateAndDropZeroDecimal() {
        assertEquals("0", formatCompactCount(0, en))
        assertEquals("999", formatCompactCount(999, en))
        assertEquals("1k", formatCompactCount(1_000, en))
        assertEquals("12.4k", formatCompactCount(12_400, en))
        assertEquals("12k", formatCompactCount(12_000, en))
        assertEquals("999.9k", formatCompactCount(999_999, en))
        assertEquals("1.2M", formatCompactCount(1_200_000, en))
        assertEquals("12,4k", formatCompactCount(12_400, es))
        assertEquals("3.5B", formatCompactCount(3_500_000_000, en))
    }

    @Test
    fun resolutionUsesMultiplicationSign() {
        assertEquals("3840 × 2160", formatResolution(3840, 2160))
    }

    @Test
    fun dateIsLocalised() {
        val millis = ZonedDateTime.of(2026, 12, 3, 10, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
        assertEquals("3 Dec 2026", formatDate(millis, en, ZoneOffset.UTC))
        val spanish = formatDate(millis, es, ZoneOffset.UTC)
        assertTrue(spanish, spanish.startsWith("3 dic") && spanish.endsWith("2026"))
    }
}
