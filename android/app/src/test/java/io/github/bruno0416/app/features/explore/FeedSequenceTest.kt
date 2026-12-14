package io.github.bruno0416.app.features.explore

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.features.explore.presentation.state.ExploreEffect
import io.github.bruno0416.app.features.explore.presentation.viewmodel.ExploreViewModel
import io.github.bruno0416.app.features.explore.presentation.viewmodel.ResultsViewModel
import io.github.bruno0416.app.shared.sequence.SequencePaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FeedSequenceTest {
    private val dispatcher = StandardTestDispatcher()
    private val closeScope = TestScope(dispatcher)
    private val repository = FakeExploreRepository()
    private var pageCalls = 0

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun pages(vararg pages: (Long) -> io.github.bruno0416.app.core.model.FeedPage) {
        val queue = ArrayDeque(pages.toList())
        repository.onNextPage = {
            pageCalls++
            queue.removeFirst()(it.generation)
        }
    }

    @Test
    fun exploreSequenceMirrorsItemsAndPagingAndLoadMoreIsNotDuplicated() = runTest(dispatcher) {
        pages(
            { g -> testPage(g, listOf("a", "b")) },
            { g -> testPage(g, listOf("b", "c"), endReached = true, page = 2) },
        )
        val vm = ExploreViewModel(repository, closeScope)
        assertEquals(SequencePaging.Loading, vm.sequence.snapshot.value.paging)
        advanceUntilIdle()

        assertEquals(listOf("a", "b"), vm.sequence.snapshot.value.items.map { it.key.externalId })
        assertEquals(SequencePaging.Idle, vm.sequence.snapshot.value.paging)

        vm.sequence.loadMore()
        vm.sequence.loadMore()
        advanceUntilIdle()

        assertEquals(2, pageCalls)
        assertEquals(listOf("a", "b", "c"), vm.sequence.snapshot.value.items.map { it.key.externalId })
        assertEquals(SequencePaging.End, vm.sequence.snapshot.value.paging)
        vm.sequence.loadMore()
        advanceUntilIdle()
        assertEquals(2, pageCalls)
        assertEquals(1, repository.opened.size)
    }

    @Test
    fun exploreSequenceReportsAFailedNextPageAndRetryDelegates() = runTest(dispatcher) {
        var fail = true
        repository.onNextPage = {
            pageCalls++
            if (pageCalls == 2 && fail) throw BridgeException(ErrorKind.Offline)
            testPage(it.generation, if (pageCalls == 1) listOf("a") else listOf("b"), endReached = pageCalls > 1, page = pageCalls)
        }
        val vm = ExploreViewModel(repository, closeScope)
        advanceUntilIdle()
        vm.sequence.loadMore()
        advanceUntilIdle()
        assertEquals(SequencePaging.Failed, vm.sequence.snapshot.value.paging)

        fail = false
        vm.sequence.retry()
        advanceUntilIdle()
        assertEquals(listOf("a", "b"), vm.sequence.snapshot.value.items.map { it.key.externalId })
        assertEquals(SequencePaging.End, vm.sequence.snapshot.value.paging)
        assertEquals(1, repository.opened.size)
    }

    @Test
    fun exploreRevealAsksTheGridToScrollToTheKnownIndexOnly() = runTest(dispatcher) {
        pages({ g -> testPage(g, listOf("a", "b", "c")) })
        val vm = ExploreViewModel(repository, closeScope)
        advanceUntilIdle()

        vm.sequence.reveal(WallpaperKey("wallhaven", "zzz"))
        vm.sequence.reveal(WallpaperKey("wallhaven", "c"))

        assertEquals(ExploreEffect.ScrollToItem(2), vm.effects.first())
    }

    @Test
    fun resultsSequenceMirrorsItemsAndDelegatesLoadMoreOnce() = runTest(dispatcher) {
        pages(
            { g -> testPage(g, listOf("a", "b")) },
            { g -> testPage(g, listOf("c"), endReached = true, page = 2) },
        )
        val vm = ResultsViewModel(repository, "wallhaven", SearchQuery(requiredTags = listOf("forest")), closeScope)
        advanceUntilIdle()
        assertEquals(listOf("a", "b"), vm.sequence.snapshot.value.items.map { it.key.externalId })
        assertEquals(SequencePaging.Idle, vm.sequence.snapshot.value.paging)

        vm.sequence.loadMore()
        vm.sequence.loadMore()
        advanceUntilIdle()

        assertEquals(2, pageCalls)
        assertEquals(listOf("a", "b", "c"), vm.sequence.snapshot.value.items.map { it.key.externalId })
        assertEquals(SequencePaging.End, vm.sequence.snapshot.value.paging)
        assertEquals(1, repository.opened.size)

        vm.sequence.reveal(WallpaperKey("wallhaven", "b"))
        assertEquals(ExploreEffect.ScrollToItem(1), vm.effects.first())
    }
}
