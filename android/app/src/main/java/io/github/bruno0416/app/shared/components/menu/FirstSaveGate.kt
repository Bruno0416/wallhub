package io.github.bruno0416.app.shared.components.menu

import io.github.bruno0416.app.core.preferences.PreferencesRepository

/**
 * Decides whether the one-time "where does a save go" explanation (UX-01) must be shown before a
 * save, and records that the user has seen it. Shared by the detail screen and the context menu
 * so both follow the same rule: the first save asks, every later save goes straight through.
 */
class FirstSaveGate(private val preferences: PreferencesRepository) {
    /** True until the user has confirmed the explanation once. Loads the preferences when needed. */
    suspend fun needsExplanation(): Boolean {
        if (!preferences.loaded.value) preferences.load()
        return !preferences.preferences.value.downloadExplained
    }

    /** Persists that the explanation was confirmed. Throws `BridgeException` when persisting fails. */
    suspend fun markExplained() {
        preferences.update { it.copy(downloadExplained = true) }
    }
}
