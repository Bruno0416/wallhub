package io.github.bruno0416.app.features.collections.presentation.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.GridDensity
import io.github.bruno0416.app.core.model.LibraryItem
import io.github.bruno0416.app.core.model.LibrarySort
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.collections.domain.CollectionsRepository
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

data class CollectionDetailUiState(
    val folderId: Long,
    val name: String,
    val loading: Boolean = true,
    val items: List<LibraryItem> = emptyList(),
    val endReached: Boolean = false,
    val loadingMore: Boolean = false,
    /** The last next-page request failed; the viewer offers a retry instead of asking again. */
    val moreFailed: Boolean = false,
    val density: GridDensity = GridDensity.Comfortable,
    val providerNames: Map<ProviderId, String> = emptyMap(),
    val error: ErrorKind? = null,
    val form: NameForm? = null,
    val confirmDelete: Boolean = false,
    /** Wallpaper whose action sheet is open (long press). */
    val actionsFor: LibraryItem? = null,
)

sealed interface CollectionDetailEvent {
    data class Removed(val summary: WallpaperSummary) : CollectionDetailEvent

    data class Failed(val kind: ErrorKind) : CollectionDetailEvent

    /** The collection is gone (deleted here); the screen leaves. */
    data object Deleted : CollectionDetailEvent
}

class CollectionDetailViewModel(
    private val folderId: Long,
    initialName: String,
    private val repository: CollectionsRepository,
    private val providerNames: ProviderNameSource,
    preferences: PreferencesRepository,
    private val pageSize: Int = PAGE_SIZE,
) : ViewModel() {
    private val mutable = MutableStateFlow(
        CollectionDetailUiState(folderId, initialName, density = preferences.preferences.value.density),
    )
    val state: StateFlow<CollectionDetailUiState> = mutable.asStateFlow()

    private val eventChannel = Channel<CollectionDetailEvent>(Channel.BUFFERED)
    val events: Flow<CollectionDetailEvent> = eventChannel.receiveAsFlow()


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

    private var removedAt: Pair<Int, LibraryItem>? = null

    /** Items whose favourite change is still saving (main thread only). */
    private val pendingFavourites = mutableSetOf<WallpaperKey>()

    init {
        viewModelScope.launch {
            preferences.preferences.collect { prefs -> mutable.update { it.copy(density = prefs.density) } }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val current = mutable.value
            val limit = maxOf(pageSize, current.items.size)
            try {
                val names = runCatching { providerNames.names() }.getOrDefault(current.providerNames)
                val items = repository.items(folderId, LibrarySort.NewestFirst, 0, limit)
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
                val page = repository.items(folderId, LibrarySort.NewestFirst, current.items.size, pageSize)
                mutable.update { it.copy(items = it.items + page, endReached = page.size < pageSize, loadingMore = false) }
            } catch (e: BridgeException) {
                mutable.update { it.copy(loadingMore = false, moreFailed = true) }
                eventChannel.send(CollectionDetailEvent.Failed(e.kind))
            }
        }
    }

    fun openActions(item: LibraryItem) = mutable.update { it.copy(actionsFor = item) }

    fun dismissActions() = mutable.update { it.copy(actionsFor = null) }

    /** Removes the wallpaper from this collection only (it stays a favourite or download). */
    fun removeItem(item: LibraryItem) {
        val index = mutable.value.items.indexOfFirst { it.summary.key == item.summary.key }
        mutable.update { it.copy(actionsFor = null) }
        if (index < 0) return
        mutable.update { it.copy(items = it.items - item) }
        removedAt = index to item
        viewModelScope.launch {
            try {
                repository.remove(folderId, item.summary.key)
                eventChannel.send(CollectionDetailEvent.Removed(item.summary))
            } catch (e: BridgeException) {
                reinsert(index, item)
                removedAt = null
                eventChannel.send(CollectionDetailEvent.Failed(e.kind))
            }
        }
    }

    fun undoRemove() {
        val (index, item) = removedAt ?: return
        removedAt = null
        viewModelScope.launch {
            try {
                repository.add(folderId, item.summary)
                reinsert(index, item)
            } catch (e: BridgeException) {
                eventChannel.send(CollectionDetailEvent.Failed(e.kind))
            }
        }
    }

    /**
     * Optimistic favourite toggle of a collection item: the heart flips at once and goes back if the
     * engine refuses. Returns false (and changes nothing) while an earlier change of the same item is
     * saving, so the tile gives no feedback for an ignored tap.
     */
    fun toggleFavorite(item: LibraryItem): Boolean {
        val key = item.summary.key
        if (!pendingFavourites.add(key)) return false
        val current = mutable.value.items.firstOrNull { it.summary.key == key }?.isFavorite ?: item.isFavorite
        val target = !current
        setFavoriteLocally(key, target)
        viewModelScope.launch {
            try {
                repository.setFavorite(item.summary, target)
            } catch (e: BridgeException) {
                setFavoriteLocally(key, current)
                eventChannel.send(CollectionDetailEvent.Failed(e.kind))
            } finally {
                pendingFavourites.remove(key)
            }
        }
        return true
    }

    private fun setFavoriteLocally(key: WallpaperKey, favorite: Boolean) {
        mutable.update { state ->
            state.copy(items = state.items.map { if (it.summary.key == key) it.copy(isFavorite = favorite) else it })
        }
    }

    // Rename and delete of the collection itself ------------------------------------------------

    fun startRename() = mutable.update { it.copy(form = NameForm(targetId = folderId, text = it.name)) }

    fun editName(text: String) = mutable.update { state -> state.copy(form = state.form?.edited(text)) }

    fun dismissForm() = mutable.update { it.copy(form = null) }

    fun submitRename() {
        val form = mutable.value.form ?: return
        if (!form.canSubmit) return
        mutable.update { it.copy(form = form.copy(submitting = true, error = null)) }
        viewModelScope.launch {
            try {
                val renamed = repository.rename(folderId, form.text)
                mutable.update { it.copy(form = null, name = renamed.name) }
            } catch (e: BridgeException) {
                mutable.update { it.copy(form = form.copy(submitting = false, error = e.kind.toNameError())) }
            }
        }
    }

    fun askDelete() = mutable.update { it.copy(confirmDelete = true) }

    fun dismissDelete() = mutable.update { it.copy(confirmDelete = false) }

    fun confirmDelete() {
        mutable.update { it.copy(confirmDelete = false) }
        viewModelScope.launch {
            try {
                repository.delete(folderId)
                eventChannel.send(CollectionDetailEvent.Deleted)
            } catch (e: BridgeException) {
                eventChannel.send(CollectionDetailEvent.Failed(e.kind))
            }
        }
    }

    private fun reinsert(index: Int, item: LibraryItem) = mutable.update { state ->
        state.copy(items = state.items.toMutableList().apply { add(index.coerceAtMost(size), item) })
    }

    companion object {
        const val PAGE_SIZE = 60
    }
}
