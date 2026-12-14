package io.github.bruno0416.app.app.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.github.bruno0416.app.core.model.ThemeMode

/**
 * App theme: Material 3 Expressive with the approved palette, or Material You colours when
 * [useDeviceColors] is on and the device supports them (API 31+). Brand assets are never tinted
 * by this theme. [amoled] turns the main background pure black once the effective theme is dark
 * (see [withAmoledBackground]); it changes nothing in light theme.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTheme(
    themeMode: ThemeMode = ThemeMode.System,
    useDeviceColors: Boolean = false,
    amoled: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = resolveDarkTheme(themeMode, isSystemInDarkTheme())
    val context = LocalContext.current
    val dynamic = useDeviceColors && supportsDynamicColor(Build.VERSION.SDK_INT)

    // Explicit SDK_INT check (not only `dynamic`) so lint can prove the API 31 calls are guarded.
    val baseScheme: ColorScheme = when {
        dynamic && dark && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicDarkColorScheme(context)
        dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicLightColorScheme(context)
        dark -> AppPalette.darkScheme
        else -> AppPalette.lightScheme
    }
    val pureBlack = usesPureBlack(dark = dark, amoled = amoled)
    val colorScheme = remember(baseScheme, pureBlack) {
        if (pureBlack) baseScheme.withAmoledBackground() else baseScheme
    }
    val appColors = remember(colorScheme, dynamic, dark) {
        if (dynamic) AppColors.forDynamic(colorScheme, dark) else if (dark) AppColors.Dark else AppColors.Light
    }

    SystemBarsAppearance(dark)
    WindowBackground(if (pureBlack) colorScheme.background else null)

    CompositionLocalProvider(LocalAppColors provides appColors) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

/** Accessors for the extended theme values, next to `MaterialTheme`. */
object AppTheme {
    val colors: AppColors
        @Composable @ReadOnlyComposable get() = LocalAppColors.current
}

/** Edge-to-edge is enabled by the activity; here the system bar icons follow the resolved theme. */
@Composable
private fun SystemBarsAppearance(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = view.context.findActivity()?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }
}

/**
 * Pure black edge-to-edge backing: with AMOLED on, the window behind the Compose UI (seen at the
 * edges during transitions and predictive back) is black too. [color] null keeps the launch
 * window background, so the approved splash hand-over is unchanged.
 */
@Composable
private fun WindowBackground(color: androidx.compose.ui.graphics.Color?) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val original = remember { view.context.findActivity()?.window?.decorView?.background }
    SideEffect {
        val window = view.context.findActivity()?.window ?: return@SideEffect
        if (color != null) {
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(color.toArgb()))
        } else if (original != null && window.decorView.background !== original) {
            window.setBackgroundDrawable(original)
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
