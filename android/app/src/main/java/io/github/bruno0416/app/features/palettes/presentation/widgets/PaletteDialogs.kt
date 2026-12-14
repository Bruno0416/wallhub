package io.github.bruno0416.app.features.palettes.presentation.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.MAX_PALETTE_COLORS
import io.github.bruno0416.app.core.model.SavedPalette
import io.github.bruno0416.app.features.palettes.domain.PALETTE_NAME_MAX
import io.github.bruno0416.app.features.palettes.domain.PaletteError
import io.github.bruno0416.app.features.palettes.presentation.state.PaletteEditor
import io.github.bruno0416.app.shared.colorpicker.ColorPickerSheet
import io.github.bruno0416.app.shared.colorpicker.SelectedColoursRow

object PaletteDialogTags {
    const val NameField = "palette_name_field"
    const val Error = "palette_editor_error"
    const val Save = "palette_editor_save"
    const val ConfirmDelete = "palette_delete_confirm"
}

/** What the palette editor can ask for. */
class PaletteEditorActions(
    val onName: (String) -> Unit,
    val onAddColour: (Int) -> Unit,
    val onRemoveColour: (Int) -> Unit,
    val onSave: () -> Unit,
    val onDismiss: () -> Unit,
)

/**
 * Create or edit a palette: its name (1 to [PALETTE_NAME_MAX] characters) and one to five colours
 * (chips with remove; "Add colour" opens the colour wheel). Errors appear under the name field.
 */
@Composable
fun PaletteEditorDialog(editor: PaletteEditor, actions: PaletteEditorActions) {
    var showWheel by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = actions.onDismiss,
        title = { Text(stringResource(if (editor.isNew) R.string.palettes_new_title else R.string.palettes_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
                OutlinedTextField(
                    value = editor.name,
                    onValueChange = actions.onName,
                    singleLine = true,
                    isError = editor.error?.isNameError() == true,
                    label = { Text(stringResource(R.string.palettes_name_label)) },
                    supportingText = {
                        val error = editor.error?.takeIf { it.isNameError() }
                        Text(
                            text = error?.let { stringResource(it.messageRes()) }
                                ?: stringResource(R.string.palettes_name_hint, PALETTE_NAME_MAX),
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag(PaletteDialogTags.NameField),
                )
                Text(
                    text = stringResource(R.string.palettes_colours_label, MAX_PALETTE_COLORS),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SelectedColoursRow(
                    colours = editor.colours,
                    maxColours = MAX_PALETTE_COLORS,
                    onRemove = actions.onRemoveColour,
                    onAdd = { showWheel = true },
                )
                editor.error?.takeUnless { it.isNameError() }?.let { error ->
                    Text(
                        text = stringResource(error.messageRes()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag(PaletteDialogTags.Error),
                    )
                }
            }
        },
        confirmButton = {
            FilledTonalButton(
                onClick = actions.onSave,
                enabled = !editor.saving,
                modifier = Modifier.testTag(PaletteDialogTags.Save),
            ) { Text(stringResource(R.string.palettes_save)) }
        },
        dismissButton = { TextButton(onClick = actions.onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
    if (showWheel) {
        // A saved palette keeps the exact colours; each search adapts them to its provider.
        ColorPickerSheet(
            initial = editor.colours.lastOrNull(),
            resolver = { it },
            onApply = { colour ->
                showWheel = false
                actions.onAddColour(colour)
            },
            onDismiss = { showWheel = false },
        )
    }
}

/** Asks before deleting [palette]; nothing else changes. */
@Composable
fun DeletePaletteDialog(palette: SavedPalette, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.palettes_delete_title, palette.name)) },
        text = { Text(stringResource(R.string.palettes_delete_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag(PaletteDialogTags.ConfirmDelete)) {
                Text(stringResource(R.string.common_delete))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

private fun PaletteError.isNameError(): Boolean =
    this == PaletteError.EmptyName || this == PaletteError.NameTooLong || this == PaletteError.Duplicate

/** Localised message of a palette error. */
internal fun PaletteError.messageRes(): Int = when (this) {
    PaletteError.EmptyName -> R.string.palettes_error_empty_name
    PaletteError.NameTooLong -> R.string.palettes_error_name_too_long
    PaletteError.NoColours -> R.string.palettes_error_no_colours
    PaletteError.TooManyColours -> R.string.palettes_error_too_many_colours
    PaletteError.Invalid -> R.string.palettes_error_invalid
    PaletteError.Duplicate -> R.string.palettes_error_duplicate
    PaletteError.NotFound -> R.string.palettes_error_not_found
    PaletteError.Failed -> R.string.palettes_error_failed
}
