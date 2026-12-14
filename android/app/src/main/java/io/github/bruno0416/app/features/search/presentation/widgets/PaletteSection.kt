package io.github.bruno0416.app.features.search.presentation.widgets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.MAX_PALETTE_COLORS
import io.github.bruno0416.app.core.model.PaletteMatch
import io.github.bruno0416.app.features.search.domain.SearchDraft
import io.github.bruno0416.app.shared.colorpicker.SelectedColoursRow
import io.github.bruno0416.app.shared.components.ExpressiveListSection
import io.github.bruno0416.app.shared.components.GroupedListTrailingIcon
import io.github.bruno0416.app.shared.components.SegmentedPills

object SearchPaletteTags {
    const val Chips = "search_palette_chips"
    const val Mode = "search_palette_mode"
    const val ModeExplanation = "search_palette_mode_explanation"
    const val ScopeNote = "search_colour_scope_note"
    const val SavedPalettes = "search_saved_palettes"
    fun mode(match: PaletteMatch): String = "search_palette_mode_${match.name}"
}

/**
 * Palette search controls under the swatches: the chosen colours as removable chips with an "Add
 * colour" chip (the wheel), and, from two colours, the match mode with a one-line explanation.
 */
@Composable
fun PaletteSelection(
    selected: List<Int>,
    match: PaletteMatch,
    onRemove: (Int) -> Unit,
    onAdd: () -> Unit,
    onMatch: (PaletteMatch) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (selected.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = Dimens.screenMargin)) {
        SelectedColoursRow(
            colours = selected,
            maxColours = MAX_PALETTE_COLORS,
            onRemove = onRemove,
            onAdd = onAdd,
            modifier = Modifier.fillMaxWidth().testTag(SearchPaletteTags.Chips),
        )
        if (selected.size >= SearchDraft.MIN_PALETTE_COLORS) {
            PaletteModeToggle(match = match, onMatch = onMatch)
        }
    }
}

/** "Any colour" / "Full palette", announced as a two-option radio group, with what it does. */
@Composable
private fun PaletteModeToggle(match: PaletteMatch, onMatch: (PaletteMatch) -> Unit) {
    val groupDescription = stringResource(R.string.search_palette_mode_cd)
    SegmentedPills(
        options = PaletteMatch.entries,
        isSelected = { it == match },
        onSelect = onMatch,
        label = { stringResource(it.labelRes()) },
        modifier = Modifier
            .padding(top = Dimens.space8)
            .semantics { contentDescription = groupDescription }
            .testTag(SearchPaletteTags.Mode),
    )
    Text(
        text = stringResource(match.explanationRes()),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Dimens.space4).testTag(SearchPaletteTags.ModeExplanation),
    )
}

/** Row opening the saved palettes sheet. */
@Composable
fun SavedPalettesEntry(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val headline = stringResource(R.string.palettes_title)
    val supporting = stringResource(R.string.search_saved_palettes_supporting)
    ExpressiveListSection(title = null, modifier = modifier.padding(horizontal = Dimens.screenMargin, vertical = Dimens.space4)) {
        item(
            headline = headline,
            supporting = supporting,
            leadingIcon = AppIcons.Appearance,
            onClick = onOpen,
            trailing = { GroupedListTrailingIcon(AppIcons.ChevronRight.regular) },
            modifier = Modifier.testTag(SearchPaletteTags.SavedPalettes),
        )
    }
}

private fun PaletteMatch.labelRes(): Int = when (this) {
    PaletteMatch.Any -> R.string.search_palette_mode_any
    PaletteMatch.All -> R.string.search_palette_mode_all
}

private fun PaletteMatch.explanationRes(): Int = when (this) {
    PaletteMatch.Any -> R.string.search_palette_mode_any_explanation
    PaletteMatch.All -> R.string.search_palette_mode_all_explanation
}
