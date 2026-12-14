package io.github.bruno0416.app.app.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Drawer shortcuts to a Library section (Favourites, Collections, Downloads). */
class AppNavigatorLibraryTest {
    private fun navigator(tab: TopLevelTab = TopLevelTab.Explore) = AppNavigator(
        exploreStack = NavBackStack<NavKey>(Explore),
        libraryStack = NavBackStack<NavKey>(Library()),
        initialTab = tab,
    )

    @Test
    fun aShortcutFromExploreRequestsTheSectionOnAFreshLibraryRoot() {
        // Regression: from Explore the Library entry is not composed; a bare request used to be
        // taken as already applied when the Library first composed, which showed Favourites.
        val nav = navigator(TopLevelTab.Explore)
        nav.openLibrary(LibrarySection.Downloads)

        assertEquals(TopLevelTab.Library, nav.currentTab)
        assertEquals(listOf<NavKey>(Explore, Library(LibrarySection.Downloads)), nav.displayStack)
        assertEquals(LibrarySection.Downloads, nav.librarySectionRequest?.first)
    }

    @Test
    fun aShortcutWhileTheLibraryRootIsShownKeepsItsEntry() {
        val nav = navigator(TopLevelTab.Library)
        nav.openLibrary(LibrarySection.Collections)

        assertEquals(listOf<NavKey>(Explore, Library()), nav.displayStack)
        assertEquals(LibrarySection.Collections, nav.librarySectionRequest?.first)
    }

    @Test
    fun requestsAreNumberedUniquelyAndConsumedOnce() {
        val nav = navigator(TopLevelTab.Library)
        nav.openLibrary(LibrarySection.Downloads)
        val first = nav.librarySectionRequest!!.second
        nav.consumeLibrarySectionRequest(first)
        assertNull(nav.librarySectionRequest)

        nav.openLibrary(LibrarySection.Downloads)
        val second = nav.librarySectionRequest!!.second
        assertNotEquals(first, second)

        // A late acknowledgement of an older request never drops the newer one.
        nav.consumeLibrarySectionRequest(first)
        assertEquals(second, nav.librarySectionRequest?.second)
    }
}
