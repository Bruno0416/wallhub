package io.github.bruno0416.app.features.explore

import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.features.explore.presentation.viewmodel.ResultsViewModel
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ResultsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val closeScope = TestScope(dispatcher)
    private val repository = FakeExploreRepository()
    private val query = SearchQuery(requiredTags = listOf("forest"))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(q: SearchQuery = query) =
        ResultsViewModel(repository, "wallhaven", q, closeScope, seedGenerator = { "seed0002" })

    @Test
    fun opensTheFixedQueryInItsOwnFeedContext() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a", "b")) }
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(listOf(query), repository.opened)
        assertEquals(listOf("wallhaven"), repository.openedFor)
        assertTrue(repository.contexts.single().startsWith("results-"))
        assertEquals(listOf("a", "b"), vm.state.value.items.map { it.key.externalId })
        assertEquals("Wallhaven", vm.state.value.provider?.descriptor?.displayName)
    }

    @Test
    fun pagesAreAppendedWithoutDuplicatesAndTheEndIsReached() = runTest(dispatcher) {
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
    }

    @Test
    fun authenticationRequiredShowsTheKeySetupNotAGenericError() = runTest(dispatcher) {
        repository.provider = testProvider("alpha-coders", testCapabilities())
        repository.onNextPage = { throw bridgeError(ErrorKind.AuthenticationRequired) }
        val vm = viewModel()
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(ErrorKind.AuthenticationRequired, (state.paging as PagingStatus.Error).kind)
        assertTrue(state.showsKeySetup)
    }

    @Test
    fun firstLoadErrorThenRetry() = runTest(dispatcher) {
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
        assertEquals(1, vm.state.value.items.size)
    }

    @Test
    fun pageCapAndSingleBatchRandomUseTheSameFooterStates() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a"), pageCapReached = true) }
        val capped = viewModel()
        advanceUntilIdle()
        assertEquals(PagingStatus.PageCapReached, capped.state.value.paging)

        repository.provider = testProvider(
            caps = testCapabilities().copy(sorts = listOf(SortKey.Random), defaultSort = SortKey.Random, randomSingleBatch = true, seededRandom = true),
        )
        repository.onNextPage = { testPage(it.generation, listOf("a", "b")) }
        val random = viewModel(SearchQuery(sort = SortKey.Random))
        advanceUntilIdle()
        assertTrue(random.state.value.isSingleBatchRandom)
        assertEquals(PagingStatus.EndReached, random.state.value.paging)

        random.shuffle()
        advanceUntilIdle()
        assertEquals("seed0002", repository.opened.last().seed)
    }

    @Test
    fun favouriteToggleIsOptimisticAndRollsBackOnError() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a")) }
        val vm = viewModel()
        advanceUntilIdle()
        val summary = vm.state.value.items.single()
        repository.onSetFavourite = { _, _ -> throw bridgeError(ErrorKind.DatabaseFailure) }
        vm.toggleFavourite(summary)
        advanceUntilIdle()
        assertFalse(summary.key in vm.state.value.favourites)
    }
}
