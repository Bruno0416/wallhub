package io.github.bruno0416.app.features.explore

import androidx.lifecycle.SavedStateHandle
import io.github.bruno0416.app.core.model.FeedPage
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.features.explore.presentation.viewmodel.ResultsViewModel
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** UX-05: the Results screen's quick filters, generations and restore. */
@OptIn(ExperimentalCoroutinesApi::class)
class ResultsFiltersTest {
    private val dispatcher = StandardTestDispatcher()
    private val closeScope = TestScope(dispatcher)
    private val repository = FakeExploreRepository()
    private val tagQuery = SearchQuery(tagId = "42", categories = listOf(WallpaperCategory.General, WallpaperCategory.Anime))

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(query: SearchQuery = tagQuery, saved: SavedStateHandle = SavedStateHandle()) =
        ResultsViewModel(repository, "wallhaven", query, closeScope, seedGenerator = { "seed0003" }, savedState = saved)

    @Test fun aFilterChangeReopensTheFeedWithTheCriterionKept() = runTest(dispatcher) {
        repository.provider = testProvider(caps = testCapabilities().copy(tagIdFilter = true))
        repository.onNextPage = { testPage(it.generation, listOf("g${it.generation}")) }
        val vm = viewModel()
        advanceUntilIdle()

        vm.toggleCategory(WallpaperCategory.Anime)
        advanceUntilIdle()

        val last = repository.opened.last()
        assertEquals("42", last.tagId)
        assertEquals(listOf(WallpaperCategory.General), last.categories)
        assertEquals(listOf("g2"), vm.state.value.items.map { it.key.externalId })
    }

    @Test fun aPageOfTheReplacedFeedNeverShows() = runTest(dispatcher) {
        val firstPage = CompletableDeferred<FeedPage>()
        repository.onNextPage = { handle ->
            if (handle.generation == 1L) firstPage.await() else testPage(handle.generation, listOf("new"))
        }
        val vm = viewModel(SearchQuery(requiredTags = listOf("forest")))
        advanceUntilIdle()
        vm.selectSort(SortKey.Relevance)
        firstPage.complete(testPage(1, listOf("stale")))
        advanceUntilIdle()
        assertEquals(listOf("new"), vm.state.value.items.map { it.key.externalId })
    }

    @Test fun aSortTheModeCannotCarryIsNotSent() = runTest(dispatcher) {
        // Alpha Coders-like: the single-batch random sort cannot be combined with an exact tag.
        repository.provider = testProvider(
            id = "alpha-coders",
            caps = testCapabilities().copy(tagIdFilter = true, randomSingleBatch = true, sorts = listOf(SortKey.DateAdded, SortKey.Random)),
        )
        val vm = viewModel(SearchQuery(tagId = "7"))
        advanceUntilIdle()
        vm.selectSort(SortKey.Random)
        advanceUntilIdle()
        assertEquals(1, repository.opened.size)
        assertEquals(SortKey.DateAdded, vm.state.value.query.sort)
    }

    @Test fun pagingKeepsTheRandomSeed() = runTest(dispatcher) {
        repository.provider = testProvider(caps = testCapabilities().copy(sorts = listOf(SortKey.DateAdded, SortKey.Random), seededRandom = true))
        repository.onNextPage = { testPage(it.generation, listOf("p${repository.opened.size}-${it.generation}")) }
        val query = SearchQuery(color = 0x660000, sort = SortKey.Random, seed = "abc123")
        val vm = viewModel(query)
        advanceUntilIdle()
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(listOf(query), repository.opened)
        assertEquals("abc123", vm.state.value.query.seed)
    }

    @Test fun theEditedQueryIsRestoredByANewViewModel() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val first = viewModel(saved = saved)
        advanceUntilIdle()
        first.selectSort(SortKey.Relevance)
        advanceUntilIdle()

        val second = viewModel(saved = saved)
        advanceUntilIdle()
        assertEquals(SortKey.Relevance, second.state.value.query.sort)
        assertEquals(SortKey.Relevance, repository.opened.last().sort)
        assertEquals(tagQuery, second.initialQuery)
    }

    @Test fun removingTheCriterionBrowsesWithTheSameFiltersAndResetRestoresIt() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        vm.toggleCategory(WallpaperCategory.Anime)
        vm.removeCriterion()
        advanceUntilIdle()
        assertNull(vm.state.value.query.tagId)
        assertEquals(listOf(WallpaperCategory.General), vm.state.value.query.categories)

        vm.resetFilters()
        advanceUntilIdle()
        assertEquals(tagQuery, vm.state.value.query)
        assertEquals(tagQuery, repository.opened.last())
    }

    @Test fun aRequiredKeyShowsTheSetupWithoutARequest() = runTest(dispatcher) {
        repository.provider = testProvider(
            id = "alpha-coders",
            auth = io.github.bruno0416.app.core.model.AuthMode.RequiredApiKey,
            hasCredential = false,
        )
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(0, repository.opened.size)
        assertEquals(PagingStatus.Idle, vm.state.value.paging)
        assertEquals(true, vm.state.value.showsKeySetup)
    }

    @Test fun aRateLimitKeepsTheProviderWaitTime() = runTest(dispatcher) {
        repository.onNextPage = { throw bridgeError(io.github.bruno0416.app.core.model.ErrorKind.RateLimited, retryAfterMs = 42_000) }
        val vm = viewModel()
        advanceUntilIdle()
        val error = vm.state.value.paging as PagingStatus.Error
        assertEquals(42_000L, error.retryAfterMs)
        // Nothing retries by itself.
        advanceUntilIdle()
        assertEquals(1, repository.opened.size)
    }

    @Test fun aColourIsResolvedToTheNativePaletteBeforeItIsApplied() = runTest(dispatcher) {
        repository.provider = testProvider(caps = testCapabilities().copy(colorFilter = FilterSupport.Native, colorPalette = listOf(0x660000)))
        repository.nearest = { 0x660000 }
        val vm = viewModel(SearchQuery(requiredTags = listOf("forest")))
        advanceUntilIdle()
        vm.selectColour(0x650101)
        advanceUntilIdle()
        assertEquals(0x660000, repository.opened.last().color)
    }
}
