package io.github.bruno0416.app.features.palettes.presentation.state

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.MAX_PALETTE_COLORS
import io.github.bruno0416.app.core.model.SavedPalette
import io.github.bruno0416.app.features.palettes.domain.PALETTE_NAME_MAX
import io.github.bruno0416.app.features.palettes.domain.SavedPalettesRepository
import io.github.bruno0416.app.features.palettes.domain.toPaletteError
import io.github.bruno0416.app.features.palettes.domain.validatePalette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder of the saved palettes: list, create, edit (name and colours), delete with
 * confirmation. Storage and validation authority stay in the engine (SQLite); errors are mapped to
 * [io.github.bruno0416.app.features.palettes.domain.PaletteError] for localised messages.
 */
class SavedPalettesViewModel(private val repository: SavedPalettesRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(SavedPalettesUiState())
    val state: StateFlow<SavedPalettesUiState> = mutableState.asStateFlow()

    init {
        load()
    }

    fun load() {
        mutableState.update { it.copy(load = PalettesLoad.Loading) }
        viewModelScope.launch {
            try {
                val list = repository.list()
                mutableState.update { it.copy(load = PalettesLoad.Ready, palettes = list) }
            } catch (error: BridgeException) {
                if (error.kind == ErrorKind.Cancelled) throw error
                Log.w(TAG, "Saved palettes failed: ${error.kind}")
                mutableState.update { it.copy(load = PalettesLoad.Failed(error.kind)) }
            }
        }
    }

    // Editor -----------------------------------------------------------------------------------------

    /** Opens the form for a new palette made of [colours] (the current search selection). */
    fun startCreate(colours: List<Int>) = mutableState.update {
        it.copy(editor = PaletteEditor(colours = colours.distinct().take(MAX_PALETTE_COLORS)))
    }

    fun startEdit(palette: SavedPalette) = mutableState.update {
        it.copy(editor = PaletteEditor(id = palette.id, name = palette.name, colours = palette.colors))
    }

    fun setName(name: String) = editEditor { it.copy(name = name.take(PALETTE_NAME_MAX + 1)) }

    fun addColour(rgb: Int) = editEditor { e ->
        if (rgb in e.colours || e.colours.size >= MAX_PALETTE_COLORS) e else e.copy(colours = e.colours + rgb)
    }

    fun removeColour(rgb: Int) = editEditor { it.copy(colours = it.colours - rgb) }

    fun dismissEditor() = mutableState.update { it.copy(editor = null) }

    /**
     * Saves the form. A new palette goes first; an edited one keeps its place, matching the
     * engine's order (newest created first), so the list does not jump on the next reload.
     */
    fun saveEditor() {
        val editor = state.value.editor ?: return
        if (editor.saving) return
        validatePalette(editor.name, editor.colours)?.let { error ->
            mutableState.update { it.copy(editor = editor.copy(error = error)) }
            return
        }
        mutableState.update { it.copy(editor = editor.copy(saving = true, error = null)) }
        viewModelScope.launch {
            try {
                val saved = repository.save(editor.id, editor.name.trim(), editor.colours)
                mutableState.update { s ->
                    s.copy(
                        palettes = if (s.palettes.any { it.id == saved.id }) {
                            s.palettes.map { if (it.id == saved.id) saved else it }
                        } else {
                            listOf(saved) + s.palettes
                        },
                        editor = null,
                        load = PalettesLoad.Ready,
                    )
                }
            } catch (error: BridgeException) {
                if (error.kind == ErrorKind.Cancelled) throw error
                Log.w(TAG, "Saving a palette failed: ${error.kind}")
                mutableState.update { s ->
                    s.copy(editor = s.editor?.copy(saving = false, error = error.kind.toPaletteError()))
                }
                // A palette deleted elsewhere: refresh the list so it disappears.
                if (error.kind == ErrorKind.NotFound) reload()
            }
        }
    }

    // Delete -----------------------------------------------------------------------------------------

    fun requestDelete(palette: SavedPalette) = mutableState.update { it.copy(pendingDelete = palette) }

    fun dismissDelete() = mutableState.update { it.copy(pendingDelete = null) }

    /** Deletes the palette awaiting confirmation; on failure it comes back with a message. */
    fun confirmDelete() {
        val palette = state.value.pendingDelete ?: return
        mutableState.update { s -> s.copy(pendingDelete = null, palettes = s.palettes.filterNot { it.id == palette.id }) }
        viewModelScope.launch {
            try {
                repository.delete(palette.id)
            } catch (error: BridgeException) {
                if (error.kind == ErrorKind.Cancelled) throw error
                Log.w(TAG, "Deleting a palette failed: ${error.kind}")
                // Gone already counts as deleted; anything else restores the list from the engine.
                if (error.kind != ErrorKind.NotFound) {
                    mutableState.update { it.copy(message = error.kind.toPaletteError()) }
                    reload()
                }
            }
        }
    }

    fun dismissMessage() = mutableState.update { it.copy(message = null) }

    // Internals --------------------------------------------------------------------------------------

    private fun editEditor(transform: (PaletteEditor) -> PaletteEditor) = mutableState.update { s ->
        s.editor?.let { s.copy(editor = transform(it).copy(error = null)) } ?: s
    }

    private suspend fun reload() {
        try {
            val list = repository.list()
            mutableState.update { it.copy(palettes = list, load = PalettesLoad.Ready) }
        } catch (error: BridgeException) {
            if (error.kind == ErrorKind.Cancelled) throw error
            Log.w(TAG, "Reloading saved palettes failed: ${error.kind}")
        }
    }

    companion object {
        private const val TAG = "SavedPalettes"

        /** Factory for the composition root: `SavedPalettesViewModel.factory(repository)`. */
        fun factory(repository: SavedPalettesRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { SavedPalettesViewModel(repository) }
        }
    }
}
