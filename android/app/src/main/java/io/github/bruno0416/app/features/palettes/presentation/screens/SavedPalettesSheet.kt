package io.github.bruno0416.app.features.palettes.presentation.screens

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bruno0416.app.features.palettes.presentation.state.SavedPalettesViewModel
import io.github.bruno0416.app.features.palettes.presentation.widgets.DeletePaletteDialog
import io.github.bruno0416.app.features.palettes.presentation.widgets.PaletteEditorActions
import io.github.bruno0416.app.features.palettes.presentation.widgets.PaletteEditorDialog
import io.github.bruno0416.app.features.palettes.presentation.widgets.SavedPalettesActions
import io.github.bruno0416.app.features.palettes.presentation.widgets.SavedPalettesSheetContent
import io.github.bruno0416.app.shared.components.AppModalBottomSheet

/**
 * Entry point of the saved palettes: a bottom sheet over the screen that opened it (Search). It
 * knows no routes and no search rules: applying a palette hands its colours to [onApply].
 *
 * @param viewModelFactory from the composition root (`AppContainer.savedPalettesViewModelFactory()`).
 * @param currentColours the colours chosen on the calling screen; "Save current colours" uses them.
 * @param multiColour the active provider searches several colours together (palette search).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedPalettesSheet(
    viewModelFactory: ViewModelProvider.Factory,
    currentColours: List<Int>,
    multiColour: Boolean,
    onApply: (List<Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    val viewModel: SavedPalettesViewModel = viewModel(factory = viewModelFactory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actions = remember(viewModel, currentColours, onApply) {
        SavedPalettesActions(
            onApply = { palette -> onApply(palette.colors) },
            onSaveCurrent = { viewModel.startCreate(currentColours) },
            onEdit = viewModel::startEdit,
            onDelete = viewModel::requestDelete,
            onRetry = viewModel::load,
            onDismissMessage = viewModel::dismissMessage,
        )
    }
    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        SavedPalettesSheetContent(
            state = state,
            canSaveCurrent = currentColours.isNotEmpty(),
            multiColour = multiColour,
            actions = actions,
        )
    }
    state.editor?.let { editor ->
        PaletteEditorDialog(
            editor = editor,
            actions = PaletteEditorActions(
                onName = viewModel::setName,
                onAddColour = viewModel::addColour,
                onRemoveColour = viewModel::removeColour,
                onSave = viewModel::saveEditor,
                onDismiss = viewModel::dismissEditor,
            ),
        )
    }
    state.pendingDelete?.let { palette ->
        DeletePaletteDialog(palette = palette, onConfirm = viewModel::confirmDelete, onDismiss = viewModel::dismissDelete)
    }
}
