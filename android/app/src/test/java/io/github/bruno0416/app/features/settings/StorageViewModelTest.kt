package io.github.bruno0416.app.features.settings

import io.github.bruno0416.app.features.library.LibraryMainDispatcherRule
import io.github.bruno0416.app.features.settings.presentation.state.StorageViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StorageViewModelTest {
    @get:Rule val dispatcher = LibraryMainDispatcherRule()

    @Test
    fun clearingTheCacheNeedsConfirmationAndRefreshesTheStats() = runTest {
        val repo = FakeStorageRepository(bytes = 5_000, history = 2)
        val vm = StorageViewModel(repo)
        assertEquals(5_000L, vm.state.value.stats?.imageBytes)
        vm.askClear()
        assertTrue(vm.state.value.confirmClear)
        assertEquals(0, repo.cleared)
        vm.confirmClear()
        assertEquals(1, repo.cleared)
        assertEquals(0L, vm.state.value.stats?.imageBytes)
        assertTrue(vm.state.value.cleared)
        // Search history is a separate action: clearing the cache must not touch it.
        assertEquals(0, repo.historyCleared)
        assertEquals(2, vm.state.value.historyCount)
    }

    @Test
    fun dismissingTheDialogChangesNothing() = runTest {
        val repo = FakeStorageRepository()
        val vm = StorageViewModel(repo)
        vm.askClear(); vm.dismissClear()
        assertFalse(vm.state.value.confirmClear)
        assertEquals(0, repo.cleared)
    }

    @Test
    fun clearingHistoryIsConfirmedSeparately() = runTest {
        val repo = FakeStorageRepository(history = 4)
        val vm = StorageViewModel(repo)
        vm.askClearHistory(); vm.confirmClearHistory()
        assertEquals(1, repo.historyCleared)
        assertEquals(0, vm.state.value.historyCount)
    }
}
