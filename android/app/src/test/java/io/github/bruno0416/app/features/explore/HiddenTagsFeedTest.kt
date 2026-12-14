package io.github.bruno0416.app.features.explore

import androidx.lifecycle.SavedStateHandle
import io.github.bruno0416.app.core.model.ExclusionMode
import io.github.bruno0416.app.core.model.ExclusionStatus
import io.github.bruno0416.app.core.model.RefinementStatus
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.features.explore.presentation.state.HiddenTagsReload
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.features.explore.presentation.viewmodel.ExploreViewModel
import io.github.bruno0416.app.features.explore.presentation.viewmodel.ResultsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** UX-08: feeds reopen when the hidden tags change, and report how they applied. */
@OptIn(ExperimentalCoroutinesApi::class)
class HiddenTagsFeedTest {
    private val dispatcher = StandardTestDispatcher()
    private val closeScope = TestScope(dispatcher)
    private val repository = FakeExploreRepository()
    private val revision = MutableStateFlow(0L)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun explore() = ExploreViewModel(repository, closeScope, SavedStateHandle(), hiddenTagsRevision = revision)

    private fun results(query: SearchQuery = SearchQuery(requiredTags = listOf("forest"))) =
        ResultsViewModel(repository, "wallhaven", query, closeScope, savedState = SavedStateHandle(), hiddenTagsRevision = revision)

    @Test fun reloadRunsAtOnceWhileShownAndOnceWhenShownAgain() {
        var reloads = 0
        val reload = HiddenTagsReload { reloads++ }
        reload.onChanged()
        assertEquals(1, reloads)
        reload.onHidden()
        reload.onChanged()
        reload.onChanged()
        assertEquals(1, reloads)
        reload.onShown()
        assertEquals(2, reloads)
        reload.onShown()
        assertEquals(2, reloads)
    }

    @Test fun exploreReopensItsFeedWithTheSameQueryWhenHiddenTagsChange() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a", "b")) }
        val vm = explore()
        advanceUntilIdle()
        vm.selectSort(SortKey.Relevance)
        advanceUntilIdle()
        val query = vm.state.value.query
        val opens = repository.opened.size

        revision.value = 1
        advanceUntilIdle()

        assertEquals(opens + 1, repository.opened.size)
        assertEquals(query, repository.opened.last())
        assertEquals(query, vm.state.value.query)
        assertEquals(listOf("a", "b"), vm.state.value.items.map { it.key.externalId })
    }

    @Test fun theInitialRevisionDoesNotReopen() = runTest(dispatcher) {
        revision.value = 7
        val vm = explore()
        advanceUntilIdle()
        assertEquals(1, repository.opened.size)
        assertEquals(PagingStatus.EndReached, vm.state.value.paging)
    }

    @Test fun aCoveredExploreWaitsUntilItIsShownAgain() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a")) }
        val vm = explore()
        advanceUntilIdle()
        vm.onHidden()
        revision.value = 1
        advanceUntilIdle()
        assertEquals(1, repository.opened.size)

        vm.refreshLocalState()
        advanceUntilIdle()
        assertEquals(2, repository.opened.size)
    }

    @Test fun resultsReopenKeepingTheEditedQuery() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a")) }
        val vm = results()
        advanceUntilIdle()
        vm.selectSort(SortKey.Relevance)
        advanceUntilIdle()
        val edited = vm.state.value.query

        revision.value = 1
        advanceUntilIdle()

        assertEquals(edited, repository.opened.last())
        assertEquals(3, repository.opened.size)
        assertTrue(repository.contexts.all { it.startsWith("results-") })
    }

    @Test fun theFeedKeepsTheEngineExclusionReportOfItsLastPage() = runTest(dispatcher) {
        val lifted = ExclusionStatus(active = 3, mode = ExclusionMode.Native, lifted = listOf("forest"))
        repository.onNextPage = { testPage(it.generation, listOf("a")).copy(exclusions = lifted) }
        val vm = results()
        advanceUntilIdle()
        assertEquals(lifted, vm.state.value.exclusions)

        // A reopened feed starts without a report until its first page answers.
        repository.onNextPage = { testPage(it.generation, listOf("a")) }
        revision.value = 1
        advanceUntilIdle()
        assertNull(vm.state.value.exclusions)
    }

    @Test fun pagesEmptiedByHiddenTagsPauseForTheUserInsteadOfLooping() = runTest(dispatcher) {
        var calls = 0
        repository.onNextPage = { handle ->
            calls++
            testPage(handle.generation, emptyList()).copy(
                refinement = RefinementStatus(pagesScanned = 4, itemsDiscarded = 96, budgetExhausted = true),
                exclusions = ExclusionStatus(active = 2, mode = ExclusionMode.LocalRefinement),
            )
        }
        val vm = results()
        advanceUntilIdle()

        // One automatic continuation (AUTO_SCAN_CYCLES), then the manual "scan more" state.
        assertEquals(2, calls)
        assertEquals(PagingStatus.RefinementPaused, vm.state.value.paging)
        assertTrue(!vm.state.value.isEmptyResult)
        advanceUntilIdle()
        assertEquals(2, calls)

        // The user scans on: one more cycle, then paused again.
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(4, calls)
        assertEquals(PagingStatus.RefinementPaused, vm.state.value.paging)
    }
}
