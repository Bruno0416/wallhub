package io.github.bruno0416.app.features.palettes.presentation.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.SavedPalette
import io.github.bruno0416.app.features.palettes.presentation.state.PalettesLoad
import io.github.bruno0416.app.features.palettes.presentation.state.SavedPalettesUiState
import io.github.bruno0416.app.shared.colorpicker.ColourDot
import io.github.bruno0416.app.shared.colorpicker.colourDescription
import io.github.bruno0416.app.shared.components.AppLoadingIndicator
import io.github.bruno0416.app.shared.components.ExpressiveListSection
import io.github.bruno0416.app.shared.components.SheetHeader

object SavedPalettesTags {
    const val Sheet = "palettes_sheet"
    const val SaveCurrent = "palettes_save_current"
    const val Empty = "palettes_empty"
    const val Retry = "palettes_retry"
    const val Message = "palettes_message"
    fun palette(name: String) = "palettes_item_$name"
    fun edit(name: String) = "palettes_edit_$name"
    fun delete(name: String) = "palettes_delete_$name"
}

/** What the saved-palettes sheet can ask for. */
class SavedPalettesActions(
    val onApply: (SavedPalette) -> Unit,
    val onSaveCurrent: () -> Unit,
    val onEdit: (SavedPalette) -> Unit,
    val onDelete: (SavedPalette) -> Unit,
    val onRetry: () -> Unit,
    val onDismissMessage: () -> Unit,
)

/**
 * Body of the saved-palettes sheet: a "Save current colours" action, then the palettes (tap
 * applies one to the search; edit and delete at the end of the row). [multiColour] is false when
 * the provider searches one colour only: multi-colour palettes then say only the first is used.
 */
@Composable
fun SavedPalettesSheetContent(
    state: SavedPalettesUiState,
    canSaveCurrent: Boolean,
    multiColour: Boolean,
    actions: SavedPalettesActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag(SavedPalettesTags.Sheet)) {
        SheetHeader(
            title = stringResource(R.string.palettes_title),
            showDragHandle = false,
            action = {
                TextButton(
                    onClick = actions.onSaveCurrent,
                    enabled = canSaveCurrent,
                    modifier = Modifier.heightIn(min = Dimens.touchTarget).testTag(SavedPalettesTags.SaveCurrent),
                ) { Text(stringResource(R.string.palettes_save_current)) }
            },
        )
        state.message?.let { error ->
            MessageRow(text = stringResource(error.messageRes()), onDismiss = actions.onDismissMessage)
        }
        when (val load = state.load) {
            PalettesLoad.Loading -> AppLoadingIndicator(
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(Dimens.space16),
            )
            is PalettesLoad.Failed -> FailedRow(onRetry = actions.onRetry)
            PalettesLoad.Ready -> if (state.palettes.isEmpty()) {
                Hint(
                    text = stringResource(if (canSaveCurrent) R.string.palettes_empty_can_save else R.string.palettes_empty),
                    modifier = Modifier.testTag(SavedPalettesTags.Empty),
                )
            } else {
                PaletteList(palettes = state.palettes, multiColour = multiColour, actions = actions)
            }
        }
        if (!canSaveCurrent && state.palettes.isNotEmpty()) {
            Hint(text = stringResource(R.string.palettes_save_hint))
        }
    }
}

@Composable
private fun PaletteList(palettes: List<SavedPalette>, multiColour: Boolean, actions: SavedPalettesActions) {
    val firstOnly = stringResource(R.string.palettes_first_colour_only)
    val counts = palettes.associate { it.id to pluralStringResource(R.plurals.palettes_colour_count, it.colors.size, it.colors.size) }
    ExpressiveListSection(title = null, modifier = Modifier.padding(horizontal = Dimens.screenMargin, vertical = Dimens.space8)) {
        palettes.forEach { palette ->
            item(
                headline = palette.name,
                supporting = if (!multiColour && palette.colors.size > 1) firstOnly else counts[palette.id],
                onClick = { actions.onApply(palette) },
                modifier = Modifier.testTag(SavedPalettesTags.palette(palette.name)),
                trailing = { PaletteRowEnd(palette, actions) },
            )
        }
    }
}

@Composable
private fun PaletteRowEnd(palette: SavedPalette, actions: SavedPalettesActions) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PaletteStrip(colours = palette.colors)
        IconButton(onClick = { actions.onEdit(palette) }, modifier = Modifier.testTag(SavedPalettesTags.edit(palette.name))) {
            Icon(AppIcons.Edit.regular, contentDescription = stringResource(R.string.palettes_edit_cd, palette.name))
        }
        IconButton(onClick = { actions.onDelete(palette) }, modifier = Modifier.testTag(SavedPalettesTags.delete(palette.name))) {
            Icon(AppIcons.Delete.regular, contentDescription = stringResource(R.string.palettes_delete_cd, palette.name))
        }
    }
}

/** The colours of a palette as small dots; read by TalkBack as their names and HEX codes. */
@Composable
internal fun PaletteStrip(colours: List<Int>, modifier: Modifier = Modifier) {
    val description = colours.map { colourDescription(it) }.joinToString(separator = "; ")
    Row(
        modifier = modifier.semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        colours.forEach { ColourDot(it) }
    }
}

@Composable
private fun FailedRow(onRetry: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.screenMargin),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.palettes_load_failed),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry, modifier = Modifier.testTag(SavedPalettesTags.Retry)) {
            Text(stringResource(R.string.common_retry))
        }
    }
}

@Composable
private fun MessageRow(text: String, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.screenMargin).testTag(SavedPalettesTags.Message),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) }
    }
}

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = Dimens.screenMargin, vertical = Dimens.space12),
    )
}
