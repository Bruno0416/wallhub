package io.github.bruno0416.app.core.providers

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.preferences.PreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [ActiveProviderStore] over the engine: the provider list comes from `list_providers`, the choice
 * is the `active_provider` preference (persisted in SQLite by the engine).
 */
class EngineActiveProviderStore(
    private val engine: suspend () -> EngineApi,
    private val preferences: PreferencesRepository,
) : ActiveProviderStore {
    private val mutableActive = MutableStateFlow<ProviderId?>(null)
    override val activeId: StateFlow<ProviderId?> = mutableActive.asStateFlow()

    override suspend fun providers(): List<ProviderInfo> = engine().listProviders()

    override suspend fun active(): ProviderInfo {
        val all = providers()
        if (all.isEmpty()) throw BridgeException(ErrorKind.Unexpected)
        if (!preferences.loaded.value) preferences.load()
        val stored = preferences.preferences.value.activeProvider
        val chosen = all.firstOrNull { it.descriptor.id == stored } ?: all.first()
        mutableActive.value = chosen.descriptor.id
        return chosen
    }

    override suspend fun select(id: ProviderId) {
        if (providers().none { it.descriptor.id == id }) return
        if (mutableActive.value == id && preferences.preferences.value.activeProvider == id) return
        mutableActive.value = id
        preferences.update { it.copy(activeProvider = id) }
    }
}
