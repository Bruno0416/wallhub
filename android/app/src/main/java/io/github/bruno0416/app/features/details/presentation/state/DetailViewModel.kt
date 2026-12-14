package io.github.bruno0416.app.features.details.presentation.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.DownloadRecord
import io.github.bruno0416.app.core.model.DownloadState
import io.github.bruno0416.app.core.model.DuplicateHint
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.Attribution
import io.github.bruno0416.app.core.model.ToneClass
import io.github.bruno0416.app.features.details.domain.colourSelectionLimit
import io.github.bruno0416.app.features.details.domain.toggleColour
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.FitResult
import io.github.bruno0416.app.core.model.HiddenTag
import io.github.bruno0416.app.core.model.HiddenTagDraft
import io.github.bruno0416.app.core.model.Tag
import io.github.bruno0416.app.core.hiddentags.HiddenTagsRepository
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.WallpaperDetail
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.core.platform.ClipboardHelper
import io.github.bruno0416.app.core.platform.ExternalLinks
import io.github.bruno0416.app.features.details.domain.DetailRepository
import io.github.bruno0416.app.features.details.domain.DownloadAccess
import io.github.bruno0416.app.core.hiddentags.normalizeTag
import io.github.bruno0416.app.shared.components.menu.FirstSaveGate
import io.github.bruno0416.app.core.downloads.DownloadPhase
import io.github.bruno0416.app.core.downloads.DownloadUi
import io.github.bruno0416.app.core.downloads.DownloadsRepository
import io.github.bruno0416.app.core.downloads.OpenResult
import io.github.bruno0416.app.core.downloads.latestFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Tags and uploader load separately from the summary, which is on screen right away. */
sealed interface MetadataState {
    data object Loading : MetadataState
    data class Loaded(val detail: WallpaperDetail) : MetadataState
    data class Failed(val kind: ErrorKind) : MetadataState
}

/** The cached full-resolution original, fetched through the engine after the preview is on screen. */
sealed interface OriginalState {
    data object Loading : OriginalState

    /** [path] is a local file: decode it with sub-sampling only, it can be 8K. */
    data class Ready(val path: String) : OriginalState

    /** The preview stays on screen; the viewer offers a retry. */
    data class Failed(val kind: ErrorKind) : OriginalState
}

data class DetailUiState(
    val summary: WallpaperSummary,
    val favourite: Boolean = false,
    val metadata: MetadataState = MetadataState.Loading,
    val provider: ProviderInfo? = null,
    /** The provider lookup finished ([provider] null then means the provider is not active). */
    val providerResolved: Boolean = false,
    /** Display name of the origin when [provider] is not active (a retired provider). */
    val originName: String? = null,
    val fit: FitResult? = null,
    val download: DownloadUi = DownloadUi.Idle,
    val downloadRecord: DownloadRecord? = null,
    val original: OriginalState = OriginalState.Loading,
    /** Provider palette, or the engine's extraction when the provider has none ([coloursEstimated]). */
    val colours: List<Int> = summary.colors,
    val coloursEstimated: Boolean = false,
    val duplicates: List<DuplicateHint> = emptyList(),
    /** The first-save explanation (UX-01) is showing; the save waits for its confirmation. */
    val showSaveExplanation: Boolean = false,
    /** Colours of [colours] chosen for "Find similar colours", in selection order. */
    val selectedColours: List<Int> = emptyList(),
) {
    /** How many colours can be selected for a colour search on this provider (0: none). */
    val colourLimit: Int get() = colourSelectionLimit(provider?.descriptor?.capabilities)

    /** Per-item provenance: from the detail call when loaded, else from the summary. */
    val attribution: Attribution?
        get() = (metadata as? MetadataState.Loaded)?.detail?.summary?.attribution ?: summary.attribution

    /** Visual classes of the image, when known (summary first, then the detail call). */
    val tones: List<ToneClass>
        get() = summary.tones.ifEmpty { (metadata as? MetadataState.Loaded)?.detail?.summary?.tones.orEmpty() }

    /** Similar search is offered only when the provider declares it. */
    val canSearchSimilar: Boolean get() = provider?.descriptor?.capabilities?.similar == true

    /** Colour search is offered only when the provider declares a colour filter or a palette search. */
    val canSearchColour: Boolean get() = colourLimit > 0

    /** Attribution or licence note of the provider's content, when it has one. */
    val contentNotice: String? get() = provider?.descriptor?.contentNotice?.takeIf { it.isNotBlank() }

    val providerName: String
        get() = provider?.descriptor?.displayName ?: originName ?: summary.key.providerId.replaceFirstChar { it.uppercase() }

    /** Whether the provider's terms let this wallpaper be saved (only [DownloadAccess.Allowed] does). */
    val downloadAccess: DownloadAccess
        get() = DownloadAccess.of(
            providerResolved,
            provider,
            summary.downloadAvailability
                ?: (metadata as? MetadataState.Loaded)?.detail?.summary?.downloadAvailability,
        )

    /**
     * The download action shows when saving is allowed, or when a download of this wallpaper already
     * exists in a phase that still has an action (open the saved file, cancel the running one).
     * Otherwise the source page is offered instead ([downloadAccess] says why).
     */
    val showsDownloadAction: Boolean
        get() = !downloadAccess.blocked || download.phase in KeptDownloadPhases

    /** The wallpaper reports no size (0 x 0): resolution, fit and aspect are never shown or computed. */
    val hasKnownSize: Boolean get() = summary.width > 0 && summary.height > 0

    /**
     * Tag search is offered only when the provider declares it: by name (`tagFilters`) or by the
     * provider's tag id (`tagIdFilter`, e.g. Alpha Coders).
     */
    val canSearchTags: Boolean
        get() = provider?.descriptor?.capabilities?.let { it.tagFilters || it.tagIdFilter } == true

    /**
     * Hiding a tag is offered only when the provider can exclude tags from its feeds (natively or
     * by local refinement); an unresolved or retired provider offers nothing.
     */
    val canHideTags: Boolean
        get() = (provider?.descriptor?.capabilities?.tagExclusion ?: FilterSupport.Unsupported) != FilterSupport.Unsupported

    /**
     * The Tags section shows while the metadata loads or failed (progress, retry) and when the
     * loaded detail has tags; a detail without tags (retired provider, provider without tags) hides it.
     */
    val showsTags: Boolean get() = (metadata as? MetadataState.Loaded)?.detail?.tags?.isEmpty() != true
}

/** Phases of an existing download whose action stays available when new saves are not allowed. */
private val KeptDownloadPhases = setOf(DownloadPhase.Completed, DownloadPhase.Queued, DownloadPhase.Downloading, DownloadPhase.Saving)

/** One-shot messages shown as snackbars. */
sealed interface DetailEvent {
    /** [added] false means removed; added favourites offer Undo. */
    data class FavouriteChanged(val added: Boolean) : DetailEvent
    data object DownloadStarted : DetailEvent
    data class DownloadCompleted(val record: DownloadRecord) : DetailEvent
    data class DownloadFailed(val kind: ErrorKind) : DetailEvent
    data object LinkCopied : DetailEvent
    data object OpenSourceFailed : DetailEvent
    data object OpenFileFailed : DetailEvent
    data class Failed(val kind: ErrorKind) : DetailEvent

    /** A tag was hidden from this provider's feeds; [hidden] is what Undo removes again. */
    data class TagHidden(val hidden: HiddenTag) : DetailEvent

    /** [name] was already hidden, globally or for this provider: nothing changed. */
    data class TagAlreadyHidden(val name: String) : DetailEvent

    /** Hiding the tag (or undoing it) failed with [kind]. */
    data class TagHideFailed(val kind: ErrorKind) : DetailEvent
}

class DetailViewModel(
    private val summary: WallpaperSummary,
    private val repository: DetailRepository,
    private val downloads: DownloadsRepository,
    private val links: ExternalLinks,
    private val clipboard: ClipboardHelper,
    private val saveGate: FirstSaveGate,
    private val hiddenTags: HiddenTagsRepository,
    private val linkLabel: String = "link",
) : ViewModel() {
    private val mutableState = MutableStateFlow(DetailUiState(summary))
    val state: StateFlow<DetailUiState> = mutableState.asStateFlow()

    private val eventChannel = Channel<DetailEvent>(Channel.BUFFERED)
    val events: Flow<DetailEvent> = eventChannel.receiveAsFlow()

    private val favouriteLock = Mutex()

    /** A favourite change is saving; further taps are ignored until it settles (main thread only). */
    private var favouriteSaving = false

    init {
        loadFavourite()
        loadMetadata()
        loadProviderAndFit()
        loadOriginal()
        loadPalette()
        loadDuplicates()
        observeDownloads()
    }

    // Original, colours, duplicates ------------------------------------------------------------

    /** Fetches the full-resolution original into the engine cache. Also the retry of the viewer. */
    fun loadOriginal() {
        mutableState.update { it.copy(original = OriginalState.Loading) }
        viewModelScope.launch {
            val result = try {
                OriginalState.Ready(repository.originalFile(summary))
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeException) {
                OriginalState.Failed(e.kind)
            }
            mutableState.update { it.copy(original = result) }
        }
    }

    private fun loadPalette() {
        if (summary.colors.isNotEmpty()) return
        viewModelScope.launch {
            val palette = try {
                repository.palette(summary)
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeException) {
                // Colours are optional information: the row simply stays hidden.
                return@launch
            }
            mutableState.update { it.copy(colours = palette, coloursEstimated = palette.isNotEmpty()) }
        }
    }

    private fun loadDuplicates() {
        viewModelScope.launch {
            val hints = try {
                repository.duplicates(summary)
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeException) {
                // A hint, never a blocker: no notice when the lookup fails.
                return@launch
            }
            mutableState.update { it.copy(duplicates = hints) }
        }
    }

    /** Selects or deselects a colour of the palette for "Find similar colours" (see [toggleColour]). */
    fun toggleColourSelection(rgb: Int) {
        mutableState.update { state ->
            if (rgb !in state.colours) state else state.copy(selectedColours = toggleColour(state.selectedColours, rgb, state.colourLimit))
        }
    }

    // Loading ---------------------------------------------------------------------------------

    private fun loadFavourite() {
        viewModelScope.launch {
            val favourite = try {
                repository.isFavourite(summary.key)
            } catch (e: BridgeException) {
                return@launch
            }
            // A tap that raced the load wins: only fill the value while the lock is free.
            favouriteLock.withLock { mutableState.update { it.copy(favourite = favourite) } }
        }
    }

    private fun loadProviderAndFit() {
        viewModelScope.launch {
            val provider = try {
                repository.provider(summary.key.providerId)
            } catch (e: BridgeException) {
                null
            }
            // A retired provider is no longer listed: its name still comes from the engine.
            val originName = if (provider == null) {
                try {
                    repository.providerName(summary.key.providerId)
                } catch (e: BridgeException) {
                    null
                }
            } else {
                null
            }
            // Unknown sizes (0 x 0) have no fit: nothing is evaluated.
            val fit = if (summary.width > 0 && summary.height > 0) {
                try {
                    repository.fit(summary)
                } catch (e: BridgeException) {
                    null
                }
            } else {
                null
            }
            mutableState.update { it.copy(provider = provider, providerResolved = true, originName = originName, fit = fit) }
        }
    }

    fun loadMetadata() {
        mutableState.update { it.copy(metadata = MetadataState.Loading) }
        viewModelScope.launch {
            val result = try {
                MetadataState.Loaded(repository.detail(summary.key))
            } catch (e: BridgeException) {
                MetadataState.Failed(e.kind)
            }
            mutableState.update { it.copy(metadata = result) }
        }
    }

    // Favourite -------------------------------------------------------------------------------

    /**
     * Optimistic: the heart flips at once and goes back to the value the engine last confirmed if
     * it refuses. Changes are serialised: while one is saving, a new tap is ignored and this returns
     * false (the toggle then gives no haptic), so a failed save can never leave the heart showing a
     * value that is not stored.
     */
    fun toggleFavourite(): Boolean {
        if (favouriteSaving) return false
        favouriteSaving = true
        val previous = mutableState.value.favourite
        val target = !previous
        mutableState.update { it.copy(favourite = target) }
        viewModelScope.launch {
            try {
                favouriteLock.withLock {
                    try {
                        repository.setFavourite(summary, target)
                        eventChannel.send(DetailEvent.FavouriteChanged(added = target))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: BridgeException) {
                        // Only one change is in flight, so the value before it is the stored one.
                        mutableState.update { it.copy(favourite = previous) }
                        eventChannel.send(DetailEvent.Failed(e.kind))
                    }
                }
            } finally {
                favouriteSaving = false
            }
        }
        return true
    }

    // Downloads -------------------------------------------------------------------------------

    private fun observeDownloads() {
        viewModelScope.launch {
            var initialised = false
            var lastId: Long? = null
            var lastState: DownloadState? = null
            downloads.records.collect { all ->
                if (all == null) return@collect
                val record = all.latestFor(summary.key)
                mutableState.update { it.copy(download = DownloadUi.from(record), downloadRecord = record) }
                val changed = record?.id != lastId || record?.state != lastState
                if (initialised && changed && record != null) announce(record)
                initialised = true
                lastId = record?.id
                lastState = record?.state
            }
        }
        viewModelScope.launch {
            try {
                downloads.load()
            } catch (e: BridgeException) {
                eventChannel.send(DetailEvent.Failed(e.kind))
            }
        }
    }

    private suspend fun announce(record: DownloadRecord) {
        when (record.state) {
            DownloadState.Queued -> eventChannel.send(DetailEvent.DownloadStarted)
            DownloadState.Completed -> eventChannel.send(DetailEvent.DownloadCompleted(record))
            DownloadState.Failed -> eventChannel.send(DetailEvent.DownloadFailed(record.error ?: ErrorKind.Unexpected))
            else -> Unit
        }
    }

    /**
     * Primary action for the current phase. A saved download opens instead of downloading again
     * (the engine's duplicate policy decides repeats; Skip returns the existing record).
     */
    fun onDownloadClick() {
        val current = mutableState.value
        val record = current.downloadRecord
        // Only an authorised provider starts or retries a save; an existing file still opens.
        val canSave = current.downloadAccess == DownloadAccess.Allowed
        when (current.download.phase) {
            DownloadPhase.Idle, DownloadPhase.Missing, DownloadPhase.Failed -> if (!canSave) return
            else -> Unit
        }
        when (current.download.phase) {
            DownloadPhase.Idle, DownloadPhase.Missing -> requestSave()
            DownloadPhase.Completed -> if (record != null) openDownload(record)
            DownloadPhase.Failed -> if (record != null) guarded { downloads.retry(record.id) }
            DownloadPhase.Queued, DownloadPhase.Downloading, DownloadPhase.Saving -> Unit
        }
    }

    /** First save asks for the explanation (UX-01); later saves go straight to the download. */
    private fun requestSave() {
        viewModelScope.launch {
            val explain = try {
                saveGate.needsExplanation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeException) {
                true
            }
            if (explain) {
                mutableState.update { it.copy(showSaveExplanation = true) }
            } else {
                guarded { downloads.start(summary) }
            }
        }
    }

    fun confirmSaveExplanation() {
        mutableState.update { it.copy(showSaveExplanation = false) }
        if (mutableState.value.downloadAccess != DownloadAccess.Allowed) return
        viewModelScope.launch {
            try {
                saveGate.markExplained()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeException) {
                eventChannel.send(DetailEvent.Failed(e.kind))
            }
            guarded { downloads.start(summary) }
        }
    }

    /** Dismissing the explanation saves nothing. */
    fun dismissSaveExplanation() = mutableState.update { it.copy(showSaveExplanation = false) }

    fun cancelDownload() {
        val record = mutableState.value.downloadRecord ?: return
        guarded { downloads.cancel(record.id) }
    }

    fun openDownload(record: DownloadRecord) {
        viewModelScope.launch {
            try {
                if (downloads.open(record) != OpenResult.Opened) eventChannel.send(DetailEvent.OpenFileFailed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeException) {
                eventChannel.send(DetailEvent.Failed(e.kind))
            }
        }
    }

    private fun guarded(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeException) {
                if (e.kind != ErrorKind.Cancelled) eventChannel.send(DetailEvent.Failed(e.kind))
            }
        }
    }

    // Hidden tags ----------------------------------------------------------------------------

    /**
     * Hides [tag] from the feeds of this wallpaper's provider. Provider-scoped, because the tag id
     * means something only to its provider. Ignored when the provider cannot exclude tags
     * ([DetailUiState.canHideTags]). A tag already hidden globally or for this provider is not added
     * again. Every outcome is announced: hidden (with Undo), already hidden, or failed.
     */
    fun hideTag(tag: Tag) {
        if (!mutableState.value.canHideTags) return
        val providerId = summary.key.providerId
        val draft = HiddenTagDraft(name = tag.name, providerId = providerId, tagId = tag.id.takeIf { it.isNotBlank() })
        val normalized = normalizeTag(tag.name)
        viewModelScope.launch {
            val event = try {
                val covered = hiddenTags.list().any { hidden ->
                    hidden.normalized == normalized && (hidden.providerId == null || hidden.providerId == providerId)
                }
                if (covered) DetailEvent.TagAlreadyHidden(tag.name) else DetailEvent.TagHidden(hiddenTags.add(draft))
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeException) {
                if (e.kind == ErrorKind.AlreadyExists) DetailEvent.TagAlreadyHidden(tag.name) else DetailEvent.TagHideFailed(e.kind)
            }
            eventChannel.send(event)
        }
    }

    /** Undo of [hideTag]: shows the tag again. */
    fun undoHideTag(hidden: HiddenTag) {
        viewModelScope.launch {
            try {
                hiddenTags.delete(hidden.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeException) {
                eventChannel.send(DetailEvent.TagHideFailed(e.kind))
            }
        }
    }

    // Links -----------------------------------------------------------------------------------

    /** Opens the provider page (default) or another http(s) link such as the uploader's source. */
    fun openSource(url: String = summary.pageUrl) {
        if (!links.open(url)) eventChannel.trySend(DetailEvent.OpenSourceFailed)
    }

    fun copyLink() {
        if (clipboard.copy(linkLabel, summary.pageUrl)) {
            eventChannel.trySend(DetailEvent.LinkCopied)
        } else {
            eventChannel.trySend(DetailEvent.OpenSourceFailed)
        }
    }
}
