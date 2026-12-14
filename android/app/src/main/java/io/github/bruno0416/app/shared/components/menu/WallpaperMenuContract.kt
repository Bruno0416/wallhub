package io.github.bruno0416.app.shared.components.menu

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.bruno0416.app.core.model.WallpaperSummary

/**
 * What a grid hands to the wallpaper context menu: the item and its screen-owned favourite state,
 * so a toggle from the menu updates that screen at once (no reload).
 *
 * [onOpen] opens the wallpaper the way the grid does (hero origin included); null lets the host
 * open the detail without a hero origin.
 */
@Immutable
data class WallpaperMenuTarget(
    val summary: WallpaperSummary,
    val isFavourite: Boolean,
    val onToggleFavourite: () -> Unit,
    val onOpen: (() -> Unit)? = null,
)

/** Opens the context menu of a wallpaper (long press, or the equivalent accessibility action). */
fun interface WallpaperMenuLauncher {
    fun open(target: WallpaperMenuTarget)
}

/**
 * Provided by the menu host at the app root. Null (no host, e.g. in previews and isolated tests):
 * grids simply offer no menu.
 */
val LocalWallpaperMenu = staticCompositionLocalOf<WallpaperMenuLauncher?> { null }
