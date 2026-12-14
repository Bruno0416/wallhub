package io.github.bruno0416.app.shared.colorpicker

import io.github.bruno0416.app.shared.components.ActionPill
import io.github.bruno0416.app.shared.components.PillIconSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens

object SelectedColoursTags {
    const val Add = "selected_colours_add"
    fun chip(rgb: Int): String = "selected_colour_$rgb"
}

/**
 * The colours picked for a multi-colour choice, as removable chips (swatch + HEX), followed by an
 * "Add colour" chip while fewer than [maxColours] are chosen. Generic: it knows no feature.
 * Chips keep the Material 48dp touch target; TalkBack reads "Remove Blue, #0099CC".
 */
@Composable
fun SelectedColoursRow(
    colours: List<Int>,
    maxColours: Int,
    onRemove: (Int) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
    ) {
        colours.forEach { rgb ->
            val description = stringResource(R.string.colors_remove_cd, colourDescription(rgb))
            ActionPill(
                label = ColorMath.formatHex(rgb),
                onClick = { onRemove(rgb) },
                selected = true,
                leading = { ColourDot(rgb, Modifier.size(PillIconSize)) },
                trailingIcon = AppIcons.Close.regular,
                modifier = Modifier
                    .testTag(SelectedColoursTags.chip(rgb))
                    .semantics(mergeDescendants = true) { contentDescription = description },
            )
        }
        if (colours.size < maxColours) {
            ActionPill(
                label = stringResource(R.string.colors_add),
                onClick = onAdd,
                leadingIcon = AppIcons.Add.regular,
                modifier = Modifier.testTag(SelectedColoursTags.Add),
            )
        }
    }
}

/** Small filled circle of [rgb] with a hairline so light colours stay visible. */
@Composable
fun ColourDot(rgb: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(Dimens.iconSmall)
            .background(rgbToColor(rgb), CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
    )
}
