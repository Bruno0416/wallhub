package io.github.bruno0416.app.shared.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppColors
import io.github.bruno0416.app.app.theme.AppPalette
import io.github.bruno0416.motion.MotionPreset
import io.github.bruno0416.motion.MotionTokens
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure pieces of the shared favourite toggle: labels, haptics, beats, crossfade rule and colour contrast. */
class FavouriteToggleLogicTest {
    @Test
    fun labelIsOneStableNameForBothStates() {
        // TalkBack reads the on/off state from the toggleable semantics; the name never changes.
        assertEquals(R.string.common_cd_favourite, FavouriteToggleLabelRes)
    }

    @Test
    fun anAcceptedTapBuzzesAndPicksTheBeatOfItsDirection() {
        assertEquals(FavouriteTapFeedback(HapticFeedbackType.ToggleOn, FavouriteBeat.Added), favouriteTapFeedback(next = true, accepted = true))
        assertEquals(FavouriteTapFeedback(HapticFeedbackType.ToggleOff, FavouriteBeat.Removed), favouriteTapFeedback(next = false, accepted = true))
    }

    @Test
    fun anIgnoredTapGivesNoFeedback() {
        assertNull(favouriteTapFeedback(next = true, accepted = false))
        assertNull(favouriteTapFeedback(next = false, accepted = false))
    }

    @Test
    fun feedbackStateMovesOnlyForAcceptedTaps() {
        val haptics = RecordingHaptics()
        val state = FavouriteTapFeedbackState(haptics)

        state.onTap(next = true, accepted = false)
        assertEquals(0, state.beatKey)
        assertNull("an ignored tap arms no crossfade", state.tapTarget)
        assertEquals(emptyList<HapticFeedbackType>(), haptics.played)

        state.onTap(next = true, accepted = true)
        assertEquals(1, state.beatKey)
        assertEquals(FavouriteBeat.Added, state.beat)
        assertEquals(true, state.tapTarget)

        state.onTap(next = false, accepted = true)
        assertEquals(2, state.beatKey)
        assertEquals(FavouriteBeat.Removed, state.beat)
        assertEquals(false, state.tapTarget)
        assertEquals(listOf(HapticFeedbackType.ToggleOn, HapticFeedbackType.ToggleOff), haptics.played)
    }

    @Test
    fun addingPressesThenPeaksThenSettlesAtRest() {
        val steps = favouriteBeatSteps(FavouriteBeat.Added, reducedMotion = false)
        assertEquals(listOf(0.88f, 1.18f, 1f), steps.map { it.scale })
        assertTrue("peak within 1.15..1.22", FAVOURITE_ADD_PEAK in 1.15f..1.22f)
        assertEquals("the rise is critically damped", MotionPreset.Snappy, steps[1].preset)
        assertEquals(1f, steps.last().scale)
    }

    @Test
    fun removingIsADiscreetDipWithoutOvershoot() {
        val steps = favouriteBeatSteps(FavouriteBeat.Removed, reducedMotion = false)
        assertEquals(listOf(0.92f, 1f), steps.map { it.scale })
        assertTrue("never above rest", steps.all { it.scale <= 1f })
        // Snappy is the critically damped spring of the motion library: no overshoot.
        assertTrue(steps.all { it.preset == MotionPreset.Snappy })
        assertEquals(1f, MotionTokens.Spring.SnappyDamping)
    }

    @Test
    fun reducedMotionNeverScales() {
        assertTrue(favouriteBeatSteps(FavouriteBeat.Added, reducedMotion = true).isEmpty())
        assertTrue(favouriteBeatSteps(FavouriteBeat.Removed, reducedMotion = true).isEmpty())
    }

    @Test
    fun onlyTheChangeTheUserAskedForCrossfades() {
        assertTrue(favouriteFillAnimates(checked = true, tapTarget = true, reducedMotion = false))
        assertTrue(favouriteFillAnimates(checked = false, tapTarget = false, reducedMotion = false))
        // Data loading, recycling, restore: no tap behind the change.
        assertFalse(favouriteFillAnimates(checked = true, tapTarget = null, reducedMotion = false))
        // A rollback after a failed save goes the other way: it snaps.
        assertFalse(favouriteFillAnimates(checked = false, tapTarget = true, reducedMotion = false))
        // Reduced motion: instant swap.
        assertFalse(favouriteFillAnimates(checked = true, tapTarget = true, reducedMotion = true))
    }

    private class RecordingHaptics : HapticFeedback {
        val played = mutableListOf<HapticFeedbackType>()

        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            played += hapticFeedbackType
        }
    }

    @Test
    fun hapticFollowsTheNewValue() {
        assertEquals(HapticFeedbackType.ToggleOn, favouriteHapticType(checked = true))
        assertEquals(HapticFeedbackType.ToggleOff, favouriteHapticType(checked = false))
    }

    @Test
    fun onImageGeometryIsTheSameInBothStates() {
        // One container size for both states, inside a 48 dp touch target.
        assertEquals(40f, FavouriteContainerSize.value, 0f)
    }

    @Test
    fun favouriteColourIsNotTheErrorColourAndIsFixed() {
        assertEquals(AppColors.Light.favourite, AppColors.Dark.favourite)
        assertNotEquals(AppPalette.lightScheme.error, AppColors.Light.favourite)
        assertNotEquals(AppPalette.darkScheme.error, AppColors.Dark.favourite)
    }

    @Test
    fun filledHeartReadsAt3To1OnEverySurfaceOfBothSchemes() {
        for ((name, scheme) in listOf("light" to AppPalette.lightScheme, "dark" to AppPalette.darkScheme)) {
            // The surfaces a heart sits on (toolbar, sheets, lists); `surfaceContainerHighest` hosts none.
            val surfaces = listOf(scheme.surface, scheme.surfaceContainerLow, scheme.surfaceContainer, scheme.surfaceContainerHigh)
            for (surface in surfaces) {
                val ratio = contrast(AppColors.Light.favourite, surface)
                assertTrue("$name: heart on surface %.2f < 3".format(ratio), ratio >= 3.0)
            }
        }
    }

    @Test
    fun filledHeartStandsOutFromItsOnImageOutline() {
        // Over pictures the on-image outline stays around the fill: the fill must read against it.
        val ratio = contrast(AppColors.Light.favourite, AppColors.Light.onImage)
        assertTrue("heart fill on outline %.2f < 3".format(ratio), ratio >= 3.0)
    }

    private fun channel(v: Int): Double {
        val s = v / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(c: Color): Double {
        val argb = c.toArgb()
        return 0.2126 * channel((argb shr 16) and 0xFF) + 0.7152 * channel((argb shr 8) and 0xFF) + 0.0722 * channel(argb and 0xFF)
    }

    @Test
    fun atRestOnlyOneHeartGlyphIsComposed() {
        assertEquals(FavouriteGlyphs(outline = true, filled = false), favouriteGlyphsAt(0f))
        assertEquals(FavouriteGlyphs(outline = false, filled = true), favouriteGlyphsAt(1f))
        assertEquals(FavouriteGlyphs(outline = true, filled = true), favouriteGlyphsAt(0.4f))
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }
}
