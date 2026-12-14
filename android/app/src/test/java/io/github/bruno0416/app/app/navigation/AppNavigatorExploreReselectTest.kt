package io.github.bruno0416.app.app.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.WallpaperSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A tap on the Explore tab while Explore is selected: the search shortcut and the way home. */
class AppNavigatorExploreReselectTest {
    private fun navigator(vararg explore: NavKey, tab: TopLevelTab = TopLevelTab.Explore) = AppNavigator(
        exploreStack = NavBackStack(*(listOf<NavKey>(Explore) + explore).toTypedArray()),
        libraryStack = NavBackStack<NavKey>(Library()),
        initialTab = tab,
    )

    @Test
    fun atTheRootTheTapIsHandedToExploreAndMayOpenTheSearchForm() {
        val nav = navigator()
        nav.selectTab(TopLevelTab.Explore)

        assertEquals(listOf<NavKey>(Explore), nav.displayStack)
        assertTrue(nav.exploreReselect!!.mayOpenSearch)
    }

    @Test
    fun withTheSearchFormOpenTheFormStaysAndOnlyTakesFocusAgain() {
        val nav = navigator(Search)
        val before = nav.searchFocusRequest
        nav.selectTab(TopLevelTab.Explore)
        nav.selectTab(TopLevelTab.Explore)

        assertEquals(listOf<NavKey>(Explore, Search), nav.displayStack)
        assertEquals(before + 2, nav.searchFocusRequest)
        assertNull("no second search screen, no reset", nav.exploreReselect)
    }

    @Test
    fun aboveTheRootTheTapPopsHomeAndLeavesTheSearchWithoutOpeningTheForm() {
        val results = WallpaperResults("wallhaven", SearchQuery(tagId = "1"), "tag")
        val nav = navigator(results, WallpaperDetail(WallpaperSummaryStub))
        nav.selectTab(TopLevelTab.Explore)

        assertEquals(listOf<NavKey>(Explore), nav.displayStack)
        assertFalse(nav.exploreReselect!!.mayOpenSearch)
    }

    @Test
    fun rapidTapsKeepOnlyTheNewestRequestAndEachIsConsumedOnce() {
        val nav = navigator()
        nav.selectTab(TopLevelTab.Explore)
        val first = nav.exploreReselect!!.id
        nav.selectTab(TopLevelTab.Explore)
        val second = nav.exploreReselect!!.id
        assertNotEquals(first, second)

        nav.consumeExploreReselect(first)
        assertEquals(second, nav.exploreReselect?.id)
        nav.consumeExploreReselect(second)
        assertNull(nav.exploreReselect)
    }

    @Test
    fun selectingExploreFromTheLibraryIsAPlainTabSwitch() {
        val results = WallpaperResults("wallhaven", SearchQuery(tagId = "1"), "tag")
        val nav = navigator(results, tab = TopLevelTab.Library)
        nav.selectTab(TopLevelTab.Explore)

        assertEquals(TopLevelTab.Explore, nav.currentTab)
        assertEquals("the Explore stack is restored as it was", listOf<NavKey>(Explore, results), nav.displayStack)
        assertNull(nav.exploreReselect)
    }

    @Test
    fun reselectingTheLibraryStillReturnsToItsRoot() {
        val nav = AppNavigator(
            exploreStack = NavBackStack<NavKey>(Explore),
            libraryStack = NavBackStack<NavKey>(Library(), CollectionDetail(1, "c")),
            initialTab = TopLevelTab.Library,
        )
        nav.selectTab(TopLevelTab.Library)
        assertEquals(listOf<NavKey>(Explore, Library()), nav.displayStack)
        assertNull(nav.exploreReselect)
    }

    private companion object {
        val WallpaperSummaryStub: WallpaperSummary =
            io.github.bruno0416.app.features.explore.testSummary("w1")
    }
}
