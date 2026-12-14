package io.github.bruno0416.app.shared.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.bruno0416.app.R
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.shared.formatting.formatResolution

/** Short label of a wallpaper category, as the grids read it ("General", "Anime", "People"). */
@StringRes
fun wallpaperCategoryLabelRes(category: WallpaperCategory): Int = when (category) {
    WallpaperCategory.General -> R.string.explore_category_general
    WallpaperCategory.Anime -> R.string.explore_category_anime
    WallpaperCategory.People -> R.string.explore_category_people
}

/**
 * The detail of a grid tile's accessible name ("3840 × 2160, General"), read after "Wallpaper, ".
 * Only the known parts are used: a provider that publishes no size (0 x 0) never reads "0 × 0",
 * and with neither size nor category the result is null so the tile reads just "Wallpaper".
 * Every grid (Explore, results, library) names its tiles with this, so one wallpaper reads the same
 * everywhere and neighbouring tiles are told apart.
 */
@Composable
fun wallpaperTileDescription(summary: WallpaperSummary): String? {
    val resolution = if (isKnownSize(summary.width, summary.height)) formatResolution(summary.width, summary.height) else null
    val category = summary.category?.let { stringResource(wallpaperCategoryLabelRes(it)) }
    return when {
        resolution != null && category != null -> stringResource(R.string.explore_tile_cd_with_category, resolution, category)
        else -> resolution ?: category
    }
}
