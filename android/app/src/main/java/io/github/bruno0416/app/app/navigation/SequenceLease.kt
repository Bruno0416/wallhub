package io.github.bruno0416.app.app.navigation

import androidx.lifecycle.ViewModel
import io.github.bruno0416.app.shared.sequence.WallpaperSequenceRegistry

/**
 * Holds a registered result session for as long as the viewer entry that uses it is on the back
 * stack: it lives in that entry's ViewModel store and unregisters the session when the store is
 * cleared (the entry was popped), not when its content merely leaves the screen (a tab switch).
 */
internal class SequenceLease(
    private val registry: WallpaperSequenceRegistry,
    private val id: String,
) : ViewModel() {
    override fun onCleared() {
        registry.unregister(id)
    }
}
