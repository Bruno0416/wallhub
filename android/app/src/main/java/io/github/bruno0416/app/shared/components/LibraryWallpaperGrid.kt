package io.github.bruno0416.app.shared.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.image.EngineAsyncImage
import io.github.bruno0416.app.core.image.EngineImage
import io.github.bruno0416.app.core.model.GridDensity
import io.github.bruno0416.app.core.model.LibraryItem
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.shared.components.FavouriteState
import io.github.bruno0416.app.shared.components.HeroKeys
import io.github.bruno0416.app.shared.components.WallpaperTile
import io.github.bruno0416.app.shared.components.menu.LocalWallpaperMenu
import io.github.bruno0416.app.shared.components.menu.WallpaperMenuTarget
import io.github.bruno0416.motion.MotionRole
import io.github.bruno0416.motion.rememberItemMotion
import io.github.bruno0416.motion.sharedImageAnchor
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/** Columns of the library grids for a density and a window width (same mapping as Explore). */
fun libraryGridColumns(density: GridDensity, widthDp: Int): Int {
    val wide = if (widthDp >= WIDE_WINDOW_DP) 1 else 0
    return when (density) {
        GridDensity.Compact -> 3
        GridDensity.Comfortable -> 2
        GridDensity.Large -> 1
    } + wide
}

fun libraryGridGutter(density: GridDensity): Dp = when (density) {
    GridDensity.Compact -> Dimens.gutterCompact
    else -> Dimens.gutterComfortable
}

private const val WIDE_WINDOW_DP = 600
private const val LOAD_MORE_DISTANCE = 6

/**
 * Staggered grid of library items: the same [WallpaperTile] as Explore, with the provider of
 * origin on every tile and the same accessible name ([wallpaperTileDescription]). [header] spans all
 * columns above the tiles. Removing or restoring an item (unfavourite, Undo) animates the tiles
 * into place with the motion library's item specs (short and without movement under reduced
 * motion). [onFavourite] returns whether the tap was accepted (see [FavouriteState]).
 */
@Composable
fun LibraryWallpaperGrid(
    items: List<LibraryItem>,
    density: GridDensity,
    providerNames: Map<ProviderId, String>,
    onOpen: (WallpaperSummary) -> Unit,
    onFavourite: (LibraryItem) -> Boolean,
    modifier: Modifier = Modifier,
    state: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onLongClick: ((LibraryItem) -> Unit)? = null,
    onLoadMore: () -> Unit = {},
    heroOrigin: String = HeroKeys.ORIGIN_LIBRARY,
    header: (@Composable () -> Unit)? = null,
) {
    val width = LocalConfiguration.current.screenWidthDp
    val gutter = libraryGridGutter(density)
    val menu = LocalWallpaperMenu.current
    // Removed tiles fade out (Exit role), the rest reflow with the Spatial role spring.
    val itemMotion = rememberItemMotion(MotionRole.Spatial)
    LaunchedEffect(state, items.size) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .filter { it >= state.layoutInfo.totalItemsCount - LOAD_MORE_DISTANCE }
            .collect { onLoadMore() }
    }
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(libraryGridColumns(density, width)),
        modifier = modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(
            start = Dimens.screenMargin,
            end = Dimens.screenMargin,
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + Dimens.space16,
        ),
        horizontalArrangement = Arrangement.spacedBy(gutter),
        verticalItemSpacing = gutter,
    ) {
        if (header != null) {
            item(span = StaggeredGridItemSpan.FullLine, key = "header") { header() }
        }
        items(items, key = { "${it.summary.key.providerId}:${it.summary.key.externalId}" }) { item ->
            val summary = item.summary
            // A screen's own long press (selection, collection actions) wins; otherwise the menu.
            val longClick: (() -> Unit)? = when {
                onLongClick != null -> ({ onLongClick(item) })
                menu != null -> ({
                    menu.open(
                        WallpaperMenuTarget(
                            summary = summary,
                            isFavourite = item.isFavorite,
                            onToggleFavourite = { onFavourite(item) },
                            onOpen = { onOpen(summary) },
                        ),
                    )
                })
                else -> null
            }
            WallpaperTile(
                width = summary.width,
                height = summary.height,
                onClick = { onOpen(summary) },
                onLongClick = longClick,
                contentDescription = wallpaperTileDescription(summary),
                favourite = FavouriteState(isFavourite = item.isFavorite, onToggle = { onFavourite(item) }),
                badge = providerNames[summary.key.providerId] ?: summary.key.providerId,
                modifier = Modifier
                    .animateItem(itemMotion.fadeIn, itemMotion.placement, itemMotion.fadeOut)
                    .fillMaxWidth(),
            ) {
                // The hero is the picture only (as in Explore), so the tile chrome never flies.
                EngineAsyncImage(
                    image = EngineImage.thumbnailOf(summary),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .sharedImageAnchor(HeroKeys.wallpaper(summary.key, heroOrigin)),
                )
            }
        }
    }
}
