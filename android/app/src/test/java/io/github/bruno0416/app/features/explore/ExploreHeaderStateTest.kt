package io.github.bruno0416.app.features.explore

import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.features.explore.presentation.component.ExploreHeaderMetrics
import io.github.bruno0416.app.features.explore.presentation.component.ExploreHeaderState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreHeaderStateTest {
    @Test
    fun restoredStateKeepsTheCollapsedAmount() {
        val state = ExploreHeaderState(collapsiblePx = 200f)
        state.collapseBy(150f)
        val restored = ExploreHeaderState(200f, state.collapsedPx)
        assertEquals(0.75f, restored.collapsedFraction, 0.0001f)
    }

    @Test
    fun restoredAmountIsClampedToTheRange() {
        assertEquals(1f, ExploreHeaderState(100f, 999f).collapsedFraction, 0.0001f)
    }

    @Test
    fun chipRowHasTheSameSectionGapAboveAndBelow() {
        // Search → gap → visible chip → gap → grid (which starts at the header bottom).
        val gap = Dimens.exploreSectionGap
        assertEquals(gap + ExploreHeaderMetrics.chip + gap, ExploreHeaderMetrics.chipsArea)
        assertEquals(gap, ExploreHeaderMetrics.collapsedChipsArea)
        // The 48 dp touch target fits in the slot, so its padding never widens either gap.
        assertTrue(Dimens.touchTarget <= ExploreHeaderMetrics.chipsArea)
    }
}
