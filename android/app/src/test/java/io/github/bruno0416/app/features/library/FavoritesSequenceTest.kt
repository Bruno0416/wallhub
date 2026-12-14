package io.github.bruno0416.app.features.library

import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.providers.ProviderNameSource
import io.github.bruno0416.app.features.library.presentation.state.FavoritesViewModel
import io.github.bruno0416.app.shared.sequence.SequencePaging
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FavoritesSequenceTest {
    @get:Rule val dispatcher = LibraryMainDispatcherRule()

    private val names = ProviderNameSource { mapOf("wallhaven" to "Wallhaven") }

    @Test
    fun sequenceMirrorsTheGridAndLoadMoreDelegatesWithoutDuplicates() = runTest {
        val repo = FakeFavorites(listOf(testItem("a", addedAt = 1), testItem("b", addedAt = 3), testItem("c", addedAt = 2)))
        val vm = FavoritesViewModel(repo, names, FakePreferences(), pageSize = 2)

        assertEquals(listOf("b", "c"), vm.sequence.snapshot.value.items.map { it.key.externalId })
        assertEquals(SequencePaging.Idle, vm.sequence.snapshot.value.paging)

        vm.sequence.loadMore()
        vm.sequence.loadMore()

        assertEquals(listOf("b", "c", "a"), vm.sequence.snapshot.value.items.map { it.key.externalId })
        assertEquals(SequencePaging.End, vm.sequence.snapshot.value.paging)
        assertEquals(vm.state.value.items.map { it.summary }, vm.sequence.snapshot.value.items)
    }

    @Test
    fun revealEmitsTheItemIndexAndIgnoresUnknownKeys() = runTest {
        val repo = FakeFavorites(listOf(testItem("a", addedAt = 1), testItem("b", addedAt = 3)))
        val vm = FavoritesViewModel(repo, names, FakePreferences(), pageSize = 5)

        vm.sequence.reveal(WallpaperKey("wallhaven", "nope"))
        vm.sequence.reveal(WallpaperKey("wallhaven", "a"))

        assertEquals(1, vm.revealRequests.first())
    }

    @Test
    fun failedNextPageIsReportedOnceAndOnlyRetryAsksAgain() = runTest {
        val repo = FakeFavorites(listOf(testItem("a", addedAt = 1), testItem("b", addedAt = 3), testItem("c", addedAt = 2)))
        val vm = FavoritesViewModel(repo, names, FakePreferences(), pageSize = 2)
        repo.failNextPage = ErrorKind.DatabaseFailure

        vm.sequence.loadMore()
        assertEquals(SequencePaging.Failed, vm.sequence.snapshot.value.paging)
        // The viewer asks again while it sits at the end: no new request until the user retries.
        vm.sequence.loadMore()
        assertEquals(SequencePaging.Failed, vm.sequence.snapshot.value.paging)
        assertEquals(2, vm.sequence.snapshot.value.items.size)

        vm.sequence.retry()
        assertEquals(listOf("b", "c", "a"), vm.sequence.snapshot.value.items.map { it.key.externalId })
        assertEquals(SequencePaging.End, vm.sequence.snapshot.value.paging)
    }
}
