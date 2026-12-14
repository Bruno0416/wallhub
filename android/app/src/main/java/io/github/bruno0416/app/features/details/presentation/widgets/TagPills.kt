package io.github.bruno0416.app.features.details.presentation.widgets

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenu
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenuItem
import io.github.bruno0416.app.shared.components.menu.MenuItemPosition
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import io.github.bruno0416.app.R
import io.github.bruno0416.app.shared.components.PillLabel
import io.github.bruno0416.app.shared.components.PillSurface
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.Tag
import io.github.bruno0416.app.features.details.presentation.state.DetailUiState
import io.github.bruno0416.app.features.details.presentation.state.MetadataState
import io.github.bruno0416.app.shared.components.SectionHeader

/**
 * Tags of the wallpaper as pills: progress while the detail loads, a retry when it failed. A tap
 * searches the tag in the wallpaper's provider (when it declares a tag search, by name or by id);
 * a long press opens the tag's options (search, hide). Both are also custom accessibility actions,
 * so the long press is never the only way to reach them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagsSection(state: DetailUiState, actions: DetailInfoActions) {
    SectionHeader(text = stringResource(R.string.details_tags))
    when (val metadata = state.metadata) {
        MetadataState.Loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.screenMargin))
        is MetadataState.Failed -> Row(
            modifier = Modifier.padding(horizontal = Dimens.screenMargin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.details_metadata_error),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = actions.onRetryMetadata, modifier = Modifier.testTag(DetailTags.Retry)) {
                Text(stringResource(R.string.common_retry))
            }
        }
        // The pills keep a 48 dp touch target, which already spaces the rows: no extra row gap.
        is MetadataState.Loaded -> FlowRow(
            modifier = Modifier.padding(horizontal = Dimens.screenMargin),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            val onOpenTag = actions.onOpenTag.takeIf { state.canSearchTags }
            val onHideTag = actions.onHideTag.takeIf { state.canHideTags }
            metadata.detail.tags.forEach { tag ->
                TagPill(
                    tag = tag,
                    onSearch = onOpenTag?.let { open -> { open(tag) } },
                    onHide = onHideTag?.let { hide -> { hide(tag) } },
                )
            }
        }
    }
}

/**
 * One tag: a fully rounded pill on a neutral tonal surface, no border, with a 48 dp touch target
 * around a smaller visible pill. Without actions it is a plain label, not a disabled control.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TagPill(tag: Tag, onSearch: (() -> Unit)?, onHide: (() -> Unit)?, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    val searchLabel = stringResource(R.string.details_tag_search, tag.name)
    val searchAction = stringResource(R.string.details_tag_search_action)
    val hideAction = stringResource(R.string.details_tag_hide_action)
    val optionsLabel = stringResource(R.string.details_tag_options)
    val interactive = onSearch != null || onHide != null
    val interactionSource = remember { MutableInteractionSource() }
    Box(modifier) {
        PillSurface(
            selected = false,
            modifier = Modifier.testTag(DetailTags.TagPrefix + tag.name),
            interaction = if (interactive) {
                Modifier
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClickLabel = onSearch?.let { searchLabel },
                        onLongClickLabel = onHide?.let { optionsLabel },
                        onLongClick = onHide?.let { { menu = true } },
                        onClick = { if (onSearch != null) onSearch() else menu = true },
                    )
                    .semantics {
                        customActions = buildList {
                            onSearch?.let { search -> add(CustomAccessibilityAction(searchAction) { search(); true }) }
                            onHide?.let { hide -> add(CustomAccessibilityAction(hideAction) { hide(); true }) }
                        }
                    }
            } else {
                Modifier
            },
        ) {
            PillLabel(tag.name)
        }
        ExpressiveMenu(expanded = menu, onDismissRequest = { menu = false }) {
            val count = listOfNotNull(onSearch, onHide).size
            onSearch?.let { search ->
                ExpressiveMenuItem(
                    text = stringResource(R.string.details_tag_search_menu),
                    leadingIcon = AppIcons.Search.filled,
                    position = MenuItemPosition.of(0, count),
                    onClick = {
                        menu = false
                        search()
                    },
                )
            }
            onHide?.let { hide ->
                ExpressiveMenuItem(
                    text = stringResource(R.string.details_tag_hide_menu),
                    leadingIcon = AppIcons.Hide.filled,
                    position = MenuItemPosition.of(count - 1, count),
                    onClick = {
                        menu = false
                        hide()
                    },
                )
            }
        }
    }
}
