package io.github.bruno0416.app.features.explore

import androidx.lifecycle.SavedStateHandle
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.features.explore.domain.withoutSearchTerms
import io.github.bruno0416.app.features.explore.presentation.state.ExploreReselect
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.features.explore.presentation.viewmodel.ExploreViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Tapping the selected Explore tab: open the search form, or leave an applied search for home. */
@OptIn(ExperimentalCoroutinesApi::class)
class ExploreReselectTest {
    private val dispatcher = StandardTestDispatcher()
    private val closeScope = TestScope(dispatcher)
    private val repository = FakeExploreRepository()
    private var now = 10_000L

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()) =
        ExploreViewModel(repository, closeScope, saved, clock = { now })

    @Test
    fun onTheHomeFeedTheTapOpensTheSearchFormAndChangesNothing() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        val opened = repository.opened.size

        assertFalse(vm.state.value.searchActive)
        assertEquals(ExploreReselect.OpenSearch, vm.reselect(mayOpenSearch = true))
        advanceUntilIdle()
        assertEquals("no new feed", opened, repository.opened.size)
    }

    @Test
    fun anAppliedTextSearchReturnsToTheHomeFiltersItLeft() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        vm.selectSort(SortKey.Toplist)
        vm.toggleCategory(WallpaperCategory.People)
        advanceUntilIdle()
        val home = vm.state.value.query

        vm.submitSearch(SearchQuery(text = "mountains", sort = SortKey.Relevance))
        advanceUntilIdle()
        assertTrue(vm.state.value.searchActive)

        assertEquals(ExploreReselect.ReturnedHome, vm.reselect(mayOpenSearch = true))
        advanceUntilIdle()

        assertFalse(vm.state.value.searchActive)
        assertEquals(home, vm.state.value.query)
        assertEquals(home, repository.opened.last())
    }

    @Test
    fun aColourSearchWithAnEmptyTextIsAnAppliedSearchToo() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        vm.submitSearch(SearchQuery(color = 0x336699))
        advanceUntilIdle()
        assertEquals("", vm.state.value.query.text)
        assertTrue(vm.state.value.searchActive)

        assertEquals(ExploreReselect.ReturnedHome, vm.reselect(mayOpenSearch = true))
        advanceUntilIdle()
        assertNull(vm.state.value.query.color)
    }

    @Test
    fun aLateResponseOfTheAbandonedSearchNeverReachesTheHomeFeed() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        val slow = CompletableDeferred<Unit>()
        repository.onNextPage = { handle ->
            if (repository.opened.last().text == "slow") {
                slow.await()
                testPage(handle.generation, listOf("search-result"))
            } else {
                testPage(handle.generation, listOf("home"))
            }
        }
        vm.submitSearch(SearchQuery(text = "slow"))
        advanceUntilIdle()
        assertEquals(PagingStatus.LoadingFirst, vm.state.value.paging)

        vm.reselect(mayOpenSearch = true)
        advanceUntilIdle()
        slow.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("home"), vm.state.value.items.map { it.key.externalId })
        assertFalse(vm.state.value.searchActive)
    }

    @Test
    fun theSecondTapOfADoubleTapDoesNotReopenTheForm() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        vm.submitSearch(SearchQuery(text = "sea"))
        advanceUntilIdle()

        assertEquals(ExploreReselect.ReturnedHome, vm.reselect(mayOpenSearch = true))
        now += 100
        assertEquals(ExploreReselect.Ignored, vm.reselect(mayOpenSearch = true))
        now += 1_000
        assertEquals(ExploreReselect.OpenSearch, vm.reselect(mayOpenSearch = true))
    }

    @Test
    fun afterPoppingDeeperScreensTheTapOnlyLeavesTheSearch() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(ExploreReselect.Ignored, vm.reselect(mayOpenSearch = false))
    }

    @Test
    fun withoutARememberedHomeTheSearchCriteriaAreDroppedAndTheFiltersKept() = runTest(dispatcher) {
        // Process death: the remembered home is in the saved state; without it the query is stripped.
        val query = SearchQuery(
            text = "a", tagId = "7", similarTo = "x", color = 1, palette = listOf(1, 2), requiredTags = listOf("t"),
            categories = listOf(WallpaperCategory.Anime), sort = SortKey.Toplist,
        )
        val home = query.withoutSearchTerms()
        assertEquals("", home.text)
        assertNull(home.tagId)
        assertNull(home.similarTo)
        assertNull(home.color)
        assertTrue(home.palette.isEmpty() && home.requiredTags.isEmpty())
        assertEquals(listOf(WallpaperCategory.Anime), home.categories)
        assertEquals(SortKey.Toplist, home.sort)
    }

    @Test
    fun theRememberedHomeSurvivesProcessDeath() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val first = viewModel(saved)
        advanceUntilIdle()
        first.selectSort(SortKey.Toplist)
        advanceUntilIdle()
        val home = first.state.value.query
        first.submitSearch(SearchQuery(text = "forest"))
        advanceUntilIdle()

        val reborn = viewModel(saved)
        advanceUntilIdle()
        assertEquals("forest", reborn.state.value.query.text)
        reborn.reselect(mayOpenSearch = true)
        advanceUntilIdle()
        assertEquals(home, reborn.state.value.query)
    }
}
