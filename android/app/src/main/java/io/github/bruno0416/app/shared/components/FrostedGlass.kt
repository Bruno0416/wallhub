package io.github.bruno0416.app.shared.components

import android.app.ActivityManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import io.github.bruno0416.app.app.theme.AppColors
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens

/**
 * Share of the scrim colour laid over the blurred picture behind white icons (the favourite toggle
 * and the viewer's round buttons). Text over glass uses a token from `Opacity` instead (the provider
 * badge uses `Opacity.BadgeBackdrop`), because 12 sp text needs 4.5:1 on a white image.
 */
internal const val GLASS_TINT_ALPHA = 0.42f

/** Tonal scrim used where real blur is unavailable (API 29-30). Never fully transparent. */
internal const val GLASS_FALLBACK_ALPHA = 0.7f

/**
 * Round icon buttons over a picture (back, more, favourite): share of light ([AppColors.onImage])
 * mixed into the dark scrim. It gives the glass a faint tonal body, so the circle stays visible over
 * the black stage around the picture without a border.
 */
internal const val OVERLAY_BUTTON_SHEEN = 0.19f

/**
 * Round icon buttons over a picture: opacity of their tonal tint. With [OVERLAY_BUTTON_SHEEN] it
 * keeps a white glyph at 3:1 or more over a white picture (see `FrostedGlassTest`).
 */
internal const val OVERLAY_BUTTON_TINT_ALPHA = 0.53f

/**
 * Favourite toggle over a picture: opacity of its theme-surface tint ([favouriteButtonGlass]). Dense
 * enough that the `onSurfaceVariant` outline heart keeps 3:1 over a white or a black picture in both
 * schemes (see `FrostedGlassTest`), still translucent over the blurred picture.
 */
internal const val FAVOURITE_GLASS_TINT_ALPHA = 0.75f

/** Tint colour of the glass of round icon buttons over a picture (see [overlayButtonGlass]). */
internal fun overlayButtonTint(colors: AppColors): Color {
    // Mixed per sRGB channel (as the tint is later blended), not in Oklab like `lerp(Color, Color)`.
    val dark = colors.imageScrim
    val light = colors.onImage
    fun mix(a: Float, b: Float) = a + (b - a) * OVERLAY_BUTTON_SHEEN
    return Color(mix(dark.red, light.red), mix(dark.green, light.green), mix(dark.blue, light.blue))
}

/** How a glass surface is drawn on a given device. */
internal enum class GlassMode { RealBlur, TonalFallback }

/**
 * `RenderEffect` (real blur) exists from API 31; API 29-30 get the tonal scrim. Devices that ask for
 * reduced effects (low-RAM devices) get the tonal scrim on every API level.
 */
internal fun glassModeFor(sdkInt: Int, reducedEffects: Boolean = false): GlassMode =
    if (sdkInt >= Build.VERSION_CODES.S && !reducedEffects) GlassMode.RealBlur else GlassMode.TonalFallback

/**
 * Glass of a round icon button that floats over a picture: blur of the picture beneath, a dark
 * tonal tint with a faint light sheen ([overlayButtonTint]) and no border. Where blur is not
 * available the same tint is drawn denser ([GLASS_FALLBACK_ALPHA]), so the glyph stays legible.
 */
@Composable
fun Modifier.overlayButtonGlass(state: HazeState, shape: Shape = CircleShape): Modifier =
    frostedGlass(state, shape, tint = overlayButtonTint(AppTheme.colors), tintAlpha = OVERLAY_BUTTON_TINT_ALPHA)

/**
 * Glass of the favourite toggle over a picture: the same blur, no border, tinted with the theme's
 * `surfaceContainerHigh` ([FAVOURITE_GLASS_TINT_ALPHA]) so its `onSurfaceVariant` outline heart and
 * its filled heart read as one control on any picture, in light and dark and with Material You.
 */
@Composable
fun Modifier.favouriteButtonGlass(state: HazeState): Modifier =
    frostedGlass(state, CircleShape, tint = MaterialTheme.colorScheme.surfaceContainerHigh, tintAlpha = FAVOURITE_GLASS_TINT_ALPHA)

/**
 * Frosted-glass background for a control that floats over a picture: blurs whatever the
 * `Modifier.hazeSource(state)` of the picture draws beneath it and lays a dark translucent tint on
 * top, so on-image (white) content stays legible. Generic: it knows nothing about providers.
 *
 * Behaviour per API level:
 * - API 31+: real backdrop blur ([Dimens.overlayBlur]) plus tint, in every state (idle, slow or
 *   fast scroll, fling, reverse scroll, paging, transitions). It never swaps to a scrim.
 * - API 29-30 (no `RenderEffect`) and low-RAM devices (reduced effects): consistent tonal scrim
 *   ([GLASS_FALLBACK_ALPHA]) of the tint colour, never a transparent surface.
 *
 * Cost control: [HazePerformanceMode.Performance] makes Haze blur a down-scaled copy of the
 * backdrop (Haze 2.2.0 derives its input scale from the performance mode), which keeps the blur
 * cheap without changing its look. Use one [HazeState] per picture (per tile in lazy grids) and
 * apply this on the overlay, before its content.
 */
@Composable
fun Modifier.frostedGlass(
    state: HazeState,
    shape: Shape,
    tint: Color = AppTheme.colors.imageScrim,
    tintAlpha: Float = GLASS_TINT_ALPHA,
    sdkInt: Int = Build.VERSION.SDK_INT,
): Modifier {
    val context = LocalContext.current
    val lowRam = remember(context) { context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true }
    val mode = glassModeFor(sdkInt, reducedEffects = lowRam)
    // The tonal fallback never gets lighter than the blurred tint it replaces.
    val fallbackAlpha = maxOf(tintAlpha, GLASS_FALLBACK_ALPHA)
    val style = remember(tint, tintAlpha) {
        HazeBlurStyle {
            blurRadius(Dimens.overlayBlur)
            noiseFactor(0f)
            colorEffects(listOf(HazeColorEffect.tint(tint.copy(alpha = tintAlpha))))
            fallbackColorEffect(HazeColorEffect.tint(tint.copy(alpha = fallbackAlpha)))
        }
    }
    val base = clip(shape)
    return when (mode) {
        GlassMode.TonalFallback -> base.background(tint.copy(alpha = fallbackAlpha))
        GlassMode.RealBlur -> base.hazeBlur(
            input = HazeInput.Backdrop(state),
            style = style,
            performanceMode = HazePerformanceMode.Performance,
        )
    }
}
