package io.github.bruno0416.app.app.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import io.github.bruno0416.app.core.model.ThemeMode

/** Resolves the effective dark flag from the user's choice and the system setting. */
fun resolveDarkTheme(mode: ThemeMode, systemDark: Boolean): Boolean = when (mode) {
    ThemeMode.System -> systemDark
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

/** Material You wallpaper colours exist from Android 12 (API 31). */
fun supportsDynamicColor(sdk: Int): Boolean = sdk >= Build.VERSION_CODES.S

/** AMOLED applies only to the effective dark theme; light theme is never changed by it. */
fun usesPureBlack(dark: Boolean, amoled: Boolean): Boolean = dark && amoled

/** Opaque pure black, the AMOLED main background. */
val PureBlack: Color = Color(0xFF000000)

/**
 * The same dark scheme (palette or Material You, accents untouched) with pure black main
 * backgrounds: background, surface, the dimmest surface and the lowest container. The raised
 * containers (cards, inputs, menus, sheets) keep their tones, so their edges stay visible on black.
 */
fun ColorScheme.withAmoledBackground(): ColorScheme = copy(
    background = PureBlack,
    surface = PureBlack,
    surfaceDim = PureBlack,
    surfaceContainerLowest = PureBlack,
)
