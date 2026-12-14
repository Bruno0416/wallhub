package io.github.bruno0416.app.features.explore.presentation.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.app.theme.Dimens

/** Fixed heights of the Explore header (below the status bar), from the Figma frames. */
object ExploreHeaderMetrics {
    val topBar: Dp = 64.dp
    val gapAboveSearch: Dp = 12.dp
    val search: Dp = 56.dp

    /** Visible height of a quick-filter chip (the dropdown chip; its touch target is 48 dp). */
    val chip: Dp = Dimens.space40

    /**
     * Slot of the chip row: the shared section gap above and below the visible chip. The row is
     * centred in it, so the touch-target padding sits inside the gaps instead of adding to them,
     * and the grid starts right at the header bottom (no extra top padding).
     */
    val chipsArea: Dp = Dimens.exploreSectionGap + chip + Dimens.exploreSectionGap

    /** Remaining space under the search surface once the chips are hidden: the same gap. */
    val collapsedChipsArea: Dp = Dimens.exploreSectionGap

    /** Header height without the status bar when fully expanded. */
    val expanded: Dp = topBar + gapAboveSearch + search + chipsArea

    /** How far the header can collapse: the top bar plus the chips. */
    val collapsible: Dp = topBar + (chipsArea - collapsedChipsArea)
}

/**
 * Collapse state of the header: it follows the scroll (hides while scrolling down, comes back as
 * soon as the user scrolls up, "enter always"). The search surface is never hidden. It consumes
 * no scroll: the grid keeps scrolling normally.
 */
@Stable
class ExploreHeaderState(private val collapsiblePx: Float, initialCollapsedPx: Float = 0f) {
    /** 0 = expanded, 1 = collapsed. */
    var collapsedFraction by mutableFloatStateOf(fractionOf(initialCollapsedPx.coerceIn(0f, collapsiblePx)))
        private set

    internal var collapsedPx = initialCollapsedPx.coerceIn(0f, collapsiblePx)

    private fun fractionOf(px: Float): Float = if (collapsiblePx == 0f) 0f else px / collapsiblePx

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            collapseBy(-available.y)
            return Offset.Zero
        }
    }

    internal fun collapseBy(deltaPx: Float) {
        collapsedPx = (collapsedPx + deltaPx).coerceIn(0f, collapsiblePx)
        collapsedFraction = fractionOf(collapsedPx)
    }

    fun expand() {
        collapsedPx = 0f
        collapsedFraction = 0f
    }
}

/** Saves how far the header is collapsed, so it survives a pushed screen and process death. */
fun exploreHeaderStateSaver(collapsiblePx: Float): Saver<ExploreHeaderState, Float> =
    Saver(save = { it.collapsedPx }, restore = { ExploreHeaderState(collapsiblePx, it) })

@Composable
fun rememberExploreHeaderState(collapsiblePx: Float): ExploreHeaderState =
    rememberSaveable(collapsiblePx, saver = exploreHeaderStateSaver(collapsiblePx)) { ExploreHeaderState(collapsiblePx) }
