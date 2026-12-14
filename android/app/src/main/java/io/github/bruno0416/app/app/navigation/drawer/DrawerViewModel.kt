package io.github.bruno0416.app.app.navigation.drawer

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.providers.ActiveProviderStore
import io.github.bruno0416.app.features.settings.domain.ProviderReadiness
import io.github.bruno0416.app.features.settings.domain.readiness
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the status line of a provider row says: "Active" or "Tap to explore", plus the provider's
 * readiness when it limits browsing (setup needed). Generic: derived from the
 * descriptor's auth mode and capabilities and whether a key is stored.
 */
data class ProviderStatus(val selected: Boolean, val readiness: ProviderReadiness) {
    /** Readiness worth showing in the drawer; null when the provider is fully usable as it is. */
    val notice: ProviderReadiness?
        get() = readiness.takeIf { it == ProviderReadiness.SetupNeeded }

    /** The provider cannot be browsed until the user adds their key (shown in the error colour). */
    val needsSetup: Boolean get() = readiness == ProviderReadiness.SetupNeeded
}

/** Pure: the status of [info] given whether it is the selected provider. */
fun providerStatus(info: ProviderInfo, selected: Boolean): ProviderStatus = ProviderStatus(selected, info.readiness())

data class DrawerUiState(
    /** The active provider; null until the first read succeeds. */
    val provider: ProviderInfo? = null,
    /** Null until the first read succeeds (the row shows no number). */
    val counts: LibraryCounts? = null,
    /** Every registered provider, in registry order. Empty falls back to [provider] alone. */
    val providers: List<ProviderInfo> = emptyList(),
) {
    val activeId: ProviderId? get() = provider?.descriptor?.id

    /** Rows to draw: all providers, or just the active one before the list loads. */
    val rows: List<ProviderInfo> get() = providers.ifEmpty { listOfNotNull(provider) }
}

class DrawerViewModel(
    private val repository: DrawerRepository,
    private val activeProviders: ActiveProviderStore,
) : ViewModel() {
    private val mutableState = MutableStateFlow(DrawerUiState())
    val state: StateFlow<DrawerUiState> = mutableState.asStateFlow()

    init {
        // The provider rows are known installed descriptors: read them as soon as the app starts so
        // the drawer never opens on an empty section. Opening only refreshes what may have changed.
        refresh()
    }

    /**
     * Re-reads providers, selection and counts. Called once at start and again when the drawer starts
     * to open; equal results do not recompose (StateFlow drops equal values), so rows never rebuild
     * and only a changed status line or count updates in place.
     */
    fun refresh() {
        viewModelScope.launch {
            try {
                readProviders()
                val counts = repository.counts()
                mutableState.update { it.copy(counts = counts) }
            } catch (error: BridgeException) {
                Log.w("DrawerViewModel", "Drawer refresh failed: ${error.kind}")
            }
        }
    }

    /**
     * Makes [id] the explored provider. A provider that still lacks its mandatory key is selected
     * too: Explore shows the setup state, the drawer never blocks the choice.
     */
    fun select(id: ProviderId) {
        selectionGeneration += 1
        val chosen = mutableState.value.providers.firstOrNull { it.descriptor.id == id }
        if (chosen != null) mutableState.update { it.copy(provider = chosen) }
        viewModelScope.launch {
            try {
                activeProviders.select(id)
                readProviders()
            } catch (error: BridgeException) {
                Log.w("DrawerViewModel", "Provider selection failed: ${error.kind}")
                refresh()
            }
        }
    }

    /**
     * Bumped by every [select]. A read that started before a newer selection must not write its
     * (by then stale) active provider over the optimistic one; the selection's own read settles it.
     */
    private var selectionGeneration = 0

    private suspend fun readProviders() {
        val generation = selectionGeneration
        val all = activeProviders.providers()
        val active = activeProviders.active()
        mutableState.update {
            if (generation == selectionGeneration) it.copy(providers = all, provider = active) else it.copy(providers = all)
        }
    }

    class Factory(
        private val repository: DrawerRepository,
        private val activeProviders: ActiveProviderStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = DrawerViewModel(repository, activeProviders) as T
    }
}
