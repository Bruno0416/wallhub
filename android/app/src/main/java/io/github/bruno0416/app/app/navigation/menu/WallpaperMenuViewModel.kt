package io.github.bruno0416.app.app.navigation.menu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.downloads.DownloadsRepository
import io.github.bruno0416.app.core.model.DownloadAvailability
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.core.platform.ClipboardHelper
import io.github.bruno0416.app.core.platform.ExternalLinks
import io.github.bruno0416.app.core.providers.ProviderNameSource
import io.github.bruno0416.app.features.downloads.domain.DownloadPermissions
import io.github.bruno0416.app.shared.components.menu.FirstSaveGate
import io.github.bruno0416.app.shared.components.menu.WallpaperMenuTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the menu host shows: the menu of [target], the first-save explanation for [explainSave], or
 * the collection sheet for [collectionFor]. At most one is set at a time.
 */
data class MenuUiState(
    val target: WallpaperMenuTarget? = null,
    val providerName: String = "",
    /** True only once the provider is known to authorise downloads (hidden while unknown). */
    val canSave: Boolean = false,
    val explainSave: WallpaperSummary? = null,
    val collectionFor: WallpaperSummary? = null,
)

/** One-shot messages of the menu actions, shown as snackbars by the host. */
sealed interface MenuEvent {
    data object SaveStarted : MenuEvent
    data class SaveFailed(val kind: ErrorKind) : MenuEvent
    data object LinkCopied : MenuEvent
    data object OpenSiteFailed : MenuEvent
}

/**
 * Logic of the wallpaper context menu, independent of the screen it was opened from. The
 * favourite toggle and "Open" call back into the screen through the [WallpaperMenuTarget], so the
 * grid updates at once; everything else goes through the same repositories the detail screen uses.
 */
class WallpaperMenuViewModel(
    private val downloads: DownloadsRepository,
    private val saveGate: FirstSaveGate,
    private val links: ExternalLinks,
    private val clipboard: ClipboardHelper,
    private val providerNames: ProviderNameSource,
    private val linkLabel: String = "link",
    /** Providers whose terms authorise saving; `null` keeps saving offered (tests, previews). */
    private val permissions: DownloadPermissions? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow(MenuUiState())
    val state: StateFlow<MenuUiState> = mutableState.asStateFlow()

    private val eventChannel = Channel<MenuEvent>(Channel.BUFFERED)
    val events: Flow<MenuEvent> = eventChannel.receiveAsFlow()

    fun open(target: WallpaperMenuTarget) {
        val providerId = target.summary.key.providerId
        mutableState.value = MenuUiState(
            target = target,
            providerName = providerId.replaceFirstChar { it.uppercase() },
            canSave = permissions == null,
        )
        permissions?.let { source ->
            viewModelScope.launch {
                // A per-item provider marks items it does not offer; those are never savable.
                val offered = target.summary.downloadAvailability.let {
                    it == null || it == DownloadAvailability.Available
                }
                val savable = try {
                    offered && providerId in source.savableProviders()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: BridgeException) {
                    false
                }
                mutableState.update { current ->
                    if (current.target?.summary?.key == target.summary.key) current.copy(canSave = savable) else current
                }
            }
        }
        viewModelScope.launch {
            val name = try {
                providerNames.names()[providerId]
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeException) {
                null
            } ?: return@launch
            mutableState.update { current ->
                if (current.target?.summary?.key == target.summary.key) current.copy(providerName = name) else current
            }
        }
    }

    fun dismissMenu() = mutableState.update { it.copy(target = null) }

    // Actions (each closes the menu) ----------------------------------------------------------

    fun openWallpaper(onOpenFallback: (WallpaperSummary) -> Unit) {
        val target = mutableState.value.target ?: return
        dismissMenu()
        (target.onOpen ?: { onOpenFallback(target.summary) })()
    }

    fun toggleFavourite() {
        val target = mutableState.value.target ?: return
        dismissMenu()
        target.onToggleFavourite()
    }

    fun addToCollection() {
        val target = mutableState.value.target ?: return
        mutableState.value = MenuUiState(collectionFor = target.summary)
    }

    fun dismissCollection() = mutableState.update { it.copy(collectionFor = null) }

    /** Save to the device: the first time the explanation comes first, then the same download as Detail's. */
    fun save() {
        if (!mutableState.value.canSave) return
        val summary = mutableState.value.target?.summary ?: return
        val providerName = mutableState.value.providerName
        dismissMenu()
        viewModelScope.launch {
            val explain = try {
                saveGate.needsExplanation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeException) {
                // Could not read the flag: show the explanation rather than skipping it.
                true
            }
            if (explain) {
                mutableState.value = MenuUiState(explainSave = summary, providerName = providerName)
            } else {
                startDownload(summary)
            }
        }
    }

    fun confirmSaveExplanation() {
        val summary = mutableState.value.explainSave ?: return
        mutableState.update { it.copy(explainSave = null) }
        viewModelScope.launch {
            try {
                saveGate.markExplained()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeException) {
                // Not persisted: the explanation shows again next time; the save itself proceeds.
            }
            startDownload(summary)
        }
    }

    /** Dismissing the explanation saves nothing. */
    fun dismissSaveExplanation() = mutableState.update { it.copy(explainSave = null) }

    private suspend fun startDownload(summary: WallpaperSummary) {
        try {
            downloads.start(summary)
            eventChannel.send(MenuEvent.SaveStarted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: BridgeException) {
            if (e.kind != ErrorKind.Cancelled) eventChannel.send(MenuEvent.SaveFailed(e.kind))
        }
    }

    fun copyLink() {
        val summary = mutableState.value.target?.summary ?: return
        dismissMenu()
        if (clipboard.copy(linkLabel, summary.pageUrl)) {
            eventChannel.trySend(MenuEvent.LinkCopied)
        } else {
            eventChannel.trySend(MenuEvent.OpenSiteFailed)
        }
    }

    fun openSite() {
        val summary = mutableState.value.target?.summary ?: return
        dismissMenu()
        if (!links.open(summary.pageUrl)) eventChannel.trySend(MenuEvent.OpenSiteFailed)
    }

    /** The target to share, then close the menu; the host starts the system chooser. */
    fun takeShareLink(): String? {
        val summary = mutableState.value.target?.summary ?: return null
        dismissMenu()
        return summary.pageUrl
    }
}
