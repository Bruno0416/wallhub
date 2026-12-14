package io.github.bruno0416.app.shared.formatting

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val KIB = 1024L
private const val MIB = KIB * 1024
private const val GIB = MIB * 1024

private fun decimal(pattern: String, locale: Locale) =
    DecimalFormat(pattern, DecimalFormatSymbols.getInstance(locale))

/**
 * File size with locale decimals: bytes and KB as integers, MB and GB with one decimal
 * ("2.4 MB" / "2,4 MB"). Units are binary (1 MB = 1024 KB) like the platform file managers.
 */
fun formatFileSize(bytes: Long, locale: Locale = Locale.getDefault()): String {
    val value = bytes.coerceAtLeast(0)
    return when {
        value < KIB -> "${decimal("0", locale).format(value)} B"
        value < MIB -> "${decimal("0", locale).format((value / KIB.toDouble()).toLong())} KB"
        value < GIB -> "${decimal("0.0", locale).format(value / MIB.toDouble())} MB"
        else -> "${decimal("0.0", locale).format(value / GIB.toDouble())} GB"
    }
}

/**
 * Compact count: 999 -> "999", 12 400 -> "12.4k", 1 200 000 -> "1.2M". The decimal is dropped
 * when it is zero ("12k"). Values are truncated, not rounded up, so "999 999" is "999.9k".
 */
fun formatCompactCount(count: Long, locale: Locale = Locale.getDefault()): String {
    val value = count.coerceAtLeast(0)
    val (divisor, suffix) = when {
        value >= 1_000_000_000 -> 1_000_000_000L to "B"
        value >= 1_000_000 -> 1_000_000L to "M"
        value >= 1_000 -> 1_000L to "k"
        else -> return decimal("0", locale).format(value)
    }
    val tenths = value * 10 / divisor
    val whole = tenths / 10
    val fraction = tenths % 10
    val symbols = DecimalFormatSymbols.getInstance(locale)
    return if (fraction == 0L) "$whole$suffix" else "$whole${symbols.decimalSeparator}$fraction$suffix"
}

/** "3840 × 2160" (multiplication sign, no thousands separator). */
fun formatResolution(width: Int, height: Int): String = "$width × $height"

/** Day, abbreviated month and year in the locale: "3 Dec 2026" / "3 dic 2026". */
fun formatDate(
    epochMillis: Long,
    locale: Locale = Locale.getDefault(),
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val formatter = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    return formatter.format(Instant.ofEpochMilli(epochMillis).atZone(zone)).replace(".", "")
}
