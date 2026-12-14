package io.github.bruno0416.app.features.palettes.presentation.state

import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.SavedPalette
import io.github.bruno0416.app.features.palettes.domain.PaletteError

/** Whether the saved palettes have been read. */
sealed interface PalettesLoad {
    data object Loading : PalettesLoad
    data class Failed(val kind: ErrorKind) : PalettesLoad
    data object Ready : PalettesLoad
}

/**
 * The create/edit form of one palette: [id] null creates. [error] is shown under the name field
 * (name and engine errors) and stays until the next edit.
 */
data class PaletteEditor(
    val id: Long? = null,
    val name: String = "",
    val colours: List<Int> = emptyList(),
    val error: PaletteError? = null,
    val saving: Boolean = false,
) {
    val isNew: Boolean get() = id == null
}

/** Everything the saved-palettes sheet shows. */
data class SavedPalettesUiState(
    val load: PalettesLoad = PalettesLoad.Loading,
    val palettes: List<SavedPalette> = emptyList(),
    /** Open create/edit form; null while closed. */
    val editor: PaletteEditor? = null,
    /** Palette waiting for the delete confirmation; null while none is asked. */
    val pendingDelete: SavedPalette? = null,
    /** A failed delete, shown once in the sheet; cleared by [SavedPalettesViewModel.dismissMessage]. */
    val message: PaletteError? = null,
)
