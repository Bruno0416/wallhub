package io.github.bruno0416.app.shared.colorpicker

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure colour math for the colour picker. Colours are `0xRRGGBB` ints (no alpha). No Android types.
 *
 * Hue is in degrees `[0, 360)`, saturation and value in `[0, 1]`.
 */
data class Hsv(val hue: Float, val saturation: Float, val value: Float)

/**
 * Resolves the provider colour closest to an `0xRRGGBB` colour. Backed by the Rust engine
 * (`color_nearest`) by the integration layer; the picker never implements colour matching.
 */
typealias NearestColourResolver = suspend (Int) -> Int?

object ColorMath {
    const val MAX_RGB: Int = 0xFFFFFF

    fun clamp01(x: Float): Float = if (x.isNaN()) 0f else x.coerceIn(0f, 1f)

    /** Wraps any angle into `[0, 360)`. */
    fun normaliseHue(degrees: Float): Float {
        if (degrees.isNaN() || degrees.isInfinite()) return 0f
        val r = degrees % 360f
        val wrapped = if (r < 0f) r + 360f else r
        return if (wrapped >= 360f) 0f else wrapped
    }

    fun red(rgb: Int): Int = (rgb shr 16) and 0xFF
    fun green(rgb: Int): Int = (rgb shr 8) and 0xFF
    fun blue(rgb: Int): Int = rgb and 0xFF

    fun rgb(r: Int, g: Int, b: Int): Int =
        (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    fun hsvToRgb(hue: Float, saturation: Float, value: Float): Int {
        val h = normaliseHue(hue).toDouble()
        val s = clamp01(saturation).toDouble()
        val v = clamp01(value).toDouble()
        val c = v * s
        val sector = h / 60.0
        val x = c * (1.0 - abs(sector % 2.0 - 1.0))
        val m = v - c
        val (r, g, b) = when (sector.toInt()) {
            0 -> Triple(c, x, 0.0)
            1 -> Triple(x, c, 0.0)
            2 -> Triple(0.0, c, x)
            3 -> Triple(0.0, x, c)
            4 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        return rgb(
            ((r + m) * 255.0).roundToInt(),
            ((g + m) * 255.0).roundToInt(),
            ((b + m) * 255.0).roundToInt(),
        )
    }

    fun hsvToRgb(hsv: Hsv): Int = hsvToRgb(hsv.hue, hsv.saturation, hsv.value)

    fun rgbToHsv(rgb: Int): Hsv {
        val r = red(rgb) / 255.0
        val g = green(rgb) / 255.0
        val b = blue(rgb) / 255.0
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        val hue = when {
            delta == 0.0 -> 0.0
            max == r -> 60.0 * (((g - b) / delta) % 6.0)
            max == g -> 60.0 * ((b - r) / delta + 2.0)
            else -> 60.0 * ((r - g) / delta + 4.0)
        }
        val saturation = if (max == 0.0) 0.0 else delta / max
        return Hsv(normaliseHue(hue.toFloat()), saturation.toFloat(), max.toFloat())
    }

    /** `#RRGGBB`, uppercase. Only the low 24 bits are used. */
    fun formatHex(rgb: Int): String {
        val digits = "0123456789ABCDEF"
        val v = rgb and MAX_RGB
        val sb = StringBuilder(7).append('#')
        for (shift in intArrayOf(20, 16, 12, 8, 4, 0)) sb.append(digits[(v shr shift) and 0xF])
        return sb.toString()
    }

    /**
     * Parses `#RRGGBB`, `RRGGBB`, `#RGB` or `RGB` (case-insensitive, surrounding spaces ignored).
     * Returns null for anything else.
     */
    fun parseHex(text: String): Int? {
        var s = text.trim()
        if (s.startsWith("#")) s = s.substring(1)
        if (s.length != 6 && s.length != 3) return null
        var acc = 0
        for (ch in s) {
            val d = Character.digit(ch, 16)
            if (d < 0 || ch.code > 127) return null
            acc = (acc shl 4) or d
        }
        if (s.length == 6) return acc
        val r = (acc shr 8) and 0xF
        val g = (acc shr 4) and 0xF
        val b = acc and 0xF
        return rgb(r * 17, g * 17, b * 17)
    }

    /** Coarse, human colour family used for accessibility descriptions. */
    fun family(hsv: Hsv): ColourFamily {
        if (hsv.value < 0.12f) return ColourFamily.Black
        if (hsv.saturation < 0.08f) {
            return if (hsv.value > 0.92f) ColourFamily.White else ColourFamily.Grey
        }
        return when (hsv.hue) {
            in 15f..<45f -> ColourFamily.Orange
            in 45f..<70f -> ColourFamily.Yellow
            in 70f..<165f -> ColourFamily.Green
            in 165f..<200f -> ColourFamily.Cyan
            in 200f..<255f -> ColourFamily.Blue
            in 255f..<290f -> ColourFamily.Purple
            in 290f..<335f -> ColourFamily.Pink
            else -> ColourFamily.Red
        }
    }

    /** Fully saturated colour of [hue] (`s = v = 1`). */
    fun hueColour(hue: Float): Int = hsvToRgb(hue, 1f, 1f)
}

enum class ColourFamily { Red, Orange, Yellow, Green, Cyan, Blue, Purple, Pink, White, Grey, Black }
