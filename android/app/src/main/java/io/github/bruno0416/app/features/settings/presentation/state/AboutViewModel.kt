package io.github.bruno0416.app.features.settings.presentation.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.features.settings.domain.ProviderSettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Providers shown for attribution on the About screen. */
class AboutViewModel(repository: ProviderSettingsRepository) : ViewModel() {
    private val mutable = MutableStateFlow<List<ProviderInfo>>(emptyList())
    val providers: StateFlow<List<ProviderInfo>> = mutable.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                mutable.value = repository.providers()
            } catch (_: BridgeException) {
                // Attribution is optional here; the licence list still works without it.
            }
        }
    }
}
