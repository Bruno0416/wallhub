package io.github.bruno0416.app.app.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.bruno0416.app.core.model.Preferences
import io.github.bruno0416.app.core.model.ThemeMode
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** AMOLED: pure black main background in the effective dark theme only. */
class AmoledThemeTest {
    @Test
    fun amoledAppliesOnlyWhenTheEffectiveThemeIsDark() {
        // Effective theme first (system, light, dark), then AMOLED.
        assertTrue(usesPureBlack(dark = resolveDarkTheme(ThemeMode.System, systemDark = true), amoled = true))
        assertFalse(usesPureBlack(dark = resolveDarkTheme(ThemeMode.System, systemDark = false), amoled = true))
        assertFalse(usesPureBlack(dark = resolveDarkTheme(ThemeMode.Light, systemDark = true), amoled = true))
        assertTrue(usesPureBlack(dark = resolveDarkTheme(ThemeMode.Dark, systemDark = false), amoled = true))
        assertFalse(usesPureBlack(dark = resolveDarkTheme(ThemeMode.Dark, systemDark = true), amoled = false))
    }

    @Test
    fun onlyTheMainBackgroundsTurnBlackAndAccentsStay() {
        val base = AppPalette.darkScheme
        val amoled = base.withAmoledBackground()

        listOf(amoled.background, amoled.surface, amoled.surfaceDim, amoled.surfaceContainerLowest)
            .forEach { assertEquals(Color(0xFF000000), it) }
        assertEquals(base.primary, amoled.primary)
        assertEquals(base.secondaryContainer, amoled.secondaryContainer)
        assertEquals(base.onSurface, amoled.onSurface)
        assertEquals(base.surfaceContainer, amoled.surfaceContainer)
        assertEquals(base.surfaceContainerHigh, amoled.surfaceContainerHigh)
        assertEquals(base.scrim, amoled.scrim)
    }

    @Test
    fun cardsSheetsAndMenusStayDistinctFromTheBlackBackground() {
        val amoled = AppPalette.darkScheme.withAmoledBackground()
        listOf(amoled.surfaceContainerLow, amoled.surfaceContainer, amoled.surfaceContainerHigh, amoled.surfaceContainerHighest)
            .forEach { container -> assertTrue("$container too close to black", contrast(container, amoled.background) >= 1.15) }
        assertTrue(contrast(amoled.onSurface, amoled.background) >= 7.0)
    }

    @Test
    fun theStoredPreferenceDefaultsOffAndRoundTrips() {
        val json = Json { ignoreUnknownKeys = true }
        assertFalse("databases from before AMOLED", json.decodeFromString(Preferences.serializer(), "{}").amoled)
        val on = Preferences(amoled = true, dynamicColor = true)
        assertEquals(on, json.decodeFromString(Preferences.serializer(), json.encodeToString(Preferences.serializer(), on)))
    }

    private fun contrast(a: Color, b: Color): Double {
        val l1 = a.luminance() + 0.05
        val l2 = b.luminance() + 0.05
        return (maxOf(l1, l2) / minOf(l1, l2)).toDouble()
    }
}
