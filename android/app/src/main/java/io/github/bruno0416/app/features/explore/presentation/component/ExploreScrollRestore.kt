package io.github.bruno0416.app.features.explore.presentation.component

import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow

/**
 * Best-effort scroll restore across process death. The grid's own saved state is clamped while
 * the feed is still empty, so the first visible index is also saved here and re-applied once
 * enough items have loaded (the engine feed refills page by page). Restoring gives up when
 * the feed ends before the target index.
 *
 * @param itemCount items currently loaded.
 * @param endReached whether the feed has no more pages (the target may then never be reachable).
 * @param loadMore asks for the next page while the target index is still beyond the loaded items.
 */
@Composable
fun RestoreExploreScroll(
    gridState: LazyStaggeredGridState,
    itemCount: Int,
    endReached: Boolean,
    loadMore: () -> Unit,
) {
    var savedIndex by rememberSaveable { mutableIntStateOf(0) }
    var settled by remember { mutableStateOf(savedIndex == 0) }

    LaunchedEffect(gridState, settled) {
        if (settled) {
            snapshotFlow { gridState.firstVisibleItemIndex }.collect { savedIndex = it }
        }
    }
    LaunchedEffect(settled, itemCount, endReached) {
        if (settled) return@LaunchedEffect
        when {
            itemCount > savedIndex -> {
                gridState.scrollToItem(savedIndex)
                settled = true
            }
            endReached -> settled = true
            else -> loadMore()
        }
    }
}
