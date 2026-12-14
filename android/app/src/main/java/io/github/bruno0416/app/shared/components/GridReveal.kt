package io.github.bruno0416.app.shared.components

import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState

/**
 * Brings the item at [index] into view only when it is not fully visible, so returning from the
 * detail viewer never moves a grid whose tile is already on screen. Instant (no animation): it is
 * applied while the grid is composed again behind the return transition.
 */
suspend fun LazyStaggeredGridState.revealItem(index: Int) {
    val info = layoutInfo
    val visible = info.visibleItemsInfo.firstOrNull { it.index == index }
    val fullyVisible = visible != null &&
        visible.offset.y >= info.viewportStartOffset &&
        visible.offset.y + visible.size.height <= info.viewportEndOffset
    if (!fullyVisible) scrollToItem(index)
}
