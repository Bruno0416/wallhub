package io.github.bruno0416.app.features.search.presentation.widgets

import io.github.bruno0416.app.shared.components.ActionPill
import io.github.bruno0416.app.shared.components.PillIconSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.TextFieldShape
import io.github.bruno0416.app.core.model.AspectRatioSpec
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.FileType
import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.core.model.Resolution
import io.github.bruno0416.app.features.search.domain.RatingAvailability
import io.github.bruno0416.app.features.search.domain.ResolutionError
import io.github.bruno0416.app.features.search.domain.ResolutionMode
import io.github.bruno0416.app.features.search.domain.SearchDraft
import io.github.bruno0416.app.shared.components.SegmentedPills
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenu
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenuItem
import io.github.bruno0416.app.shared.components.menu.MenuItemPosition
import io.github.bruno0416.app.shared.components.menu.menuAnchorSemantics
import io.github.bruno0416.app.shared.components.menu.menuAnchorStateDescription
import io.github.bruno0416.motion.ExpandCollapse
import io.github.bruno0416.motion.MotionRole
import io.github.bruno0416.motion.animateDisclosureRotation

/** A titled block inside the expanded "More filters" card. */
@Composable
internal fun FilterGroup(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(Dimens.space16), verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            content()
        }
    }
}

@Composable
internal fun LocalFilterNote() {
    Text(
        text = stringResource(R.string.search_local_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OrientationGroup(
    selected: OrientationFilter,
    showOrientation: Boolean,
    isLocal: Boolean,
    fitVisible: Boolean,
    fitChecked: Boolean,
    fitIsLocal: Boolean,
    onSelect: (OrientationFilter) -> Unit,
    onFitChange: (Boolean) -> Unit,
) {
    val options = listOf(OrientationFilter.Portrait, OrientationFilter.Landscape, OrientationFilter.Any)
    val groupTitle = stringResource(if (showOrientation) R.string.search_orientation_title else R.string.search_fit_title)
    FilterGroup(title = groupTitle) {
        if (showOrientation) {
            SegmentedPills(
                options = options,
                isSelected = { it == selected || (it == OrientationFilter.Any && selected == OrientationFilter.Square) },
                onSelect = onSelect,
                label = { stringResource(it.labelRes()) },
            )
            if (isLocal) LocalFilterNote()
        }
        if (fitVisible) {
            val title = stringResource(R.string.search_fit_title)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimens.touchTarget)
                    .toggleable(value = fitChecked, role = Role.Switch, onValueChange = onFitChange),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        stringResource(R.string.search_fit_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = fitChecked, onCheckedChange = null)
            }
            if (fitIsLocal) LocalFilterNote()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ResolutionGroup(
    draft: SearchDraft,
    presets: List<Resolution>,
    exactAvailable: Boolean,
    onMode: (ResolutionMode) -> Unit,
    onWidth: (String) -> Unit,
    onHeight: (String) -> Unit,
    onPreset: (Resolution) -> Unit,
) {
    FilterGroup(title = stringResource(R.string.search_resolution_title)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            ChoiceChip(stringResource(R.string.search_resolution_any), draft.resolutionMode == ResolutionMode.Any, { onMode(ResolutionMode.Any) })
            ChoiceChip(stringResource(R.string.search_resolution_at_least), draft.resolutionMode == ResolutionMode.AtLeast, { onMode(ResolutionMode.AtLeast) })
            if (exactAvailable) {
                ChoiceChip(stringResource(R.string.search_resolution_exactly), draft.resolutionMode == ResolutionMode.Exactly, { onMode(ResolutionMode.Exactly) })
            }
        }
        ExpandCollapse(visible = draft.resolutionMode != ResolutionMode.Any, role = MotionRole.Spatial) {
            val error = draft.resolutionError() == ResolutionError.Invalid
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8), verticalAlignment = Alignment.Top) {
                    DimensionField(
                        value = draft.resolutionWidth,
                        label = stringResource(R.string.search_resolution_width),
                        onChange = onWidth,
                        isError = error && SearchDraft.parseDimension(draft.resolutionWidth) == null,
                        tag = SearchTags.ResolutionWidth,
                        modifier = Modifier.weight(1f),
                    )
                    Text("×", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Dimens.space16))
                    DimensionField(
                        value = draft.resolutionHeight,
                        label = stringResource(R.string.search_resolution_height),
                        onChange = onHeight,
                        isError = error && SearchDraft.parseDimension(draft.resolutionHeight) == null,
                        tag = SearchTags.ResolutionHeight,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (error) {
                    Text(
                        text = stringResource(R.string.search_resolution_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag(SearchTags.ResolutionError),
                    )
                }
                PresetMenu(presets = presets, onPick = onPreset)
            }
        }
    }
}

@Composable
private fun DimensionField(
    value: String,
    label: String,
    onChange: (String) -> Unit,
    isError: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        shape = TextFieldShape,
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.testTag(tag),
    )
}

@Composable
private fun PresetMenu(presets: List<Resolution>, onPick: (Resolution) -> Unit) {
    if (presets.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    val description = stringResource(R.string.search_resolution_presets_cd)
    val chevronTurn by animateDisclosureRotation(open)
    val anchorState = menuAnchorStateDescription(open)
    Box {
        ActionPill(
            label = description,
            onClick = { open = true },
            leadingIcon = AppIcons.Resolution.regular,
            trailing = {
                Icon(
                    AppIcons.ChevronDown.regular,
                    contentDescription = null,
                    modifier = Modifier.size(PillIconSize).rotate(chevronTurn),
                )
            },
            modifier = Modifier.menuAnchorSemantics(open, anchorState) { open = it },
        )
        ExpressiveMenu(expanded = open, onDismissRequest = { open = false }) {
            presets.forEachIndexed { index, size ->
                ExpressiveMenuItem(
                    text = "${size.width} × ${size.height}",
                    onClick = {
                        open = false
                        onPick(size)
                    },
                    position = MenuItemPosition.of(index, presets.size),
                )
            }
        }
    }
}

/** Aspect-ratio shortcuts (the Figma audit list). */
internal val RatioPresets: List<AspectRatioSpec> = listOf(
    AspectRatioSpec(9, 16), AspectRatioSpec(9, 18), AspectRatioSpec(9, 21),
    AspectRatioSpec(16, 9), AspectRatioSpec(21, 9), AspectRatioSpec(1, 1),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RatioGroup(selected: AspectRatioSpec?, onSelect: (AspectRatioSpec?) -> Unit) {
    FilterGroup(title = stringResource(R.string.search_ratio_title)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            ChoiceChip(stringResource(R.string.search_ratio_any), selected == null, { onSelect(null) })
            RatioPresets.forEach { ratio ->
                ChoiceChip("${ratio.width}:${ratio.height}", selected == ratio, { onSelect(ratio) })
            }
        }
    }
}

@Composable
internal fun TagsGroup(tags: String, onChange: (String) -> Unit) {
    FilterGroup(title = stringResource(R.string.search_tags_title)) {
        OutlinedTextField(
            shape = TextFieldShape,
            value = tags,
            onValueChange = onChange,
            label = { Text(stringResource(R.string.search_tags_label)) },
            supportingText = { Text(stringResource(R.string.search_tags_supporting)) },
            trailingIcon = if (tags.isNotEmpty()) {
                {
                    IconButton(onClick = { onChange("") }) {
                        Icon(AppIcons.Close.regular, contentDescription = stringResource(R.string.common_clear))
                    }
                }
            } else {
                null
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ContentGroup(
    offered: List<ContentRating>,
    selected: List<ContentRating>,
    availability: Map<ContentRating, RatingAvailability>,
    onToggle: (ContentRating) -> Unit,
    onOpenProviderSettings: () -> Unit,
) {
    FilterGroup(title = stringResource(R.string.search_content_title)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            offered.forEach { rating ->
                val state = availability[rating] ?: RatingAvailability.Available
                ChoiceChip(
                    label = stringResource(rating.labelRes()),
                    selected = rating in selected && state == RatingAvailability.Available,
                    onClick = { onToggle(rating) },
                    enabled = state == RatingAvailability.Available,
                )
            }
        }
        offered.filter { availability[it] != RatingAvailability.Available && availability[it] != null }.forEach { rating ->
            val name = stringResource(rating.labelRes())
            val message = if (availability[rating] == RatingAvailability.NeedsKey) {
                stringResource(R.string.search_rating_needs_key, name)
            } else {
                stringResource(R.string.search_rating_disabled, name)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onOpenProviderSettings) { Text(stringResource(R.string.search_rating_set_up)) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FileTypeGroup(available: List<FileType>, selected: FileType?, onSelect: (FileType?) -> Unit) {
    FilterGroup(title = stringResource(R.string.search_file_type_title)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            ChoiceChip(stringResource(R.string.search_file_type_any), selected == null, { onSelect(null) })
            available.forEach { type ->
                ChoiceChip(stringResource(type.labelRes()), selected == type, { onSelect(type) })
            }
        }
    }
}

@Composable
internal fun ResetFiltersButton(enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touchTarget).testTag(SearchTags.ResetFilters),
    ) {
        Text(stringResource(R.string.search_reset_filters))
    }
}

internal val CardInnerGap = 2.dp
