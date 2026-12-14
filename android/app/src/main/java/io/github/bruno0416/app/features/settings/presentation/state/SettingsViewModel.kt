package io.github.bruno0416.app.features.settings.presentation.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.DuplicatePolicy
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.GridDensity
import io.github.bruno0416.app.core.model.Preferences
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.ThemePreference
import io.github.bruno0416.app.core.preferences.PreferencesRepository
import io.github.bruno0416.app.features.settings.domain.ProviderSettingsRepository
import io.github.bruno0416.app.features.settings.domain.StorageRepository
import io.github.bruno0416.app.app.theme.supportsDynamicColor
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Bottom sheet currently open on the settings overview. */
enum class SettingsSheet { Theme, Grid, Language, Duplicates, Orientation }

data class SettingsUiState(
    val preferences: Preferences = Preferences(),
    val providers: List<ProviderInfo> = emptyList(),
    /** Providers offered only for an account sign-in test (non-release builds). */
    val accountTests: List<io.github.bruno0416.app.core.model.ProviderDescriptor> = emptyList(),
    val historyCount: Int = 0,
    val cacheBytes: Long? = null,
    val sheet: SettingsSheet? = null,
    val confirmClearHistory: Boolean = false,
    /** Material You exists on this device (API 31+); the device-colours row is hidden otherwise. */
    val deviceColorsAvailable: Boolean = false,
)

sealed interface SettingsEvent {
    /** A change could not be saved; the previous value is back. */
    data class Failed(val kind: ErrorKind) : SettingsEvent
}

class SettingsViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val providersRepository: ProviderSettingsRepository,
    private val storage: StorageRepository,
    sdkInt: Int,
) : ViewModel() {
    private val eventChannel = Channel<SettingsEvent>(Channel.BUFFERED)

    val events: Flow<SettingsEvent> = eventChannel.receiveAsFlow()

    private val combined = MutableStateFlow(SettingsUiState(deviceColorsAvailable = supportsDynamicColor(sdkInt)))
    val state: StateFlow<SettingsUiState> = combined.asStateFlow()

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                combined.value = combined.value.copy(preferences = prefs)
            }
        }
        refresh()
    }

    /** Reloads the data that other screens can change (providers, cache, history). */
    fun refresh() {
        viewModelScope.launch {
            runCatchingBridge { preferencesRepository.load() }
            runCatchingBridge { providersRepository.providers() }?.let { list -> mutate { copy(providers = list) } }
            runCatchingBridge { providersRepository.accountOnlyProviders() }?.let { list -> mutate { copy(accountTests = list) } }
            runCatchingBridge { storage.cacheStats().imageBytes }?.let { bytes -> mutate { copy(cacheBytes = bytes) } }
            runCatchingBridge { storage.historyCount() }?.let { count -> mutate { copy(historyCount = count) } }
        }
    }

    fun openSheet(sheet: SettingsSheet) = mutate { copy(sheet = sheet) }

    fun closeSheet() = mutate { copy(sheet = null) }

    fun setTheme(theme: ThemePreference) = change { it.copy(theme = theme) }

    fun setDeviceColors(enabled: Boolean) = change { it.copy(dynamicColor = enabled) }

    /** Pure black background in dark theme; independent of the device colours. */
    fun setAmoled(enabled: Boolean) = change { it.copy(amoled = enabled) }

    fun setDensity(density: GridDensity) = change { it.copy(density = density) }

    fun setLocale(tag: String?) = change { it.copy(locale = tag) }

    fun setSearchHistoryEnabled(enabled: Boolean) = change { it.copy(searchHistoryEnabled = enabled) }

    fun setDuplicatePolicy(policy: DuplicatePolicy) = change { it.copy(duplicatePolicy = policy) }

    /** Starting orientation of Explore and Search; the filters can still change it per session. */
    fun setDefaultOrientation(orientation: DefaultOrientation) = change { it.copy(defaultOrientation = orientation) }

    /** Makes the "where did my wallpaper go" explanation appear again on the next save. */
    fun resetDownloadExplanation() = change { it.copy(downloadExplained = false) }

    fun askClearHistory() = mutate { copy(confirmClearHistory = true) }

    fun dismissClearHistory() = mutate { copy(confirmClearHistory = false) }

    fun confirmClearHistory() {
        mutate { copy(confirmClearHistory = false) }
        viewModelScope.launch {
            try {
                storage.clearHistory()
                mutate { copy(historyCount = 0) }
            } catch (e: BridgeException) {
                eventChannel.send(SettingsEvent.Failed(e.kind))
            }
        }
    }

    private fun change(transform: (Preferences) -> Preferences) {
        viewModelScope.launch {
            try {
                preferencesRepository.update(transform)
            } catch (e: BridgeException) {
                eventChannel.send(SettingsEvent.Failed(e.kind))
            }
        }
    }

    private fun mutate(block: SettingsUiState.() -> SettingsUiState) {
        combined.update { it.block() }
    }

    private suspend fun <T> runCatchingBridge(block: suspend () -> T): T? = try {
        block()
    } catch (_: BridgeException) {
        null
    }
}
