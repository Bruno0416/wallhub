package io.github.bruno0416.app.features.explore.presentation.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.core.model.GridDensity
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.features.explore.presentation.state.gridSpecFor
import io.github.bruno0416.app.features.explore.presentation.state.shouldLoadMore
import io.github.bruno0416.app.shared.components.menu.LocalWallpaperMenu
import io.github.bruno0416.app.shared.components.menu.WallpaperMenuTarget

/**
 * The staggered wallpaper grid of a feed, shared by Explore and the Results screen: skeleton tiles
 * while the first page loads, tiles with a favourite heart and a long-press context menu, and a
 * footer for paging progress, errors, the end of the results, the provider's page cap and the
 * "shuffle again" action of single-batch random feeds.
 *
 * @param onShuffle non-null only for a single-batch random feed; replaces the end-of-results note.
 * @param onLoadMore asks for the next page when the last visible tile nears the end.
 * @param onFirstVisibleIndex reports the tile index at the top (Explore saves it with the session).
 */
@Composable
fun FeedGrid(
    items: List<WallpaperSummary>,
    favourites: Set<WallpaperKey>,
    density: GridDensity,
    paging: PagingStatus,
    gridState: LazyStaggeredGridState,
    contentPadding: PaddingValues,
    onOpen: (WallpaperSummary) -> Unit,
    onToggleFavourite: (WallpaperSummary) -> Boolean,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    onShuffle: (() -> Unit)? = null,
    onFirstVisibleIndex: (Int) -> Unit = {},
    heroOrigin: String,
    pausedActions: RefinementPausedActions = RefinementPausedActions(),
) {
    val spec = gridSpecFor(density)
    val gutter = spec.gutterDp.dp
    val scanning = paging == PagingStatus.Scanning
    val skeleton = items.isEmpty() && (paging == PagingStatus.LoadingFirst || scanning)
    val menu = LocalWallpaperMenu.current

    val currentItems by rememberUpdatedState(items)
    val currentPaging by rememberUpdatedState(paging)
    val currentLoadMore by rememberUpdatedState(onLoadMore)
    val currentFirstVisible by rememberUpdatedState(onFirstVisibleIndex)
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { last ->
                if (shouldLoadMore(last, currentItems.size, currentPaging)) currentLoadMore()
            }
    }
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.firstVisibleItemIndex }.collect { currentFirstVisible(it) }
    }
    LaunchedEffect(items.size, paging) {
        val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        if (shouldLoadMore(last, items.size, paging)) onLoadMore()
    }

    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(spec.columns),
        state = gridState,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(gutter),
        verticalItemSpacing = gutter,
        userScrollEnabled = !skeleton,
        modifier = modifier.fillMaxSize(),
    ) {
        if (skeleton) {
            if (scanning) {
                item(key = "scanning-note", span = StaggeredGridItemSpan.FullLine, contentType = "note") {
                    ScanningNote()
                }
            }
            items(count = SkeletonAspectRatios.size, key = { "skeleton-$it" }, contentType = { "skeleton" }) { index ->
                ExploreTileSkeleton(aspectRatio = SkeletonAspectRatios[index])
            }
        } else {
            items(
                items = items,
                key = { "${it.key.providerId}:${it.key.externalId}" },
                contentType = { "tile" },
            ) { summary ->
                val favourite = summary.key in favourites
                ExploreTile(
                    summary = summary,
                    isFavourite = favourite,
                    onOpen = { onOpen(summary) },
                    onToggleFavourite = { onToggleFavourite(summary) },
                    heroOrigin = heroOrigin,
                    onLongClick = menu?.let { launcher ->
                        {
                            launcher.open(
                                WallpaperMenuTarget(
                                    summary = summary,
                                    isFavourite = favourite,
                                    onToggleFavourite = { onToggleFavourite(summary) },
                                    onOpen = { onOpen(summary) },
                                ),
                            )
                        }
                    },
                )
            }
            item(key = "footer", span = StaggeredGridItemSpan.FullLine, contentType = "footer") {
                ExploreFooter(
                    paging = paging,
                    hasItems = items.isNotEmpty(),
                    onRetry = onRetry,
                    onShuffle = onShuffle,
                    onScanMore = onLoadMore,
                    singleItem = items.size == 1,
                    pausedActions = pausedActions,
                )
            }
        }
    }
}
