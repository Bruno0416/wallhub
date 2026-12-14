package io.github.bruno0416.app.features.explore

import androidx.lifecycle.SavedStateHandle
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.FitClass
import io.github.bruno0416.app.core.model.FitFilter
import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.core.model.ProviderSession
import io.github.bruno0416.app.core.model.RefinementStatus
import io.github.bruno0416.app.core.model.ScreenSpec
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.query.QueryDefaults
import io.github.bruno0416.app.core.query.fitFilterFor
import io.github.bruno0416.app.features.explore.presentation.state.AUTO_SCAN_CYCLES
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.features.explore.presentation.viewmodel.ExploreViewModel
import io.github.bruno0416.app.features.explore.presentation.viewmodel.ResultsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * UX-01 (0.6.0): Explore with "Fits my screen" opened on "No matches in the loaded results yet" and
 * needed repeated "Scan more" taps. A call whose whole scan budget matched nothing now continues by
 * itself, a bounded number of times, and a stricter rule saved by 0.5.0 is not kept alive.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ExploreAutoScanTest {
    private val dispatcher = StandardTestDispatcher()
    private val closeScope = TestScope(dispatcher)
    private val repository = FakeExploreRepository()
    private val screen = ScreenSpec(1080, 2400)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = ExploreViewModel(repository, closeScope, SavedStateHandle(), clock = { 1_000L })

    private fun paused(generation: Long) = testPage(generation, emptyList())
        .copy(refinement = RefinementStatus(pagesScanned = 4, itemsDiscarded = 96, budgetExhausted = true))

    /** Answers in order; the last answer repeats. Counts every request. */
    private fun script(vararg answers: (Long) -> io.github.bruno0416.app.core.model.FeedPage): () -> Int {
        var calls = 0
        repository.onNextPage = { handle -> answers[minOf(calls++, answers.lastIndex)](handle.generation) }
        return { calls }
    }

    @Test
    fun firstBudgetWithoutMatchesContinuesByItselfAndShowsTheNextMatches() = runTest(dispatcher) {
        val calls = script(::paused, { testPage(it, listOf("a", "b")) })
        val vm = viewModel()
        advanceUntilIdle()

        assertEquals(listOf("a", "b"), vm.state.value.items.map { it.key.externalId })
        assertEquals(PagingStatus.Idle, vm.state.value.paging)
        assertEquals(2, calls())
    }

    @Test
    fun theAutomaticScanIsBoundedAndThenWaitsForTheUser() = runTest(dispatcher) {
        val calls = script(::paused)
        val vm = viewModel()
        advanceUntilIdle()

        assertEquals(PagingStatus.RefinementPaused, vm.state.value.paging)
        assertEquals(1 + AUTO_SCAN_CYCLES, calls())
        // Nothing else is requested while the screen waits.
        advanceTimeBy(60_000)
        assertEquals(1 + AUTO_SCAN_CYCLES, calls())

        // "Keep looking" grants one more bounded scan.
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(2 * (1 + AUTO_SCAN_CYCLES), calls())
        assertEquals(PagingStatus.RefinementPaused, vm.state.value.paging)
    }

    @Test
    fun theScanningStateShowsWhileThePagesAreChecked() = runTest(dispatcher) {
        var calls = 0
        repository.onNextPage = { handle ->
            if (calls++ == 0) paused(handle.generation) else {
                delay(1_000)
                testPage(handle.generation, listOf("a"))
            }
        }
        val vm = viewModel()
        advanceTimeBy(500)
        runCurrent()
        assertEquals(PagingStatus.Scanning, vm.state.value.paging)
        assertTrue(vm.state.value.items.isEmpty())
        advanceUntilIdle()
        assertEquals(PagingStatus.Idle, vm.state.value.paging)
    }

    @Test
    fun aFilterChangeStopsTheScanOfTheOldQuery() = runTest(dispatcher) {
        val generations = mutableListOf<Long>()
        repository.onNextPage = { handle ->
            generations += handle.generation
            delay(1_000)
            paused(handle.generation)
        }
        val vm = viewModel()
        advanceTimeBy(1_500) // first budget answered; the automatic continuation is in flight
        runCurrent()
        assertEquals(PagingStatus.Scanning, vm.state.value.paging)

        repository.onNextPage = { handle -> generations += handle.generation; testPage(handle.generation, listOf("n")) }
        vm.selectSort(SortKey.Toplist)
        advanceUntilIdle()

        assertEquals(listOf("n"), vm.state.value.items.map { it.key.externalId })
        // The old feed (generation 1) asked twice (first budget, one continuation) and never again.
        assertEquals(2, generations.count { it == 1L })
    }

    @Test
    fun aRateLimitDuringTheScanStopsItWithTheRetryHint() = runTest(dispatcher) {
        var calls = 0
        repository.onNextPage = { handle ->
            if (calls++ == 0) paused(handle.generation) else throw bridgeError(ErrorKind.RateLimited, retryAfterMs = 30_000)
        }
        val vm = viewModel()
        advanceUntilIdle()

        val error = vm.state.value.paging as PagingStatus.Error
        assertEquals(ErrorKind.RateLimited, error.kind)
        assertEquals(30_000L, error.retryAfterMs)
        assertEquals(2, calls) // no retry loop on 429
    }

    @Test
    fun aPageWithMatchesAfterItemsArePausedContinuesOnTheNextScroll() = runTest(dispatcher) {
        val calls = script({ testPage(it, listOf("a")) }, ::paused, { testPage(it, listOf("b")) })
        val vm = viewModel()
        advanceUntilIdle()
        vm.loadMore() // the grid's prefetch near the end
        advanceUntilIdle()

        assertEquals(listOf("a", "b"), vm.state.value.items.map { it.key.externalId })
        assertEquals(3, calls())
    }

    @Test
    fun aSessionSavedWithTheOldStricterFitOpensWithTheCurrentRule() = runTest(dispatcher) {
        val legacy = SearchQuery(fit = FitFilter(screen, FitClass.Compatible, allowUpscaling = false))
        repository.sessions["wallhaven"] = ProviderSession("wallhaven", legacy, updatedAt = 1L)
        repository.defaults = QueryDefaults(DefaultOrientation.FitScreen, screen)
        repository.onNextPage = { testPage(it.generation, listOf("a")) }
        viewModel()
        advanceUntilIdle()

        assertEquals(fitFilterFor(screen), repository.opened.single().fit)
    }

    @Test
    fun showPortraitInsteadReplacesTheFitWithPortrait() = runTest(dispatcher) {
        repository.defaults = QueryDefaults(DefaultOrientation.FitScreen, screen)
        script(::paused)
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(fitFilterFor(screen), vm.state.value.query.fit)

        repository.onNextPage = { testPage(it.generation, listOf("p")) }
        vm.selectOrientation(DefaultOrientation.Portrait)
        advanceUntilIdle()

        assertNull(vm.state.value.query.fit)
        assertEquals(OrientationFilter.Portrait, vm.state.value.query.orientation)
        assertEquals(listOf("p"), vm.state.value.items.map { it.key.externalId })
    }

    @Test
    fun searchResultsScanOnByThemselvesToo() = runTest(dispatcher) {
        val calls = script(::paused, { testPage(it, listOf("r")) })
        val vm = ResultsViewModel(repository, "wallhaven", SearchQuery(), closeScope)
        advanceUntilIdle()

        assertEquals(listOf("r"), vm.state.value.items.map { it.key.externalId })
        assertEquals(2, calls())
    }
}
