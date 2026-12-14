package io.github.bruno0416.app.shared.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import io.github.bruno0416.app.app.theme.AppColors
import io.github.bruno0416.app.app.theme.AppPalette
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrostedGlassTest {
    @Test
    fun realBlurFromApi31() {
        assertEquals(GlassMode.RealBlur, glassModeFor(31))
        assertEquals(GlassMode.RealBlur, glassModeFor(34))
        assertEquals(GlassMode.RealBlur, glassModeFor(37))
    }

    @Test
    fun tonalFallbackOnApi29And30() {
        assertEquals(GlassMode.TonalFallback, glassModeFor(29))
        assertEquals(GlassMode.TonalFallback, glassModeFor(30))
    }

    @Test
    fun theFallbackIsNeverTransparentAndIsDenserThanTheBlurTint() {
        assertTrue(GLASS_FALLBACK_ALPHA > 0f)
        assertTrue(GLASS_FALLBACK_ALPHA > GLASS_TINT_ALPHA)
    }

    @Test
    fun reducedEffectsUseTheTonalScrimOnEveryApiLevel() {
        assertEquals(GlassMode.TonalFallback, glassModeFor(31, reducedEffects = true))
        assertEquals(GlassMode.TonalFallback, glassModeFor(37, reducedEffects = true))
        assertEquals(GlassMode.RealBlur, glassModeFor(37, reducedEffects = false))
    }

    @Test
    fun overlayButtonGlyphKeeps3To1OverAWhitePictureInEveryMode() {
        // Worst case: the blur averages to white. The glyph is the on-image colour.
        val tint = overlayButtonTint(AppColors.Light)
        val white = AppColors.Light.onImage
        for (alpha in listOf(OVERLAY_BUTTON_TINT_ALPHA, maxOf(OVERLAY_BUTTON_TINT_ALPHA, GLASS_FALLBACK_ALPHA))) {
            val glass = tint.copy(alpha = alpha).compositeOver(white)
            val ratio = contrast(AppColors.Light.onImage, glass)
            assertTrue("glyph over glass at %.2f: %.2f < 3".format(alpha, ratio), ratio >= 3.0)
        }
    }

    @Test
    fun overlayButtonStaysVisibleOverTheBlackStageWithoutABorder() {
        // The tonal sheen lifts the glass off pure black, so the circle needs no hairline.
        val glass = overlayButtonTint(AppColors.Dark).copy(alpha = OVERLAY_BUTTON_TINT_ALPHA).compositeOver(Color.Black)
        assertTrue(luminance(glass) > luminance(Color.Black))
        assertTrue("subtle, not a light disc", contrast(glass, Color.Black) in 1.1..1.6)
    }

    @Test
    fun overlayButtonTintIsTheSameInBothThemes() {
        assertEquals(overlayButtonTint(AppColors.Light), overlayButtonTint(AppColors.Dark))
    }

    @Test
    fun favouriteOutlineKeeps3To1OverWhiteAndBlackPicturesInBothSchemes() {
        // RC-01: the off heart is onSurfaceVariant on a theme-surface glass; worst cases are a picture
        // that blurs to white or to black, with real blur and with the denser tonal fallback.
        for ((name, scheme) in listOf("light" to AppPalette.lightScheme, "dark" to AppPalette.darkScheme)) {
            val tint = scheme.surfaceContainerHigh
            val glyph = scheme.onSurfaceVariant
            for (alpha in listOf(FAVOURITE_GLASS_TINT_ALPHA, maxOf(FAVOURITE_GLASS_TINT_ALPHA, GLASS_FALLBACK_ALPHA))) {
                for (picture in listOf(Color.White, Color.Black)) {
                    val glass = tint.copy(alpha = alpha).compositeOver(picture)
                    val ratio = contrast(glyph, glass)
                    assertTrue("$name over $picture at $alpha: %.2f < 3".format(ratio), ratio >= 3.0)
                }
            }
        }
    }

    private fun channel(v: Float): Double {
        val s = v.toDouble()
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(c: Color): Double = 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }
}
