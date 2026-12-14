package io.github.bruno0416.app.features.settings.data

import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.model.Preferences
import io.github.bruno0416.app.core.preferences.PreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class EnginePreferencesRepository(
    private val engine: suspend () -> EngineApi,
) : PreferencesRepository {
    private val state = MutableStateFlow(Preferences())
    private val mutex = Mutex()

    private val loadedState = MutableStateFlow(false)

    override val preferences: StateFlow<Preferences> = state
    override val loaded: StateFlow<Boolean> = loadedState

    override suspend fun load() {
        mutex.withLock {
            state.value = engine().getPreferences()
            loadedState.value = true
        }
    }

    override suspend fun update(transform: (Preferences) -> Preferences) {
        mutex.withLock {
            val previous = state.value
            val next = transform(previous)
            if (next == previous) return
            state.value = next
            try {
                engine().setPreferences(next)
            } catch (e: Exception) {
                state.value = previous
                throw e
            }
        }
    }
}
