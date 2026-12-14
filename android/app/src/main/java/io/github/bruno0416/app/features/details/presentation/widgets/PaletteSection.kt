package io.github.bruno0416.app.features.details.presentation.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.FullShape
import io.github.bruno0416.app.shared.components.SectionHeader

/** Test tags of the palette block. */
object PaletteTags {
    const val FindSimilar = "detail-find-similar-colours"
    fun swatch(rgb: Int): String = "detail-swatch-%06X".format(rgb and 0xFFFFFF)
}

private val SwatchDot = 36.dp
private val SelectedRing = 3.dp

/**
 * The wallpaper's colours. When the provider can search by colour ([limit] > 0) the swatches are
 * selectable (one, or up to [limit] for a palette search) and "Find similar colours" searches the
 * same provider with the [selected] colours; otherwise they are plain labels.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaletteSection(
    colours: List<Int>,
    estimated: Boolean,
    selected: List<Int>,
    limit: Int,
    onToggle: (Int) -> Unit,
    onFindSimilar: ((List<Int>) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val selectable = limit > 0 && onFindSimilar != null
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(text = stringResource(if (estimated) R.string.details_colours_estimated else R.string.details_colours))
        if (selectable) {
            Text(
                text = if (limit == 1) {
                    stringResource(R.string.catalog_palette_hint_single)
                } else {
                    pluralStringResource(R.plurals.catalog_palette_hint_multi, limit, limit)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Dimens.screenMargin, vertical = Dimens.space4),
            )
        }
        FlowRow(
            modifier = Modifier.padding(horizontal = Dimens.screenMargin),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            colours.forEach { rgb ->
                PaletteSwatch(rgb = rgb, selected = rgb in selected, onToggle = if (selectable) onToggle else null)
            }
        }
        if (selectable && onFindSimilar != null) {
            OutlinedButton(
                onClick = { onFindSimilar(selected) },
                enabled = selected.isNotEmpty(),
                modifier = Modifier
                    .padding(horizontal = Dimens.screenMargin, vertical = Dimens.space8)
                    .heightIn(min = Dimens.touchTarget)
                    .testTag(PaletteTags.FindSimilar),
            ) {
                Icon(AppIcons.Colour.regular, contentDescription = null, modifier = Modifier.size(Dimens.iconSmall))
                Text(stringResource(R.string.catalog_palette_find), modifier = Modifier.padding(start = Dimens.space8))
            }
        }
    }
}

/** A 48dp swatch; a checkbox-like toggle when [onToggle] is set (selected: ring and check mark). */
@Composable
private fun PaletteSwatch(rgb: Int, selected: Boolean, onToggle: ((Int) -> Unit)?) {
    val hex = "#%06X".format(rgb and 0xFFFFFF)
    val description = if (onToggle != null) {
        stringResource(R.string.catalog_palette_swatch_cd, hex)
    } else {
        stringResource(R.string.details_swatch_cd, hex)
    }
    val colour = Color(0xFF000000.toInt() or (rgb and 0xFFFFFF))
    val base = Modifier.size(Dimens.touchTarget).testTag(PaletteTags.swatch(rgb))
    val interactive = if (onToggle != null) {
        // Unbounded ripple sized to the visible disc and ring: the 48 dp target stays, the press
        // layer never shows square corners around the round swatch.
        base.toggleable(
            value = selected,
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(bounded = false, radius = (SwatchDot + SelectedRing * 2) / 2),
            role = Role.Checkbox,
        ) { onToggle(rgb) }
    } else {
        base
    }
    Box(modifier = interactive.semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        val ring = if (selected) {
            Modifier.border(SelectedRing, MaterialTheme.colorScheme.primary, FullShape)
        } else {
            Modifier
        }
        Box(Modifier.size(SwatchDot + SelectedRing * 2).then(ring), contentAlignment = Alignment.Center) {
            Box(Modifier.size(SwatchDot).background(colour, FullShape), contentAlignment = Alignment.Center) {
                if (selected) {
                    Icon(
                        AppIcons.Check.regular,
                        contentDescription = null,
                        tint = if (colour.luminance() > 0.5f) Color.Black else Color.White,
                        modifier = Modifier.size(Dimens.iconSmall),
                    )
                }
            }
        }
    }
}
