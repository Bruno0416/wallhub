package io.github.bruno0416.app.features.explore

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TimeRange
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.features.explore.presentation.state.ExploreEffect
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.features.explore.presentation.viewmodel.ExploreViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExploreViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val closeScope = TestScope(dispatcher)
    private val repository = FakeExploreRepository()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = ExploreViewModel(repository, closeScope)

    @Test
    fun firstLoadShowsItemsWithTheProviderDefaults() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a", "b")) }
        val vm = viewModel()
        assertEquals(PagingStatus.LoadingFirst, vm.state.value.paging)

        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(listOf("a", "b"), state.items.map { it.key.externalId })
        assertEquals(PagingStatus.Idle, state.paging)
        assertEquals("Wallhaven", state.provider?.descriptor?.displayName)
        assertEquals(listOf(WallpaperCategory.General, WallpaperCategory.Anime), state.query.categories)
        assertEquals(1, repository.opened.size)
    }

    @Test
    fun nextPageAppendsWithoutDuplicatesAndReachesTheEnd() = runTest(dispatcher) {
        val pages = ArrayDeque(
            listOf(
                { g: Long -> testPage(g, listOf("a", "b")) },
                { g: Long -> testPage(g, listOf("b", "c"), endReached = true, page = 2) },
            ),
        )
        repository.onNextPage = { pages.removeFirst()(it.generation) }
        val vm = viewModel()
        advanceUntilIdle()

        vm.loadMore()
        advanceUntilIdle()

        assertEquals(listOf("a", "b", "c"), vm.state.value.items.map { it.key.externalId })
        assertEquals(PagingStatus.EndReached, vm.state.value.paging)
        vm.loadMore() // no-op at the end
        advanceUntilIdle()
        assertEquals(3, vm.state.value.items.size)
    }

    @Test
    fun firstLoadErrorThenRetrySucceeds() = runTest(dispatcher) {
        var failing = true
        repository.onNextPage = {
            if (failing) throw bridgeError(ErrorKind.Offline)
            testPage(it.generation, listOf("a"))
        }
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(PagingStatus.Error(ErrorKind.Offline, null, initial = true), vm.state.value.paging)

        failing = false
        vm.retry()
        advanceUntilIdle()

        assertEquals(PagingStatus.Idle, vm.state.value.paging)
        assertEquals(1, vm.state.value.items.size)
    }

    @Test
    fun rateLimitKeepsTheRetryAfterHint() = runTest(dispatcher) {
        repository.onNextPage = { throw bridgeError(ErrorKind.RateLimited, retryAfterMs = 30_000) }
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(PagingStatus.Error(ErrorKind.RateLimited, 30_000, initial = true), vm.state.value.paging)
    }

    @Test
    fun nextPageErrorIsInlineAndRetryLoadsAgain() = runTest(dispatcher) {
        var calls = 0
        repository.onNextPage = {
            when (calls++) {
                0 -> testPage(it.generation, listOf("a"))
                1 -> throw bridgeError(ErrorKind.Timeout)
                else -> testPage(it.generation, listOf("b"), endReached = true, page = 2)
            }
        }
        val vm = viewModel()
        advanceUntilIdle()

        vm.loadMore()
        advanceUntilIdle()
        assertEquals(PagingStatus.Error(ErrorKind.Timeout, null, initial = false), vm.state.value.paging)
        assertEquals(1, vm.state.value.items.size)

        vm.retry()
        advanceUntilIdle()
        assertEquals(listOf("a", "b"), vm.state.value.items.map { it.key.externalId })
        assertEquals(PagingStatus.EndReached, vm.state.value.paging)
    }

    @Test
    fun pageOfAnOldGenerationIsIgnored() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation - 1, listOf("stale")) }
        val vm = viewModel()
        advanceUntilIdle()

        assertTrue(vm.state.value.items.isEmpty())
        assertEquals(PagingStatus.LoadingFirst, vm.state.value.paging)
    }

    @Test
    fun changingTheQueryDropsTheInFlightPageAndReopensTheFeed() = runTest(dispatcher) {
        val slow = CompletableDeferred<Unit>()
        var first = true
        repository.onNextPage = { handle ->
            if (first) {
                first = false
                slow.await()
                testPage(handle.generation, listOf("old"))
            } else {
                testPage(handle.generation, listOf("new"))
            }
        }
        val vm = viewModel()
        advanceUntilIdle()

        vm.selectSort(SortKey.Relevance)
        advanceUntilIdle()
        slow.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("new"), vm.state.value.items.map { it.key.externalId })
        assertEquals(SortKey.Relevance, vm.state.value.query.sort)
        assertEquals(2, repository.opened.size)
    }

    @Test
    fun toplistGetsTheDefaultTimeRangeAndCategoriesKeepOneSelected() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()

        vm.selectSort(SortKey.Toplist)
        advanceUntilIdle()
        assertEquals(TimeRange.Month, vm.state.value.query.timeRange)

        vm.toggleCategory(WallpaperCategory.Anime)
        advanceUntilIdle()
        vm.toggleCategory(WallpaperCategory.General) // last one: refused
        advanceUntilIdle()
        assertEquals(listOf(WallpaperCategory.General), vm.state.value.query.categories)
    }

    @Test
    fun failedFavouriteIsRolledBackWithAnEffect() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a")) }
        repository.onSetFavourite = { _, _ -> throw bridgeError(ErrorKind.DatabaseFailure) }
        val vm = viewModel()
        val effects = mutableListOf<ExploreEffect>()
        backgroundScope.launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) { vm.effects.collect { effects += it } }
        advanceUntilIdle()
        val summary = vm.state.value.items.first()

        vm.toggleFavourite(summary)
        assertTrue(summary.key in vm.state.value.favourites) // optimistic
        advanceUntilIdle()

        assertTrue(summary.key !in vm.state.value.favourites)
        assertEquals(listOf<ExploreEffect>(ExploreEffect.FavouriteFailed(ErrorKind.DatabaseFailure)), effects.toList())
    }

    @Test
    fun successfulFavouriteSticks() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a")) }
        val vm = viewModel()
        advanceUntilIdle()
        val summary = vm.state.value.items.first()

        vm.toggleFavourite(summary)
        advanceUntilIdle()
        assertTrue(summary.key in vm.state.value.favourites)

        vm.toggleFavourite(summary)
        advanceUntilIdle()
        assertTrue(summary.key !in vm.state.value.favourites)
    }

    @Test
    fun clearingTheViewModelClosesTheFeed() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a")) }
        val store = ViewModelStore()
        val factory = viewModelFactory { initializer { ExploreViewModel(repository, closeScope) } }
        ViewModelProvider.create(store, factory)[ExploreViewModel::class.java]
        advanceUntilIdle()

        store.clear()
        closeScope.advanceUntilIdle()

        assertEquals(listOf(1L), repository.closed)
    }

    @Test
    fun providerFailureOffersRetryThatStartsOver() = runTest(dispatcher) {
        repository.providerError = bridgeError(ErrorKind.Offline)
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(PagingStatus.Error(ErrorKind.Offline, null, initial = true), vm.state.value.paging)

        repository.providerError = null
        repository.onNextPage = { testPage(it.generation, listOf("a")) }
        vm.retry()
        advanceUntilIdle()
        assertEquals(1, vm.state.value.items.size)
    }

    @Test
    fun theAppliedQueryIsRestoredFromSavedStateAfterProcessDeath() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a")) }
        val saved = SavedStateHandle()
        val first = ExploreViewModel(repository, closeScope, saved)
        advanceUntilIdle()
        first.submitSearch(SearchQuery(text = "mountains"))
        advanceUntilIdle()

        val reborn = ExploreViewModel(repository, closeScope, saved)
        advanceUntilIdle()

        assertEquals("mountains", reborn.state.value.query.text)
        assertEquals("mountains", repository.opened.last().text)
    }
}
