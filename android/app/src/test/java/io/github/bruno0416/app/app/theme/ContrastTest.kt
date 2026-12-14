package io.github.bruno0416.app.app.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG 2.x contrast (>= 4.5:1) for every text/background pair the app draws. */
class ContrastTest {
    private fun channel(v: Int): Double {
        val s = v / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(c: Color): Double {
        val argb = c.toArgb()
        return 0.2126 * channel((argb shr 16) and 0xFF) + 0.7152 * channel((argb shr 8) and 0xFF) + 0.0722 * channel(argb and 0xFF)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun check(failures: MutableList<String>, label: String, fg: Color, bg: Color, min: Double = 4.5) {
        val ratio = contrast(fg, bg)
        if (ratio < min) failures += "%s %.2f < %.1f".format(label, ratio, min)
    }

    private fun checkScheme(name: String, s: ColorScheme, extra: AppColors): List<String> {
        val f = mutableListOf<String>()
        fun pair(label: String, fg: Color, bg: Color) = check(f, "$name $label", fg, bg)
        pair("onPrimary/primary", s.onPrimary, s.primary)
        pair("onPrimaryContainer/primaryContainer", s.onPrimaryContainer, s.primaryContainer)
        pair("onSecondary/secondary", s.onSecondary, s.secondary)
        pair("onSecondaryContainer/secondaryContainer", s.onSecondaryContainer, s.secondaryContainer)
        pair("onTertiary/tertiary", s.onTertiary, s.tertiary)
        pair("onTertiaryContainer/tertiaryContainer", s.onTertiaryContainer, s.tertiaryContainer)
        pair("onError/error", s.onError, s.error)
        pair("onErrorContainer/errorContainer", s.onErrorContainer, s.errorContainer)
        pair("onInverseSurface/inverseSurface", s.inverseOnSurface, s.inverseSurface)
        pair("inversePrimary/inverseSurface", s.inversePrimary, s.inverseSurface)
        pair("onSelected/selected", extra.onSelected, extra.selected)
        pair("onSuccessContainer/successContainer", extra.onSuccessContainer, extra.successContainer)
        pair("onWarningContainer/warningContainer", extra.onWarningContainer, extra.warningContainer)
        pair("onInfoContainer/infoContainer", extra.onInfoContainer, extra.infoContainer)
        val surfaces = mapOf(
            "surface" to s.surface, "surfaceDim" to s.surfaceDim, "surfaceBright" to s.surfaceBright,
            "surfaceContainerLowest" to s.surfaceContainerLowest, "surfaceContainerLow" to s.surfaceContainerLow,
            "surfaceContainer" to s.surfaceContainer, "surfaceContainerHigh" to s.surfaceContainerHigh,
            "surfaceContainerHighest" to s.surfaceContainerHighest,
        )
        for ((bgName, bg) in surfaces) {
            pair("onSurface/$bgName", s.onSurface, bg)
            pair("onSurfaceVariant/$bgName", s.onSurfaceVariant, bg)
        }
        // Text-like uses on the main surface and on grouped rows (surfaceContainer).
        for (bgName in listOf("surface", "surfaceContainer")) {
            val bg = surfaces.getValue(bgName)
            pair("primary/$bgName", s.primary, bg)
            pair("success/$bgName", extra.success, bg)
            pair("warning/$bgName", extra.warning, bg)
            pair("info/$bgName", extra.info, bg)
            pair("error/$bgName", s.error, bg)
        }
        return f
    }

    @Test
    fun lightPaletteMeetsContrast() {
        val failures = checkScheme("light", AppPalette.lightScheme, AppColors.Light)
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun darkPaletteMeetsContrast() {
        val failures = checkScheme("dark", AppPalette.darkScheme, AppColors.Dark)
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun onImageIsReadableOverTheScrim() {
        val f = mutableListOf<String>()
        // The favourite button is a 60 % black circle: worst case is a white wallpaper underneath.
        val worstCase = Color(0xFF000000).copy(alpha = 0.6f).compositeOver(Color.White)
        check(f, "onImage over scrim on white", AppColors.Light.onImage, worstCase, min = 3.0)
        assertTrue(f.joinToString("\n"), f.isEmpty())
    }

    private fun Color.compositeOver(background: Color): Color {
        val a = alpha
        return Color(
            red = red * a + background.red * (1 - a),
            green = green * a + background.green * (1 - a),
            blue = blue * a + background.blue * (1 - a),
        )
    }
}
