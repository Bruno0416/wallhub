package io.github.bruno0416.app.features.explore

import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.FileType
import io.github.bruno0416.app.core.model.GridDensity
import io.github.bruno0416.app.core.model.Resolution
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TimeRange
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.features.explore.domain.defaultExploreQuery
import io.github.bruno0416.app.features.explore.domain.withCategoryToggled
import io.github.bruno0416.app.features.explore.domain.searchSummary
import io.github.bruno0416.app.features.explore.domain.withSort
import io.github.bruno0416.app.features.explore.domain.withTimeRange
import io.github.bruno0416.app.features.explore.presentation.component.formatHex
import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.features.explore.presentation.state.PREFETCH_DISTANCE
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.features.explore.presentation.state.gridSpecFor
import io.github.bruno0416.app.features.explore.presentation.state.shouldLoadMore
import io.github.bruno0416.app.features.explore.presentation.state.toUiKind
import io.github.bruno0416.app.shared.components.ErrorUiKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreLogicTest {
    private val caps = testCapabilities()

    @Test
    fun defaultQueryUsesProviderDefaults() {
        val query = defaultExploreQuery(caps)
        assertEquals(caps.defaultCategories, query.categories)
        assertEquals(SortKey.DateAdded, query.sort)
        assertNull(query.timeRange)
        // Portrait is the default orientation where the provider honours it.
        assertEquals(OrientationFilter.Portrait, query.orientation)
    }

    @Test
    fun sortToplistAddsTimeRangeAndOtherSortsDropIt() {
        val toplist = defaultExploreQuery(caps).withSort(SortKey.Toplist, caps)
        assertEquals(TimeRange.Month, toplist.timeRange)
        assertNull(toplist.withSort(SortKey.Relevance, caps).timeRange)
    }

    @Test
    fun lastCategoryCannotBeDeselected() {
        val one = defaultExploreQuery(caps).copy(categories = listOf(WallpaperCategory.General))
        assertEquals(one, one.withCategoryToggled(WallpaperCategory.General))
        assertEquals(
            listOf(WallpaperCategory.General, WallpaperCategory.People),
            one.withCategoryToggled(WallpaperCategory.People).categories,
        )
    }

    @Test
    fun loadMoreOnlyWhenIdleAndNearTheEnd() {
        val count = 40
        assertTrue(shouldLoadMore(count - PREFETCH_DISTANCE, count, PagingStatus.Idle))
        assertFalse(shouldLoadMore(count - PREFETCH_DISTANCE - 1, count, PagingStatus.Idle))
        assertFalse(shouldLoadMore(count - 1, count, PagingStatus.LoadingMore))
        assertFalse(shouldLoadMore(count - 1, count, PagingStatus.EndReached))
        assertFalse(shouldLoadMore(count - 1, count, PagingStatus.Error(ErrorKind.Offline, null, false)))
        assertTrue(shouldLoadMore(-1, 0, PagingStatus.Idle)) // an empty page that is not the end
    }

    @Test
    fun errorKindsMapToUserCategories() {
        assertEquals(ErrorUiKind.Offline, ErrorKind.Offline.toUiKind())
        assertEquals(ErrorUiKind.RateLimited, ErrorKind.RateLimited.toUiKind())
        assertEquals(ErrorUiKind.AuthRequired, ErrorKind.InvalidApiKey.toUiKind())
        assertEquals(ErrorUiKind.Generic, ErrorKind.DatabaseFailure.toUiKind())
    }

    @Test
    fun densityMapsToColumns() {
        assertEquals(2, gridSpecFor(GridDensity.Comfortable).columns)
        assertEquals(4, gridSpecFor(GridDensity.Compact).columns)
        assertEquals(1, gridSpecFor(GridDensity.Large).columns)
    }

    @Test
    fun withTimeRangeAppliesOnlyToTheTopListAndDeclaredPeriods() {
        val toplist = defaultExploreQuery(caps).withSort(SortKey.Toplist, caps)
        assertEquals(TimeRange.Week, toplist.withTimeRange(TimeRange.Week, caps).timeRange)
        assertEquals(toplist, toplist.withTimeRange(TimeRange.Year, caps))
        val browse = defaultExploreQuery(caps)
        assertEquals(browse, browse.withTimeRange(TimeRange.Week, caps))
    }

    @Test
    fun quickFiltersKeepTheSearchTerms() {
        val searched = defaultExploreQuery(caps).copy(text = "mountain")
        assertEquals("mountain", searched.withSort(SortKey.Relevance, caps).text)
        assertEquals("mountain", searched.withCategoryToggled(WallpaperCategory.People).text)
    }

    @Test
    fun searchSummaryIgnoresQuickFilters() {
        val browse = defaultExploreQuery(caps).withSort(SortKey.Toplist, caps)
        assertFalse(browse.searchSummary().isActive)
    }

    @Test
    fun searchSummaryShowsTermsColourAndOtherFilters() {
        val base = defaultExploreQuery(caps)
        val terms = base.copy(text = " mountain ", requiredTags = listOf("snow"), excludedTags = listOf("city")).searchSummary()
        assertEquals("mountain snow -city", terms.text)
        assertTrue(terms.isActive)
        val colour = base.copy(color = 0x0099CC).searchSummary()
        assertEquals("", colour.text)
        assertEquals(0x0099CC, colour.colour)
        assertTrue(colour.isActive)
        assertEquals("#0099CC", formatHex(0x0099CC))
        val advanced = base.copy(fileType = FileType.Png).searchSummary()
        assertTrue(advanced.hasOtherFilters && advanced.isActive)
        // Orientation and minimum size are quick filters of the chip row, not search terms.
        val quick = base.copy(orientation = OrientationFilter.Landscape, minResolution = Resolution(1920, 1080)).searchSummary()
        assertFalse(quick.isActive)
    }
}
