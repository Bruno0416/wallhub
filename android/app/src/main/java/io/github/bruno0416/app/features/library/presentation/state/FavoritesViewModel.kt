package io.github.bruno0416.app.features.library.presentation.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.GridDensity
import io.github.bruno0416.app.core.model.LibraryItem
import io.github.bruno0416.app.core.model.LibrarySort
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.library.domain.FavoritesRepository
import io.github.bruno0416.app.core.providers.ProviderNameSource
import io.github.bruno0416.app.core.preferences.PreferencesRepository
import io.github.bruno0416.app.shared.sequence.SequencePaging
import io.github.bruno0416.app.shared.sequence.SequenceSnapshot
import io.github.bruno0416.app.shared.sequence.WallpaperSequence
import io.github.bruno0416.app.shared.sequence.distinctByKey
import io.github.bruno0416.app.shared.sequence.wallpaperSequenceOf
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FavoritesUiState(
    val loading: Boolean = true,
    val items: List<LibraryItem> = emptyList(),
    val endReached: Boolean = false,
    val loadingMore: Boolean = false,
    /** The last next-page request failed; the viewer offers a retry instead of asking again. */
    val moreFailed: Boolean = false,
    val sort: LibrarySort = LibrarySort.NewestFirst,
    val density: GridDensity = GridDensity.Comfortable,
    val providerNames: Map<ProviderId, String> = emptyMap(),
    val error: ErrorKind? = null,
)

sealed interface FavoritesEvent {
    /** A favourite was removed; the screen offers Undo. */
    data class Removed(val summary: WallpaperSummary) : FavoritesEvent

    data class Failed(val kind: ErrorKind) : FavoritesEvent
}

class FavoritesViewModel(
    private val repository: FavoritesRepository,
    private val providerNames: ProviderNameSource,
    preferences: PreferencesRepository,
    private val pageSize: Int = PAGE_SIZE,
) : ViewModel() {
    private val mutable = MutableStateFlow(FavoritesUiState(density = preferences.preferences.value.density))
    val state: StateFlow<FavoritesUiState> = mutable.asStateFlow()

    private val eventChannel = Channel<FavoritesEvent>(Channel.BUFFERED)
    val events: Flow<FavoritesEvent> = eventChannel.receiveAsFlow()


    // Only the last page the viewer settled on matters when the grid comes back.
    private val revealChannel = Channel<Int>(Channel.CONFLATED)

    /** Item indexes (without the grid header) the screen should bring into view if hidden. */
    val revealRequests: Flow<Int> = revealChannel.receiveAsFlow()

    /**
     * The session a detail viewer pages through: the items on screen, in grid order. Asking for
     * more delegates to [loadMore], which already ignores calls while loading or at the end.
     */
    val sequence: WallpaperSequence = wallpaperSequenceOf(
        source = state,
        scope = viewModelScope,
        project = { s ->
            SequenceSnapshot(
                items = s.items.map { it.summary }.distinctByKey(),
                paging = when {
                    s.loading || s.loadingMore -> SequencePaging.Loading
                    s.error != null || s.moreFailed -> SequencePaging.Failed
                    s.endReached -> SequencePaging.End
                    else -> SequencePaging.Idle
                },
            )
        },
        // A failed next page stops automatic requests until the user retries.
        loadMore = { if (!state.value.moreFailed) loadMore() },
        retry = { if (state.value.error != null) refresh() else loadMore() },
        reveal = { key ->
            val index = state.value.items.indexOfFirst { it.summary.key == key }
            if (index >= 0) revealChannel.trySend(index)
        },
    )

    /** Original index of the last removed item, so Undo puts it back where it was. */
    private var removedAt: Pair<Int, LibraryItem>? = null

    init {
        viewModelScope.launch {
            preferences.preferences.collect { prefs -> mutable.update { it.copy(density = prefs.density) } }
        }
        refresh()
    }

    /** Reloads what is on screen (called when the screen comes back to the front). */
    fun refresh() {
        viewModelScope.launch {
            val current = mutable.value
            val limit = maxOf(pageSize, current.items.size)
            try {
                val names = runCatching { providerNames.names() }.getOrDefault(current.providerNames)
                val items = repository.favorites(current.sort, 0, limit)
                mutable.update {
                    it.copy(loading = false, items = items, endReached = items.size < limit, providerNames = names, error = null)
                }
            } catch (e: BridgeException) {
                mutable.update { if (it.items.isEmpty()) it.copy(loading = false, error = e.kind) else it.copy(loading = false) }
            }
        }
    }

    fun loadMore() {
        val current = mutable.value
        if (current.loading || current.loadingMore || current.endReached || current.error != null) return
        mutable.update { it.copy(loadingMore = true, moreFailed = false) }
        viewModelScope.launch {
            try {
                val page = repository.favorites(current.sort, current.items.size, pageSize)
                mutable.update {
                    it.copy(items = it.items + page, endReached = page.size < pageSize, loadingMore = false)
                }
            } catch (e: BridgeException) {
                mutable.update { it.copy(loadingMore = false, moreFailed = true) }
                eventChannel.send(FavoritesEvent.Failed(e.kind))
            }
        }
    }

    fun toggleSort() {
        mutable.update {
            val next = if (it.sort == LibrarySort.NewestFirst) LibrarySort.OldestFirst else LibrarySort.NewestFirst
            it.copy(sort = next, loading = true, items = emptyList(), endReached = false, error = null)
        }
        refresh()
    }

    /**
     * Removes a favourite and offers Undo. Returns false (nothing happens) when the item is no longer
     * listed, for example a second tap on a tile that is already leaving the grid.
     */
    fun unfavourite(item: LibraryItem): Boolean {
        val index = mutable.value.items.indexOfFirst { it.summary.key == item.summary.key }
        if (index < 0) return false
        mutable.update { it.copy(items = it.items - item) }
        removedAt = index to item
        viewModelScope.launch {
            try {
                repository.setFavorite(item.summary, false)
                eventChannel.send(FavoritesEvent.Removed(item.summary))
            } catch (e: BridgeException) {
                mutable.update { it.copy(items = it.items.toMutableList().apply { add(index.coerceAtMost(size), item) }) }
                removedAt = null
                eventChannel.send(FavoritesEvent.Failed(e.kind))
            }
        }
        return true
    }

    /** Puts back the favourite removed last. */
    fun undo() {
        val (index, item) = removedAt ?: return
        removedAt = null
        viewModelScope.launch {
            try {
                repository.setFavorite(item.summary, true)
                mutable.update { it.copy(items = it.items.toMutableList().apply { add(index.coerceAtMost(size), item) }) }
            } catch (e: BridgeException) {
                eventChannel.send(FavoritesEvent.Failed(e.kind))
            }
        }
    }

    companion object {
        const val PAGE_SIZE = 60
    }
}
