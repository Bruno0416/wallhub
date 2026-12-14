package io.github.bruno0416.app.features.explore

import androidx.lifecycle.SavedStateHandle
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.RefinementStatus
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.features.explore.presentation.state.AUTO_SCAN_CYCLES
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.features.explore.presentation.state.pagingAfter
import io.github.bruno0416.app.features.explore.presentation.state.shouldLoadMore
import io.github.bruno0416.app.features.explore.presentation.state.toUiKind
import io.github.bruno0416.app.features.explore.presentation.viewmodel.ExploreViewModel
import io.github.bruno0416.app.features.explore.presentation.viewmodel.ResultsViewModel
import io.github.bruno0416.app.shared.components.ErrorUiKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** Regression tests of the v0.2.0 QA findings in the Explore and Results view models. */
@OptIn(ExperimentalCoroutinesApi::class)
class ExploreRegressionTest {
    private val dispatcher = StandardTestDispatcher()
    private val closeScope = TestScope(dispatcher)
    private val repository = FakeExploreRepository()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = ExploreViewModel(repository, closeScope, SavedStateHandle(), clock = { 1_000L })

    private fun pausedPage(generation: Long) =
        testPage(generation, emptyList()).copy(refinement = RefinementStatus(pagesScanned = 5, itemsDiscarded = 120, budgetExhausted = true))

    // D2-3 ------------------------------------------------------------------------------------

    @Test
    fun anEmptyPageWithAnExhaustedRefinementBudgetPausesInsteadOfLoadingOn() = runTest(dispatcher) {
        repository.onNextPage = { pausedPage(it.generation) }
        var requests = 0
        val counting = repository.onNextPage
        repository.onNextPage = { requests++; counting(it) }
        val vm = viewModel()
        advanceUntilIdle()

        assertEquals(PagingStatus.RefinementPaused, vm.state.value.paging)
        assertFalse(shouldLoadMore(-1, 0, vm.state.value.paging)) // the grid never auto-loads from here
        // One automatic continuation (AUTO_SCAN_CYCLES), then the user decides.
        assertEquals(1 + AUTO_SCAN_CYCLES, requests)

        // "Keep looking" continues the feed.
        repository.onNextPage = { testPage(it.generation, listOf("a")) }
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(PagingStatus.Idle, vm.state.value.paging)
        assertEquals(listOf("a"), vm.state.value.items.map { it.key.externalId })
    }

    @Test
    fun aPageWithItemsKeepsPagingEvenWhenTheBudgetRanOut() {
        val page = testPage(1, listOf("a")).copy(refinement = RefinementStatus(5, 10, true))
        assertEquals(PagingStatus.Idle, pagingAfter(page, null, SearchQuery()))
        assertEquals(PagingStatus.RefinementPaused, pagingAfter(pausedPage(1), null, SearchQuery()))
    }

    @Test
    fun resultsScreenPausesAndScansOnToo() = runTest(dispatcher) {
        repository.onNextPage = { pausedPage(it.generation) }
        val vm = ResultsViewModel(repository, "wallhaven", SearchQuery(), closeScope)
        advanceUntilIdle()
        assertEquals(PagingStatus.RefinementPaused, vm.state.value.paging)

        repository.onNextPage = { testPage(it.generation, listOf("z"), endReached = true) }
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(PagingStatus.EndReached, vm.state.value.paging)
    }

    // D2-5 / E-2 ------------------------------------------------------------------------------

    @Test
    fun aNewQueryDropsTheAnchorOfTheOldOne() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a", "b", "c")) }
        val vm = viewModel()
        advanceUntilIdle()
        vm.onFirstVisibleIndex(2)

        vm.selectSort(SortKey.Toplist)
        advanceUntilIdle()
        repository.switchTo(testProvider("alphacoders"))
        advanceUntilIdle()

        assertNull(repository.savedSessions.single().anchorExternalId)
    }

    @Test
    fun stoppingExploreSavesTheSessionOnlyWhenItChanged() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a", "b", "c")) }
        val vm = viewModel()
        advanceUntilIdle()
        vm.onFirstVisibleIndex(1)

        vm.persistCurrentSession()
        advanceUntilIdle()
        vm.persistCurrentSession()
        advanceUntilIdle()
        assertEquals(listOf("b"), repository.savedSessions.map { it.anchorExternalId })

        vm.onFirstVisibleIndex(2)
        vm.persistCurrentSession()
        advanceUntilIdle()
        assertEquals(listOf("b", "c"), repository.savedSessions.map { it.anchorExternalId })
    }

    // D2-7 ------------------------------------------------------------------------------------

    @Test
    fun resumingAfterACredentialErrorRetriesOnlyOnceWhileNothingChanged() = runTest(dispatcher) {
        repository.provider = testProvider(auth = AuthMode.RequiredApiKey, hasCredential = true)
        repository.onNextPage = { throw bridgeError(ErrorKind.InvalidApiKey) }
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(1, repository.opened.size)

        repeat(3) {
            vm.refreshLocalState()
            advanceUntilIdle()
        }

        assertEquals(2, repository.opened.size) // one retry, not one per resume
    }

    // D2-8 ------------------------------------------------------------------------------------

    @Test
    fun fastProviderSwitchingNeverOpensTheIntermediateProvider() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a")) }
        val vm = viewModel()
        advanceUntilIdle()
        repository.onSession = { id -> delay(100); repository.sessions[id] }

        repository.switchTo(testProvider("second"))
        advanceTimeBy(50) // the switch to "second" is waiting for its session
        repository.switchTo(testProvider("third"))
        advanceUntilIdle()

        assertEquals(listOf("wallhaven", "third"), repository.openedFor)
        assertEquals("Third", vm.state.value.provider?.descriptor?.displayName)
        // The leaving provider's session is saved exactly once, despite the cancelled switch.
        assertEquals(listOf("wallhaven"), repository.savedSessions.map { it.providerId })
    }

    // D2-9 ------------------------------------------------------------------------------------

    @Test
    fun aCancelledNextPageReturnsToIdleInsteadOfSpinningForever() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a")) }
        val vm = viewModel()
        advanceUntilIdle()

        repository.onNextPage = { throw bridgeError(ErrorKind.Cancelled) }
        vm.loadMore()
        advanceUntilIdle()

        assertEquals(PagingStatus.Idle, vm.state.value.paging)
    }

    // D2-11 -----------------------------------------------------------------------------------

    @Test
    fun timeoutIsShownAsOfflineLikeTheSharedMapping() {
        assertEquals(ErrorUiKind.Offline, ErrorKind.Timeout.toUiKind())
    }
}
