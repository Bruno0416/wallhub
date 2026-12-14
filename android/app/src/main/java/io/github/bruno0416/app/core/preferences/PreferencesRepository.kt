package io.github.bruno0416.app.core.preferences

import io.github.bruno0416.app.core.model.ThemeMode
import io.github.bruno0416.app.core.model.Preferences
import io.github.bruno0416.app.core.model.ThemePreference
import kotlinx.coroutines.flow.StateFlow

/**
 * App-wide preferences held by the engine (`Preferences`). [preferences] is the single observable
 * source for the root theme, the language and every screen that reads a preference.
 */
interface PreferencesRepository {
    /** Current preferences; defaults until [load] completes. */
    val preferences: StateFlow<Preferences>

    /** True once [load] has succeeded at least once (the stored values are in [preferences]). */
    val loaded: StateFlow<Boolean>

    /** Reads the stored preferences from the engine. Safe to call more than once. */
    suspend fun load()

    /**
     * Applies [transform] to the current preferences, publishes the result immediately and persists
     * it. When persisting fails the previous value is restored and the error is rethrown.
     */
    suspend fun update(transform: (Preferences) -> Preferences)
}

fun ThemePreference.toThemeMode(): ThemeMode = when (this) {
    ThemePreference.System -> ThemeMode.System
    ThemePreference.Light -> ThemeMode.Light
    ThemePreference.Dark -> ThemeMode.Dark
}
