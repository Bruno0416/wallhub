package io.github.bruno0416.app.app.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Approved palette (Figma `variables.json`, collection "Color", modes Light/Dark; mirrors
 * `design/system/tokens/wallhub.tokens.json`). Brand assets are never tinted with these.
 */
object AppPalette {
    val lightScheme: ColorScheme = lightColorScheme(
        primary = Color(0xFF6649BD),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE8DDFF),
        onPrimaryContainer = Color(0xFF4E2EA4),
        inversePrimary = Color(0xFFCDBDFF),
        secondary = Color(0xFF4C5E83),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD7E2FF),
        onSecondaryContainer = Color(0xFF34476A),
        tertiary = Color(0xFF006B56),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFF98F4D7),
        onTertiaryContainer = Color(0xFF005140),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD5),
        onErrorContainer = Color(0xFF420001),
        background = Color(0xFFF9F9FF),
        onBackground = Color(0xFF181C22),
        surface = Color(0xFFF9F9FF),
        onSurface = Color(0xFF181C22),
        surfaceVariant = Color(0xFFE0E2EC),
        onSurfaceVariant = Color(0xFF404754),
        surfaceTint = Color(0xFF6649BD),
        inverseSurface = Color(0xFF2D3038),
        inverseOnSurface = Color(0xFFEEF0FA),
        outline = Color(0xFF707786),
        outlineVariant = Color(0xFFBFC7D7),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFFF9F9FF),
        surfaceDim = Color(0xFFD7DAE3),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF1F3FD),
        surfaceContainer = Color(0xFFEBEEF7),
        surfaceContainerHigh = Color(0xFFE5E8F1),
        surfaceContainerHighest = Color(0xFFE0E2EC),
    )

    val darkScheme: ColorScheme = darkColorScheme(
        primary = Color(0xFFCDBDFF),
        onPrimary = Color(0xFF370C8D),
        primaryContainer = Color(0xFF4E2EA4),
        onPrimaryContainer = Color(0xFFE8DDFF),
        inversePrimary = Color(0xFF6649BD),
        secondary = Color(0xFFB4C7F1),
        onSecondary = Color(0xFF1D3052),
        secondaryContainer = Color(0xFF34476A),
        onSecondaryContainer = Color(0xFFD7E2FF),
        tertiary = Color(0xFF7CD7BB),
        onTertiary = Color(0xFF00382C),
        tertiaryContainer = Color(0xFF005140),
        onTertiaryContainer = Color(0xFF98F4D7),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690004),
        errorContainer = Color(0xFF940009),
        onErrorContainer = Color(0xFFFFDAD5),
        background = Color(0xFF10131A),
        onBackground = Color(0xFFE0E2EC),
        surface = Color(0xFF10131A),
        onSurface = Color(0xFFE0E2EC),
        surfaceVariant = Color(0xFF31353C),
        onSurfaceVariant = Color(0xFFBFC7D7),
        surfaceTint = Color(0xFFCDBDFF),
        inverseSurface = Color(0xFFE0E2EC),
        inverseOnSurface = Color(0xFF2D3038),
        outline = Color(0xFF8991A0),
        outlineVariant = Color(0xFF404754),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFF363941),
        surfaceDim = Color(0xFF10131A),
        surfaceContainerLowest = Color(0xFF0B0E15),
        surfaceContainerLow = Color(0xFF181C22),
        surfaceContainer = Color(0xFF1C2026),
        surfaceContainerHigh = Color(0xFF262A31),
        surfaceContainerHighest = Color(0xFF31353C),
    )
}

/**
 * Semantic colours that Material's [ColorScheme] does not have: status (success / warning / info),
 * colours for content drawn over images, and interaction helpers (skeleton, shimmer, selection).
 * Read them with [AppTheme.colors].
 */
@Immutable
data class AppColors(
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    /** Foreground over wallpaper pixels (icons, labels). Same in light and dark. */
    val onImage: Color,
    /** Base colour of scrims over images; apply alpha at the use site. */
    val imageScrim: Color,
    val selected: Color,
    val onSelected: Color,
    val focused: Color,
    /** Base colour for disabled content; apply the disabled alpha at the use site. */
    val disabled: Color,
    /** Base colour for pressed overlays; apply the state-layer alpha at the use site. */
    val pressed: Color,
    val scrim: Color,
    val skeleton: Color,
    val shimmer: Color,
    /**
     * Filled heart of a favourite (coral red; not the error colour). One value for light and dark
     * and never dynamic (Material You does not change it): at least 3:1 against every surface
     * container of both schemes. Over pictures it sits on the favourite glass with no outline around
     * it; there the filled glyph shape, not the colour alone, tells the state.
     */
    val favourite: Color = FavouriteCoral,
) {
    companion object {
        val Light = AppColors(
            success = Color(0xFF326A37),
            successContainer = Color(0xFFB4F2B2),
            onSuccessContainer = Color(0xFF002205),
            warning = Color(0xFF885200),
            warningContainer = Color(0xFFFFDDBA),
            onWarningContainer = Color(0xFF2C1600),
            info = Color(0xFF006687),
            infoContainer = Color(0xFFC1E8FF),
            onInfoContainer = Color(0xFF001F2C),
            onImage = Color(0xFFF9F9FF),
            imageScrim = Color(0xFF000000),
            selected = Color(0xFFD7E2FF),
            onSelected = Color(0xFF34476A),
            focused = Color(0xFF6649BD),
            disabled = Color(0xFF181C22),
            pressed = Color(0xFF181C22),
            scrim = Color(0xFF000000),
            skeleton = Color(0xFFE5E8F1),
            shimmer = Color(0xFFFFFFFF),
        )

        val Dark = AppColors(
            success = Color(0xFF98D597),
            successContainer = Color(0xFF185122),
            onSuccessContainer = Color(0xFFB4F2B2),
            warning = Color(0xFFFFB866),
            warningContainer = Color(0xFF673D00),
            onWarningContainer = Color(0xFFFFDDBA),
            info = Color(0xFF83D0F8),
            infoContainer = Color(0xFF004D67),
            onInfoContainer = Color(0xFFC1E8FF),
            onImage = Color(0xFFF9F9FF),
            imageScrim = Color(0xFF000000),
            selected = Color(0xFF34476A),
            onSelected = Color(0xFFD7E2FF),
            focused = Color(0xFFCDBDFF),
            disabled = Color(0xFFE0E2EC),
            pressed = Color(0xFFE0E2EC),
            scrim = Color(0xFF000000),
            skeleton = Color(0xFF262A31),
            shimmer = Color(0xFF363941),
        )

        /**
         * Extended colours for Material You: status and image colours keep their meaning, the
         * rest follow the dynamic [scheme] so the app stays coherent with the wallpaper palette.
         */
        fun forDynamic(scheme: ColorScheme, dark: Boolean): AppColors {
            val base = if (dark) Dark else Light
            return base.copy(
                selected = scheme.secondaryContainer,
                onSelected = scheme.onSecondaryContainer,
                focused = scheme.primary,
                disabled = scheme.onSurface,
                pressed = scheme.onSurface,
                skeleton = scheme.surfaceContainerHigh,
                shimmer = scheme.surfaceBright,
            )
        }
    }
}

/** Value of [AppColors.favourite] (not part of the Figma export yet: see the design-system gaps). */
private val FavouriteCoral = Color(0xFFE8335A)

internal val LocalAppColors = staticCompositionLocalOf { AppColors.Light }
