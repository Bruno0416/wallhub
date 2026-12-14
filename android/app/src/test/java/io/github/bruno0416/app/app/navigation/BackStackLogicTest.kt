package io.github.bruno0416.app.app.navigation

import androidx.navigation3.runtime.NavKey
import io.github.bruno0416.app.app.navigation.BackStackLogic.BackAction
import io.github.bruno0416.app.app.navigation.BackStackLogic.EntryRole
import io.github.bruno0416.app.app.navigation.BackStackLogic.TransitionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import io.github.bruno0416.app.core.model.SearchQuery
import org.junit.Test

class BackStackLogicTest {
    private fun stacks(explore: List<NavKey> = listOf(Explore), library: List<NavKey> = listOf(Library())) =
        mapOf(TopLevelTab.Explore to explore, TopLevelTab.Library to library)

    @Test
    fun displayIsTheStartStackWhenOnTheStartTab() {
        assertEquals(listOf(Explore, Search), BackStackLogic.display(TopLevelTab.Explore, stacks(explore = listOf(Explore, Search))))
    }

    @Test
    fun displayAppendsTheCurrentTabStackOtherwise() {
        val display = BackStackLogic.display(TopLevelTab.Library, stacks(explore = listOf(Explore, Search), library = listOf(Library(), Settings)))
        assertEquals(listOf(Explore, Search, Library(), Settings), display)
    }

    @Test
    fun backPopsThenGoesToStartTabThenExits() {
        assertEquals(BackAction.PopCurrent, BackStackLogic.backAction(TopLevelTab.Library, stacks(library = listOf(Library(), Settings))))
        assertEquals(BackAction.GoToStartTab, BackStackLogic.backAction(TopLevelTab.Library, stacks()))
        assertEquals(BackAction.PopCurrent, BackStackLogic.backAction(TopLevelTab.Explore, stacks(explore = listOf(Explore, Search))))
        assertEquals(BackAction.Exit, BackStackLogic.backAction(TopLevelTab.Explore, stacks()))
    }

    @Test
    fun bottomBarShowsOnTabRootsOnly() {
        assertTrue(BackStackLogic.isTabRoot(listOf(Explore)))
        assertTrue(BackStackLogic.isTabRoot(listOf(Explore, Library(LibrarySection.Downloads))))
        assertFalse(BackStackLogic.isTabRoot(listOf(Explore, Search)))
        assertFalse(BackStackLogic.isTabRoot(emptyList()))
    }

    @Test
    fun transitionsFollowTheRolesAndDirection() {
        val tab = EntryRole.TabRoot
        val hero = EntryRole.Hero
        val plain = EntryRole.Plain
        assertEquals(TransitionKind.TabSwitch, BackStackLogic.transitionKind(tab, tab, isPop = false))
        assertEquals(TransitionKind.TabSwitch, BackStackLogic.transitionKind(tab, tab, isPop = true))
        assertEquals(TransitionKind.HeroFade, BackStackLogic.transitionKind(tab, hero, isPop = false))
        assertEquals(TransitionKind.HeroFade, BackStackLogic.transitionKind(hero, tab, isPop = true))
        val viewer = EntryRole.Viewer
        assertEquals(TransitionKind.ViewerPush, BackStackLogic.transitionKind(hero, viewer, isPop = false))
        assertEquals(TransitionKind.ViewerPush, BackStackLogic.transitionKind(tab, viewer, isPop = false))
        assertEquals(TransitionKind.ViewerPop, BackStackLogic.transitionKind(viewer, tab, isPop = true))
        assertEquals(TransitionKind.ViewerPop, BackStackLogic.transitionKind(viewer, hero, isPop = true))
        assertEquals(TransitionKind.Push, BackStackLogic.transitionKind(tab, plain, isPop = false))
        assertEquals(TransitionKind.Pop, BackStackLogic.transitionKind(plain, tab, isPop = true))
    }

    @Test
    fun tabRootsAreRecognisedByType() {
        assertEquals(TopLevelTab.Library, TopLevelTab.rootOf(Library(LibrarySection.Collections)))
        assertEquals(TopLevelTab.Explore, TopLevelTab.rootOf(Explore))
        assertEquals(null, TopLevelTab.rootOf(Search))
    }

    /** Pops [stack] the way `AppNavigator.back` does, recording each top destination reached. */
    private fun backThrough(stack: List<NavKey>): List<NavKey> {
        val explore = stack.toMutableList()
        val reached = mutableListOf<NavKey>()
        while (BackStackLogic.backAction(TopLevelTab.Explore, stacks(explore = explore)) == BackAction.PopCurrent) {
            explore.removeAt(explore.lastIndex)
            reached += BackStackLogic.display(TopLevelTab.Explore, stacks(explore = explore)).last()
        }
        assertEquals(BackAction.Exit, BackStackLogic.backAction(TopLevelTab.Explore, stacks(explore = explore)))
        return reached
    }

    @Test
    fun backFromAResultsWallpaperReturnsToItsGridThenExplore() {
        val grid = WallpaperResults("wallhaven", SearchQuery(requiredTags = listOf("space")), "Space")
        val detail = WallpaperDetail(testSummary(), origin = grid.heroOrigin, sequenceId = "seq-1")
        val stack = listOf(Explore, grid, detail)

        assertEquals(stack, BackStackLogic.display(TopLevelTab.Explore, stacks(explore = stack)))
        assertEquals(listOf(grid, Explore), backThrough(stack))
    }

    @Test
    fun backFromColourResultsOpenedInAResultsWallpaperReturnsToTheWallpaper() {
        val grid = WallpaperResults("wallhaven", SearchQuery(requiredTags = listOf("space")), "Space")
        val detail = WallpaperDetail(testSummary(), origin = grid.heroOrigin)
        val palette = WallpaperResults("wallhaven", SearchQuery(palette = listOf(1, 2)), "Palette")
        val stack = listOf(Explore, grid, detail, palette)
        assertEquals(detail, backThrough(stack).first())
    }

    @Test
    fun resultsNavigationUsesTheSharedTransitions() {
        val hero = EntryRole.Hero
        val viewer = EntryRole.Viewer
        // Explore -> grid (results, hero role) -> viewer and back.
        assertEquals(TransitionKind.ViewerPush, BackStackLogic.transitionKind(hero, viewer, isPop = false))
        assertEquals(TransitionKind.ViewerPop, BackStackLogic.transitionKind(viewer, hero, isPop = true))
    }

    @Test
    fun resultsGridsShareTheResultsHeroScope() {
        val grid = WallpaperResults("wallhaven", SearchQuery(requiredTags = listOf("space")), "Space")
        val colour = WallpaperResults("wallhaven", SearchQuery(color = 0x112233), "#112233")
        assertEquals("results", colour.heroOrigin)
        assertEquals("results", grid.heroOrigin)
    }

    @Test
    fun resultsRoutesAreSaveable() {
        val json = kotlinx.serialization.json.Json
        val grid = WallpaperResults("wallhaven", SearchQuery(requiredTags = listOf("cosmic")), "Cosmic")
        assertEquals(grid, json.decodeFromString(WallpaperResults.serializer(), json.encodeToString(WallpaperResults.serializer(), grid)))
    }

    private fun testSummary() = io.github.bruno0416.app.core.model.WallpaperSummary(
        key = io.github.bruno0416.app.core.model.WallpaperKey("wallhaven", "aurora"),
        width = 1365,
        height = 2048,
        rating = io.github.bruno0416.app.core.model.ContentRating.Safe,
        thumbUrl = "https://example.test/t.jpg",
        previewUrl = "https://example.test/p.jpg",
        originalUrl = "https://example.test/o.jpg",
        pageUrl = "https://example.test/w",
    )
}
