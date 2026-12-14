package io.github.bruno0416.app.shared.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.Opacity
import io.github.bruno0416.app.app.theme.Radii
import io.github.bruno0416.motion.pressFeedback

/** Whether [width] x [height] is a real size; providers that publish none send 0 x 0. */
fun isKnownSize(width: Int, height: Int): Boolean = width > 0 && height > 0

/**
 * The detail read after "Wallpaper, " in a tile's accessible name. Null or blank means nothing is
 * known, so the tile reads just "Wallpaper" (never "Wallpaper, ").
 */
fun tileDescriptionDetail(detail: String?): String? = detail?.trim()?.takeIf { it.isNotEmpty() }

/** Narrowest (tall portrait) and widest (landscape) tile shapes; anything else is clamped. */
const val TILE_MIN_ASPECT_RATIO = 0.4f
const val TILE_MAX_ASPECT_RATIO = 1.8f

/**
 * width / height of the tile for a wallpaper of [width] x [height] pixels, clamped to
 * [TILE_MIN_ASPECT_RATIO]..[TILE_MAX_ASPECT_RATIO]. Unknown sizes (zero or negative) give a
 * neutral 3:4 portrait so the grid does not jump when the real size arrives.
 */
fun wallpaperTileAspectRatio(width: Int, height: Int): Float {
    if (width <= 0 || height <= 0) return 0.75f
    return (width.toFloat() / height).coerceIn(TILE_MIN_ASPECT_RATIO, TILE_MAX_ASPECT_RATIO)
}

/**
 * Extra zoom (>= 1) that makes the picture of an extreme wallpaper fill its clamped tile.
 *
 * Provider thumbnails are fitted inside a fixed box (Wallhaven: 300x200), so a wallpaper wider or
 * taller than the clamped tile shape arrives with black bars baked into the bitmap. The tile
 * crops to the clamped shape, which leaves those bars visible; zooming by the ratio between the
 * real and the clamped shape pushes them out of the tile. Wallpapers inside the clamp, and
 * unknown sizes, are not zoomed.
 */
fun wallpaperTileOverscan(width: Int, height: Int): Float {
    if (width <= 0 || height <= 0) return 1f
    val real = width.toFloat() / height
    val tile = real.coerceIn(TILE_MIN_ASPECT_RATIO, TILE_MAX_ASPECT_RATIO)
    return (maxOf(real / tile, tile / real)).coerceAtMost(MAX_TILE_OVERSCAN)
}

private const val MAX_TILE_OVERSCAN = 4f

private val TileShape = RoundedCornerShape(Radii.lg)

/** Pressed scale of a tile: a large surface moves less than the library's control default. */
private const val TILE_PRESSED_SCALE = 0.97f

/** Test tags of [WallpaperTile]. */
object WallpaperTileTags {
    const val Favourite = "wallpaper-tile-favourite"
}

/**
 * Grid tile for a wallpaper. The picture comes from the [image] slot (an `AsyncImage`, so this
 * component stays free of any provider or image-loading code); the tile owns geometry, corner
 * radius, pressed/selected feedback and the optional favourite overlay.
 *
 * @param width wallpaper width in pixels (for the aspect ratio).
 * @param height wallpaper height in pixels.
 * @param contentDescription accessible name; null uses a generic one.
 * @param favourite null hides the favourite button, otherwise it shows this state.
 * @param badge optional short label (for example the origin of a library item) drawn top-left.
 *
 * The favourite button and the badge are frosted glass over the picture; the [HazeState] is
 * scoped to this tile so lazy grids do not share one blur source.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WallpaperTile(
    width: Int,
    height: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    favourite: FavouriteState? = null,
    badge: String? = null,
    image: @Composable BoxScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hazeState = rememberHazeState()
    val description = tileDescriptionDetail(contentDescription)?.let { stringResource(R.string.common_cd_wallpaper, it) }
        ?: stringResource(R.string.common_cd_wallpaper_no_description)
    val haptics = LocalHapticFeedback.current
    val moreOptions = stringResource(R.string.menu_more_options)
    // Long press confirms with a haptic tick; the same action is exposed to screen readers.
    val longClick: (() -> Unit)? = onLongClick?.let { action ->
        {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            action()
        }
    }
    val selectionBorder = if (selected) {
        Modifier.border(BorderStroke(3.dp, MaterialTheme.colorScheme.primary), TileShape)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .aspectRatio(wallpaperTileAspectRatio(width, height))
            // Follows the clickable's press (delayed while a scroll may start, not fired by the heart):
            // interruptible spring, no scale under reduced motion.
            .pressFeedback(interactionSource, pressedScale = TILE_PRESSED_SCALE)
            .clip(TileShape)
            .background(AppTheme.colors.skeleton)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick,
                onLongClick = longClick,
            )
            .semantics {
                this.contentDescription = description
                this.selected = selected
                if (onLongClick != null) {
                    customActions = listOf(CustomAccessibilityAction(moreOptions) { onLongClick(); true })
                }
            }
            .then(selectionBorder),
    ) {
        val overscan = wallpaperTileOverscan(width, height)
        Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = overscan; scaleY = overscan },
                content = image,
            )
        }
        if (selected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
            )
        }
        if (badge != null) {
            BadgeLabel(
                name = badge,
                hazeState = hazeState,
                modifier = Modifier.align(Alignment.TopStart).padding(Dimens.space8),
            )
        }
        if (favourite != null) {
            FavouriteToggle(
                checked = favourite.isFavourite,
                onCheckedChange = { favourite.onToggle() },
                hazeState = hazeState,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    // The toggle's touch target is 48dp around a 40dp circle: 4dp + 4dp = 8dp inset.
                    .padding(Dimens.space4)
                    .testTag(WallpaperTileTags.Favourite),
            )
        }
    }
}

/**
 * State and callback for the favourite overlay of a [WallpaperTile]. [onToggle] returns whether the
 * screen accepted the tap (false while an earlier change of the same wallpaper is still saving), so
 * an ignored tap gives no haptic and no pulse.
 */
data class FavouriteState(
    val isFavourite: Boolean,
    val onToggle: () -> Boolean,
)

/**
 * Small frosted-glass chip with a short label over the picture. The glass tint is
 * [Opacity.BadgeBackdrop], which keeps the 12 sp label at 4.5:1 even over a white image.
 */
@Composable
private fun BadgeLabel(name: String, hazeState: HazeState, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .frostedGlass(hazeState, RoundedCornerShape(Radii.sm), tintAlpha = Opacity.BadgeBackdrop)
            .padding(horizontal = Dimens.space8, vertical = Dimens.space4),
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            color = AppTheme.colors.onImage,
        )
    }
}
