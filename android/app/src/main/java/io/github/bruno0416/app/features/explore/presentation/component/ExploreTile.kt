package io.github.bruno0416.app.features.explore.presentation.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Radii
import io.github.bruno0416.app.core.image.EngineAsyncImage
import io.github.bruno0416.app.core.image.EngineImage
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.shared.components.FavouriteState
import io.github.bruno0416.app.shared.components.HeroKeys
import io.github.bruno0416.app.shared.components.WallpaperTile
import io.github.bruno0416.app.shared.components.wallpaperTileDescription
import io.github.bruno0416.motion.sharedImageAnchor
import io.github.bruno0416.motion.shimmer

/**
 * Grid tile of Explore: the engine thumbnail, a favourite heart and the hero source of the
 * wallpaper picture. The tile reserves its ratio from the wallpaper size, so loading never moves
 * the grid; a shimmer plays until the picture arrives. [onLongClick] opens the wallpaper context
 * menu (null: no menu); [heroOrigin] scopes the hero key to the screen that shows the tile.
 */
@Composable
fun ExploreTile(
    summary: WallpaperSummary,
    isFavourite: Boolean,
    onOpen: () -> Unit,
    onToggleFavourite: () -> Boolean,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    heroOrigin: String = HeroKeys.ORIGIN_EXPLORE,
) {
    var loading by remember(summary.key) { mutableStateOf(true) }
    val description = wallpaperTileDescription(summary)
    WallpaperTile(
        width = summary.width,
        height = summary.height,
        onClick = onOpen,
        onLongClick = onLongClick,
        modifier = modifier,
        contentDescription = description,
        favourite = FavouriteState(isFavourite = isFavourite, onToggle = onToggleFavourite),
    ) {
        EngineAsyncImage(
            image = EngineImage.thumbnailOf(summary),
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .sharedImageAnchor(HeroKeys.wallpaper(summary.key, heroOrigin))
                .shimmer(AppTheme.colors.shimmer, visible = loading),
            onLoading = { loading = it },
        )
    }
}

/** Placeholder with the geometry of a tile while the first page loads. */
@Composable
fun ExploreTileSkeleton(aspectRatio: Float, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .aspectRatio(aspectRatio)
            .clip(RoundedCornerShape(Radii.lg))
            .background(AppTheme.colors.skeleton)
            .shimmer(AppTheme.colors.shimmer),
    )
}

/** Deterministic mix of tile shapes for the skeleton grid (width / height). */
val SkeletonAspectRatios: List<Float> = listOf(0.56f, 0.7f, 0.56f, 1.2f, 0.75f, 0.56f, 0.9f, 0.56f, 0.7f, 1.2f, 0.56f, 0.75f)
