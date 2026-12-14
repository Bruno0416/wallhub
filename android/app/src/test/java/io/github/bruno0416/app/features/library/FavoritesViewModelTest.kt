package io.github.bruno0416.app.features.library

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.GridDensity
import io.github.bruno0416.app.core.model.LibraryItem
import io.github.bruno0416.app.core.model.LibrarySort
import io.github.bruno0416.app.core.model.Preferences
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.library.domain.FavoritesRepository
import io.github.bruno0416.app.core.providers.ProviderNameSource
import io.github.bruno0416.app.features.library.presentation.state.FavoritesEvent
import io.github.bruno0416.app.features.library.presentation.state.FavoritesViewModel
import io.github.bruno0416.app.core.preferences.PreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FakeFavorites(initial: List<LibraryItem>) : FavoritesRepository {
    val stored = initial.toMutableList()
    var failNext: ErrorKind? = null
    /** Fails the next request for a page after the first one. */
    var failNextPage: ErrorKind? = null
    val setCalls = mutableListOf<Pair<String, Boolean>>()

    override suspend fun favorites(sort: LibrarySort, offset: Int, limit: Int): List<LibraryItem> {
        if (offset > 0) failNextPage?.let { failNextPage = null; throw BridgeException(it) }
        val ordered = if (sort == LibrarySort.NewestFirst) stored.sortedByDescending { it.addedAt } else stored.sortedBy { it.addedAt }
        return ordered.drop(offset).take(limit)
    }

    override suspend fun setFavorite(summary: WallpaperSummary, favorite: Boolean): Boolean {
        failNext?.let { failNext = null; throw BridgeException(it) }
        setCalls += summary.key.externalId to favorite
        if (favorite) stored += LibraryItem(summary, true, stored.size.toLong()) else stored.removeAll { it.summary.key == summary.key }
        return favorite
    }
}

class FakePreferences(initial: Preferences = Preferences()) : PreferencesRepository {
    private val state = MutableStateFlow(initial)
    override val preferences: StateFlow<Preferences> = state
    override val loaded: StateFlow<Boolean> = MutableStateFlow(true)
    var failNext: ErrorKind? = null
    override suspend fun load() = Unit
    override suspend fun update(transform: (Preferences) -> Preferences) {
        failNext?.let { failNext = null; throw BridgeException(it) }
        state.value = transform(state.value)
    }
}

class FavoritesViewModelTest {
    @get:Rule val dispatcher = LibraryMainDispatcherRule()

    private val names = ProviderNameSource { mapOf("wallhaven" to "Wallhaven") }

    private fun viewModel(repo: FakeFavorites, prefs: FakePreferences = FakePreferences()) =
        FavoritesViewModel(repo, names, prefs, pageSize = 2)

    @Test
    fun loadsNewestFirstWithProviderNamesAndDensity() = runTest {
        val repo = FakeFavorites(listOf(testItem("a", addedAt = 1), testItem("b", addedAt = 3), testItem("c", addedAt = 2)))
        val vm = viewModel(repo, FakePreferences(Preferences(density = GridDensity.Large)))
        val state = vm.state.value
        assertEquals(listOf("b", "c"), state.items.map { it.summary.key.externalId })
        assertEquals("Wallhaven", state.providerNames["wallhaven"])
        assertEquals(GridDensity.Large, state.density)
        assertTrue(!state.loading && !state.endReached)
    }

    @Test
    fun loadMoreAppendsTheNextPage() = runTest {
        val repo = FakeFavorites(listOf(testItem("a", addedAt = 1), testItem("b", addedAt = 3), testItem("c", addedAt = 2)))
        val vm = viewModel(repo)
        vm.loadMore()
        assertEquals(listOf("b", "c", "a"), vm.state.value.items.map { it.summary.key.externalId })
        assertTrue(vm.state.value.endReached)
    }

    @Test
    fun unfavouriteRemovesTheItemAndUndoRestoresItAtTheSamePosition() = runTest {
        val repo = FakeFavorites(listOf(testItem("a", addedAt = 1), testItem("b", addedAt = 3)))
        val vm = viewModel(repo)
        val target = vm.state.value.items[0]
        vm.unfavourite(target)
        assertEquals(listOf("a"), vm.state.value.items.map { it.summary.key.externalId })
        assertTrue(vm.events.first() is FavoritesEvent.Removed)
        assertEquals("b" to false, repo.setCalls.last())

        vm.undo()
        assertEquals(listOf("b", "a"), vm.state.value.items.map { it.summary.key.externalId })
        assertEquals("b" to true, repo.setCalls.last())
    }

    @Test
    fun failedUnfavouriteKeepsTheItemAndReportsTheError() = runTest {
        val repo = FakeFavorites(listOf(testItem("a", addedAt = 1)))
        val vm = viewModel(repo)
        repo.failNext = ErrorKind.DatabaseFailure
        vm.unfavourite(vm.state.value.items[0])
        assertEquals(1, vm.state.value.items.size)
        assertEquals(ErrorKind.DatabaseFailure, (vm.events.first() as FavoritesEvent.Failed).kind)
    }

    @Test
    fun loadErrorIsShownOnlyWhenNothingIsOnScreen() = runTest {
        val repo = object : FavoritesRepository {
            override suspend fun favorites(sort: LibrarySort, offset: Int, limit: Int): List<LibraryItem> =
                throw BridgeException(ErrorKind.DatabaseFailure)

            override suspend fun setFavorite(summary: WallpaperSummary, favorite: Boolean) = favorite
        }
        val vm = FavoritesViewModel(repo, names, FakePreferences(), pageSize = 2)
        assertEquals(ErrorKind.DatabaseFailure, vm.state.value.error)
        assertNull(vm.state.value.items.firstOrNull())
    }

    @Test
    fun toggleSortReloadsOldestFirst() = runTest {
        val repo = FakeFavorites(listOf(testItem("a", addedAt = 1), testItem("b", addedAt = 3)))
        val vm = viewModel(repo)
        vm.toggleSort()
        assertEquals(LibrarySort.OldestFirst, vm.state.value.sort)
        assertEquals(listOf("a", "b"), vm.state.value.items.map { it.summary.key.externalId })
    }
}
