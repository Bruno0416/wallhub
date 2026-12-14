package io.github.bruno0416.app.features.details.presentation.widgets

import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.details.presentation.state.OriginalState

/** Pure rules of the wallpaper pager, kept free of Compose so they are unit-tested. */
internal object PagerRules {
    /** Pages before the end of the loaded list at which the next remote page is requested. */
    const val PrefetchDistance = 3

    /**
     * Whether the viewer should ask its sequence for more. The sequence itself ignores repeated
     * calls while a page loads, at the end and after a failure (one request per page, not per swipe).
     */
    fun shouldLoadMore(page: Int, itemCount: Int, idle: Boolean): Boolean =
        idle && itemCount > 0 && page >= itemCount - 1 - PrefetchDistance

    /** Index of [key] in [items], or [fallback] (clamped) when it is not there (any more). */
    fun indexOf(items: List<WallpaperSummary>, key: WallpaperKey, fallback: Int): Int {
        val index = items.indexOfFirst { it.key == key }
        return if (index >= 0) index else fallback.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    }

    /** Stable pager key of a wallpaper (provider + id, never the index). */
    fun pageKey(summary: WallpaperSummary): String = "${summary.key.providerId}:${summary.key.externalId}"
}

/**
 * Keeps drags that start inside the system back-gesture areas (left and right edges) away from
 * the pager. Normally the system takes them; in immersive mode Android hands the first edge swipe
 * to the app (it only reveals the bars), and without this guard that swipe would page instead of
 * leaving the edges to predictive back. Moves of such a pointer are consumed in the initial pass,
 * before the pager (and Telephoto) see them; taps are not affected.
 */
@Composable
private fun Modifier.ignoreEdgeSwipes(): Modifier {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val gestures = WindowInsets.systemGestures
    val minEdge = with(density) { MinEdgeWidth.toPx() }
    return pointerInput(gestures, density, direction) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val left = maxOf(gestures.getLeft(density, direction).toFloat(), minEdge)
            val right = maxOf(gestures.getRight(density, direction).toFloat(), minEdge)
            val x = down.position.x
            if (x > left && x < size.width - right) return@awaitEachGesture
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.filter { it.id == down.id && it.positionChanged() }.forEach { it.consume() }
            } while (event.changes.any { it.id == down.id && it.pressed })
        }
    }
}

/** Smallest edge band treated as a system gesture area when the platform reports none. */
private val MinEdgeWidth = 20.dp

/**
 * Horizontal pager of wallpaper viewers over one result session. Pages are keyed by
 * [WallpaperKey], so pages appended by remote pagination never move the current one. Only the page
 * the user looks at ([current]) gets the original ([original]) and reports zoom and image state;
 * neighbours (one each side is composed ahead of time) show their preview. Paging is disabled
 * while [scrollEnabled] is false (zoomed, a transition, the info sheet), so a pan never changes
 * the wallpaper.
 */
@Composable
fun WallpaperPager(
    items: List<WallpaperSummary>,
    state: PagerState,
    current: WallpaperKey,
    original: OriginalState,
    scrollEnabled: Boolean,
    contentDescription: @Composable (WallpaperSummary) -> String,
    onTap: () -> Unit,
    onImageState: (ViewerImageState) -> Unit,
    onZoomChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    reloadKey: Int = 0,
) {
    HorizontalPager(
        state = state,
        modifier = modifier.ignoreEdgeSwipes(),
        userScrollEnabled = scrollEnabled,
        beyondViewportPageCount = 1,
        pageSpacing = 12.dp,
        key = { page -> items.getOrNull(page)?.let(PagerRules::pageKey) ?: page },
    ) { page ->
        val summary = items.getOrNull(page) ?: return@HorizontalPager
        val active = summary.key == current
        WallpaperViewer(
            summary = summary,
            contentDescription = contentDescription(summary),
            onTap = onTap,
            onState = onImageState,
            reloadKey = if (active) reloadKey else 0,
            original = if (active) original else null,
            active = active,
            onZoomChange = onZoomChange,
            // Neighbours are composed for a smooth swipe but are off screen: hide them from
            // screen readers, which page with the previous/next actions instead.
            modifier = if (active) Modifier else Modifier.clearAndSetSemantics {},
        )
    }
}
