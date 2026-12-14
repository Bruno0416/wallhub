package io.github.bruno0416.app.features.search.presentation.widgets

import io.github.bruno0416.app.shared.components.SelectablePill

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.shared.components.SectionHeader

/** Selectable chip with a check mark when selected, used by every single or multiple choice. */
@Composable
internal fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    SelectablePill(label = label, selected = selected, onClick = onClick, modifier = modifier, enabled = enabled)
}

/** Category chips of the provider (multiple choice; the last one cannot be deselected). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategorySection(
    available: List<WallpaperCategory>,
    selected: List<WallpaperCategory>,
    onToggle: (WallpaperCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (available.size < 2) return
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(text = stringResource(R.string.search_categories_title))
        FlowRow(
            modifier = Modifier.padding(horizontal = Dimens.screenMargin),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            available.forEach { category ->
                ChoiceChip(
                    label = stringResource(category.labelRes()),
                    selected = category in selected,
                    onClick = { onToggle(category) },
                )
            }
        }
    }
}
