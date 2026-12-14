package io.github.bruno0416.app.shared.colorpicker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.Radii

/** "Your colour" and "Search uses" swatches. [yours] is null while nothing is picked. */
@Composable
internal fun ColourPreviewRow(yours: Int?, searchUses: Int?, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Radii.lg),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(Dimens.space12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            Swatch(R.string.colors_your_colour, yours, ColorPickerTags.YourColour, Modifier.weight(1f))
            Icon(
                imageVector = AppIcons.ChevronRight.regular,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dimens.icon),
            )
            Swatch(R.string.colors_search_uses, searchUses, ColorPickerTags.SearchUses, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Swatch(label: Int, rgb: Int?, tag: String, modifier: Modifier) {
    val labelText = stringResource(label)
    val hex = rgb?.let(ColorMath::formatHex) ?: stringResource(R.string.colors_no_value)
    Row(
        modifier = modifier
            .testTag(tag)
            .semantics(mergeDescendants = true) {
                contentDescription = labelText
                stateDescription = hex
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
    ) {
        val outline = MaterialTheme.colorScheme.outlineVariant
        Box(
            Modifier
                .size(Dimens.space40)
                .background(if (rgb != null) Color(0xFF000000.toInt() or rgb) else Color.Transparent, RoundedCornerShape(Radii.md))
                .border(BorderStroke(1.dp, outline), RoundedCornerShape(Radii.md))
                .clearAndSetSemantics { },
        )
        Column(Modifier.clearAndSetSemantics { }) {
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = hex,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}
