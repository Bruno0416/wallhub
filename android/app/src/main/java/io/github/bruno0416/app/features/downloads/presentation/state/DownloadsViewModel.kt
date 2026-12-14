package io.github.bruno0416.app.features.downloads.presentation.state

import io.github.bruno0416.app.features.downloads.domain.DownloadPermissions
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.providers.ProviderNameSource
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.DownloadRecord
import io.github.bruno0416.app.core.model.DownloadState
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.downloads.domain.DownloadFavourites
import io.github.bruno0416.app.core.downloads.ConsentRequest
import io.github.bruno0416.app.core.downloads.DeleteFileOutcome
import io.github.bruno0416.app.core.downloads.DownloadGroup
import io.github.bruno0416.app.core.downloads.DownloadsRepository
import io.github.bruno0416.app.core.downloads.OpenResult
import io.github.bruno0416.app.core.downloads.groupDownloads
import io.github.bruno0416.app.shared.sequence.SequencePaging
import io.github.bruno0416.app.shared.sequence.SequenceSnapshot
import io.github.bruno0416.app.shared.sequence.WallpaperSequence
import io.github.bruno0416.app.shared.sequence.distinctByKey
import io.github.bruno0416.app.shared.sequence.wallpaperSequenceOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DownloadsUiState(
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val groups: Map<DownloadGroup, List<DownloadRecord>> = emptyMap(),
    /** Record whose "Remove from list / Delete file" dialog is open. */
    val removeDialogFor: DownloadRecord? = null,
    val refreshing: Boolean = false,
    /** Favourites among the listed wallpapers, for the context menu. */
    val favourites: Set<WallpaperKey> = emptySet(),
    /** Display names of the providers (rows fall back to the id while they load). */
    val providerNames: Map<ProviderId, String> = emptyMap(),
    /**
     * Providers that may save again; null while unknown (still loading, or the read failed). Unknown
     * never authorises: nothing offers to save again until the permissions are known.
     */
    val savableProviders: Set<ProviderId>? = null,
) {
    val isEmpty: Boolean get() = !loading && groups.isEmpty()

    /**
     * Whether [record] may be saved again (retry, download again): its provider is active and its
     * terms authorise downloads. A retired or view-only provider's record only opens or is removed,
     * and so does every record while the permissions are unknown.
     */
    fun canSaveAgain(record: DownloadRecord): Boolean =
        savableProviders?.contains(record.summary.key.providerId) ?: false

    /**
     * Whether Retry is offered for [record]: the engine says it would accept it (this covers a
     * retired provider's verified file, published without any request), or its provider may save
     * again.
     */
    fun canRetry(record: DownloadRecord): Boolean = record.retryable || canSaveAgain(record)
}

sealed interface DownloadsEvent {
    data object Removed : DownloadsEvent
    data object FileDeleted : DownloadsEvent
    data object DeleteFailed : DownloadsEvent
    data object OpenFailed : DownloadsEvent

    /** An action failed with an engine error. */
    data class Failed(val kind: ErrorKind) : DownloadsEvent

    /** The UI must launch [intentSender] and report back with [DownloadsViewModel.onConsentResult]. */
    class ConsentRequired(val request: ConsentRequest, val record: DownloadRecord) : DownloadsEvent
}

class DownloadsViewModel(
    private val repository: DownloadsRepository,
    private val favourites: DownloadFavourites,
    private val providerNames: ProviderNameSource? = null,
    private val permissions: DownloadPermissions? = null,
) : ViewModel() {
    private val local = MutableStateFlow(LocalState())
    private val eventChannel = Channel<DownloadsEvent>(Channel.BUFFERED)
    private val pendingFavourites = mutableSetOf<WallpaperKey>()

    val events: Flow<DownloadsEvent> = eventChannel.receiveAsFlow()

    val state: StateFlow<DownloadsUiState> = combine(repository.records, local) { records, local ->
        DownloadsUiState(
            loading = records == null && !local.loadFailed,
            loadFailed = records == null && local.loadFailed,
            groups = records?.let(::groupDownloads).orEmpty(),
            removeDialogFor = local.dialog,
            refreshing = local.refreshing,
            favourites = local.favourites,
            providerNames = local.providerNames,
            savableProviders = local.savableProviders,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), DownloadsUiState())

    /**
     * The session a detail viewer pages through: every listed wallpaper in on-screen order (group by
     * group), once each. The list is complete, so there is nothing to load or retry, and the list
     * is not a grid, so revealing a wallpaper is a no-op.
     */
    val sequence: WallpaperSequence = wallpaperSequenceOf(
        source = state,
        scope = viewModelScope,
        project = { s ->
            SequenceSnapshot(
                items = s.groups.values.flatten().map { it.summary }.distinctByKey(),
                paging = SequencePaging.End,
            )
        },
        loadMore = {},
        retry = {},
        reveal = {},
    )

    init {
        load()
        refreshFavourites()
        loadProviderNames()
        loadPermissions()
    }

    private fun loadPermissions() {
        val source = permissions ?: return
        viewModelScope.launch {
            try {
                val savable = source.savableProviders()
                local.update { it.copy(savableProviders = savable) }
            } catch (e: BridgeException) {
                if (e.kind != ErrorKind.Cancelled) android.util.Log.w("Downloads", "download permissions read failed: ${e.kind}")
            }
        }
    }

    private fun loadProviderNames() {
        val source = providerNames ?: return
        viewModelScope.launch {
            try {
                val names = source.names()
                local.update { it.copy(providerNames = names) }
            } catch (e: BridgeException) {
                if (e.kind != ErrorKind.Cancelled) android.util.Log.w("Downloads", "provider names read failed: ${e.kind}")
            }
        }
    }

    /** Re-reads the favourites (another screen may have changed them). */
    fun refreshFavourites() {
        viewModelScope.launch {
            try {
                val keys = favourites.keys()
                if (pendingFavourites.isEmpty()) local.update { it.copy(favourites = keys) }
            } catch (e: BridgeException) {
                if (e.kind != ErrorKind.Cancelled) android.util.Log.w("Downloads", "favourites read failed: ${e.kind}")
            }
        }
    }

    /** Optimistic favourite toggle from the context menu; rolled back with a [DownloadsEvent.Failed] on error. */
    fun toggleFavourite(summary: WallpaperSummary) {
        val key = summary.key
        if (!pendingFavourites.add(key)) return
        val target = key !in local.value.favourites
        setFavouriteLocally(key, target)
        viewModelScope.launch {
            try {
                setFavouriteLocally(key, favourites.set(summary, target))
            } catch (e: BridgeException) {
                setFavouriteLocally(key, !target)
                if (e.kind != ErrorKind.Cancelled) eventChannel.send(DownloadsEvent.Failed(e.kind))
            } finally {
                pendingFavourites.remove(key)
            }
        }
    }

    private fun setFavouriteLocally(key: WallpaperKey, favourite: Boolean) {
        local.update { it.copy(favourites = if (favourite) it.favourites + key else it.favourites - key) }
    }

    fun load() {
        viewModelScope.launch {
            local.update { it.copy(loadFailed = false) }
            guarded({ repository.load() }, onFailure = { local.update { s -> s.copy(loadFailed = true) } })
        }
    }

    /** Pull to refresh: reloads and marks completed downloads whose file vanished. */
    fun refresh() {
        viewModelScope.launch {
            local.update { it.copy(refreshing = true) }
            guarded({
                repository.load()
                repository.refreshMissing()
            })
            local.update { it.copy(refreshing = false) }
        }
    }

    fun cancel(record: DownloadRecord) = launchAction { repository.cancel(record.id) }

    fun retry(record: DownloadRecord) {
        if (!state.value.canRetry(record)) return
        launchAction { repository.retry(record.id) }
    }

    /** Downloads again a missing file (the engine applies its duplicate policy). */
    fun downloadAgain(record: DownloadRecord) {
        if (!state.value.canSaveAgain(record)) return
        launchAction { repository.start(record.summary) }
    }

    fun open(record: DownloadRecord) {
        viewModelScope.launch {
            guarded({
                if (repository.open(record) != OpenResult.Opened) eventChannel.send(DownloadsEvent.OpenFailed)
            })
        }
    }

    /**
     * Completed downloads own a gallery file, so the user chooses between removing the row and
     * deleting the file (dialog). Other states have no file: the row is removed directly.
     */
    fun requestRemove(record: DownloadRecord) {
        if (record.state == DownloadState.Completed) {
            local.update { it.copy(dialog = record) }
        } else {
            removeFromList(record)
        }
    }

    fun dismissDialog() = local.update { it.copy(dialog = null) }

    fun removeFromList(record: DownloadRecord) {
        dismissDialog()
        viewModelScope.launch {
            guarded({
                repository.removeRecord(record.id)
                eventChannel.send(DownloadsEvent.Removed)
            })
        }
    }

    fun deleteFile(record: DownloadRecord) {
        dismissDialog()
        viewModelScope.launch {
            guarded({
                when (val outcome = repository.deleteFile(record)) {
                    DeleteFileOutcome.Deleted -> eventChannel.send(DownloadsEvent.FileDeleted)
                    DeleteFileOutcome.Denied -> eventChannel.send(DownloadsEvent.DeleteFailed)
                    is DeleteFileOutcome.NeedsConsent ->
                        eventChannel.send(DownloadsEvent.ConsentRequired(outcome.request, record))
                }
            })
        }
    }

    /** Result of the system consent dialog for [record]. */
    fun onConsentResult(record: DownloadRecord, granted: Boolean) {
        viewModelScope.launch {
            if (!granted) return@launch
            guarded({
                repository.confirmFileDeleted(record.id)
                eventChannel.send(DownloadsEvent.FileDeleted)
            })
        }
    }

    private fun launchAction(block: suspend () -> Unit) {
        viewModelScope.launch { guarded(block) }
    }

    private suspend fun guarded(block: suspend () -> Unit, onFailure: () -> Unit = {}) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: BridgeException) {
            if (e.kind != ErrorKind.Cancelled) eventChannel.send(DownloadsEvent.Failed(e.kind))
            onFailure()
        }
    }

    private data class LocalState(
        val loadFailed: Boolean = false,
        val dialog: DownloadRecord? = null,
        val refreshing: Boolean = false,
        val favourites: Set<WallpaperKey> = emptySet(),
        val providerNames: Map<ProviderId, String> = emptyMap(),
        val savableProviders: Set<ProviderId>? = null,
    )

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
