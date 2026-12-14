package io.github.bruno0416.app.features.search.presentation.widgets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.MAX_PALETTE_COLORS
import io.github.bruno0416.app.features.search.domain.ColourControls
import io.github.bruno0416.app.shared.colorpicker.ColorMath
import io.github.bruno0416.app.shared.colorpicker.colourDescription
import io.github.bruno0416.app.shared.components.SectionHeader
import io.github.bruno0416.motion.pressFeedback

/**
 * Colour filter: six quick swatches plus a palette button that opens the wheel sheet.
 * [selected] are the colours the user asked for (one, or a palette of two to five when
 * [controls] allow it); [applied] is the provider colour a single-colour query uses. When they
 * differ, the hint says so. A last line says how much of the catalogue the colour covers.
 * [content] holds the palette and saved-palette rows below the swatches.
 */
@Composable
fun ColourSection(
    quickColours: List<Int>,
    selected: List<Int>,
    applied: Int?,
    controls: ColourControls,
    onPick: (Int) -> Unit,
    onOpenWheel: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val requested = selected.singleOrNull()
    val multi = controls.multiColour
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            text = stringResource(R.string.search_colour_title),
            action = {
                if (selected.isNotEmpty()) {
                    TextButton(onClick = onClear, modifier = Modifier.testTag(SearchTags.ColourClear)) {
                        Text(stringResource(R.string.common_clear))
                    }
                }
            },
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.screenMargin),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            quickColours.forEach { rgb ->
                Swatch(rgb = rgb, selected = rgb in selected, multi = multi, onClick = { onPick(rgb) })
            }
            // In palette mode the wheel adds colours (shown as chips), so the button stays neutral.
            val custom = requested != null && requested !in quickColours && !multi
            PaletteButton(custom = requested.takeIf { custom }, onClick = onOpenWheel)
        }
        Text(
            text = hintText(selected, applied, controls),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Dimens.screenMargin, vertical = Dimens.space4),
        )
        content()
        scopeNote(controls.scopeFor(selected.size))?.let { note ->
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = Dimens.screenMargin, vertical = Dimens.space4)
                    .testTag(SearchPaletteTags.ScopeNote),
            )
        }
    }
}

/** How much of the catalogue the colour covers; nothing for a native (remote) filter. */
@Composable
private fun scopeNote(support: FilterSupport): String? = when (support) {
    FilterSupport.LocalRefinement -> stringResource(R.string.search_local_note)
    FilterSupport.Native, FilterSupport.Unsupported -> null
}

@Composable
private fun hintText(selected: List<Int>, applied: Int?, controls: ColourControls): String {
    val requested = selected.singleOrNull()
    return when {
        selected.isEmpty() -> if (controls.multiColour) {
            stringResource(R.string.search_palette_optional, MAX_PALETTE_COLORS)
        } else {
            stringResource(R.string.search_colour_optional)
        }
        requested == null -> stringResource(R.string.search_palette_count, selected.size, MAX_PALETTE_COLORS)
        else -> singleHint(requested, applied)
    }
}

@Composable
private fun singleHint(requested: Int, applied: Int?): String = when {
    applied == null || applied == requested ->
        stringResource(R.string.search_colour_selected, ColorMath.formatHex(requested))
    else -> stringResource(
        R.string.search_colour_selected_matched,
        ColorMath.formatHex(requested),
        ColorMath.formatHex(applied),
    )
}

@Composable
private fun Swatch(rgb: Int, selected: Boolean, multi: Boolean, onClick: () -> Unit) {
    val color = rgbColor(rgb)
    val description = stringResource(R.string.search_colour_swatch_cd, colourDescription(rgb))
    val interactionSource = remember { MutableInteractionSource() }
    // The ripple follows the visible 40 dp disc, not the 48 dp touch target around it.
    val indication = ripple(bounded = false, radius = SwatchSize / 2)
    // Palette mode picks several colours (checkboxes); otherwise one (radio buttons).
    val choice = if (multi) {
        Modifier.toggleable(
            value = selected,
            interactionSource = interactionSource,
            indication = indication,
            role = Role.Checkbox,
            onValueChange = { onClick() },
        )
    } else {
        Modifier
            .clickable(interactionSource = interactionSource, indication = indication, role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
    }
    Box(
        modifier = Modifier
            .size(Dimens.touchTarget)
            .pressFeedback(interactionSource)
            .clip(CircleShape)
            .then(choice)
            .testTag(SearchTags.swatch(rgb))
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(SwatchSize)
                .background(color, CircleShape)
                .border(
                    if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(AppIcons.Check.regular, contentDescription = null, tint = onColour(color), modifier = Modifier.size(Dimens.icon))
            }
        }
    }
}

@Composable
private fun PaletteButton(custom: Int?, onClick: () -> Unit) {
    val description = if (custom == null) {
        stringResource(R.string.search_colour_palette_cd)
    } else {
        stringResource(R.string.search_colour_custom_cd, ColorMath.formatHex(custom))
    }
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(Dimens.touchTarget)
            .pressFeedback(interactionSource)
            .clip(CircleShape)
            .clickable(interactionSource = interactionSource, indication = ripple(bounded = false, radius = SwatchSize / 2), role = Role.Button, onClick = onClick)
            .testTag(SearchTags.ColourPalette)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        val fill = custom?.let(::rgbColor) ?: MaterialTheme.colorScheme.surfaceContainerHighest
        Box(
            modifier = Modifier
                .size(SwatchSize)
                .background(fill, CircleShape)
                .border(
                    if (custom != null) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else BorderStroke(0.dp, Color.Transparent),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                AppIcons.Colour.regular,
                contentDescription = null,
                tint = if (custom != null) onColour(fill) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dimens.icon),
            )
        }
    }
}

private fun rgbColor(rgb: Int): Color = Color(0xFF000000.toInt() or (rgb and ColorMath.MAX_RGB))

private fun onColour(background: Color): Color = if (background.luminance() > 0.5f) Color.Black else Color.White

private val SwatchSize = 40.dp
