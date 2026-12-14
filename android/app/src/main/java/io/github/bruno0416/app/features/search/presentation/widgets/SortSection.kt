package io.github.bruno0416.app.features.search.presentation.widgets

import io.github.bruno0416.app.shared.components.ActionPill
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.bruno0416.app.shared.components.AppModalBottomSheet
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TimeRange
import io.github.bruno0416.app.shared.components.SectionHeader
import io.github.bruno0416.app.shared.components.SheetHeader
import io.github.bruno0416.app.shared.components.fullWidthButton
import io.github.bruno0416.motion.ExpandCollapse
import io.github.bruno0416.motion.MotionRole
import kotlinx.coroutines.launch

/** Order of the sort rows (Figma); sorts the provider declares but this list lacks go last. */
private val SortDisplayOrder = listOf(
    SortKey.Relevance,
    SortKey.DateAdded,
    SortKey.Views,
    SortKey.Favorites,
    SortKey.Toplist,
    SortKey.Random,
)

/** "Sort by" row: one dropdown-style chip that opens the sort sheet. */
@Composable
fun SortSection(
    sort: SortKey,
    timeRange: TimeRange?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(sort.labelRes()) +
        (timeRange?.let { " · " + stringResource(it.labelRes()) }.orEmpty())
    val description = stringResource(R.string.search_sort_cd, label)
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(text = stringResource(R.string.search_sort_title))
        ActionPill(
            label = label,
            onClick = onOpen,
            selected = true,
            leadingIcon = AppIcons.Sort.regular,
            trailingIcon = AppIcons.ChevronDown.regular,
            modifier = Modifier
                .padding(horizontal = Dimens.screenMargin)
                .testTag(SearchTags.SortChip)
                .semantics { contentDescription = description },
        )
    }
}

/**
 * Modal sheet with the provider's sorts as a radio list and, for Toplist, the period chips.
 * Nothing changes until Done; dismissing the sheet discards the pending choice.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SortSheet(
    sorts: List<SortKey>,
    timeRanges: List<TimeRange>,
    initialSort: SortKey,
    initialRange: TimeRange?,
    onDone: (SortKey, TimeRange?) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var sort by remember { mutableStateOf(initialSort) }
    var range by remember { mutableStateOf(initialRange ?: timeRanges.firstOrNull()) }
    AppModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, modifier = Modifier.testTag(SearchTags.SortSheet)) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            SheetHeader(title = stringResource(R.string.search_sort_title), showDragHandle = false)
            Column(
                modifier = Modifier.padding(horizontal = Dimens.screenMargin).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(Dimens.groupItemGap),
            ) {
                sorts.sortedBy { SortDisplayOrder.indexOf(it).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }.forEach { option ->
                    SortRow(option = option, selected = option == sort, onSelect = { sort = option })
                }
            }
            ExpandCollapse(visible = sort == SortKey.Toplist && timeRanges.isNotEmpty(), role = MotionRole.Spatial) {
                Column {
                    SectionHeader(text = stringResource(R.string.search_toplist_period))
                    FlowRow(
                        modifier = Modifier.padding(horizontal = Dimens.screenMargin),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
                    ) {
                        timeRanges.forEach { option ->
                            ChoiceChip(
                                label = stringResource(option.labelRes()),
                                selected = option == range,
                                onClick = { range = option },
                            )
                        }
                    }
                }
            }
            Button(
                onClick = {
                    val chosen = sort
                    val period = range.takeIf { chosen == SortKey.Toplist }
                    scope.launch { sheetState.hide() }.invokeOnCompletion { onDone(chosen, period) }
                },
                modifier = Modifier
                    .padding(Dimens.screenMargin)
                    .fillMaxWidth()
                    .heightIn(min = Dimens.buttonHeight)
                    .testTag(SearchTags.SortDone),
            ) {
                Text(stringResource(R.string.common_done))
            }
        }
    }
}

@Composable
private fun SortRow(option: SortKey, selected: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (selected) colors.secondaryContainer else colors.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.listItemMinHeight)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
                .padding(horizontal = Dimens.space16),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(Dimens.space40).background(colors.secondaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(option.icon(), contentDescription = null, tint = colors.onSecondaryContainer, modifier = Modifier.size(Dimens.icon))
            }
            Text(
                text = stringResource(option.labelRes()),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurface,
                modifier = Modifier.weight(1f).padding(horizontal = Dimens.space16),
            )
            RadioButton(selected = selected, onClick = null)
        }
    }
}
