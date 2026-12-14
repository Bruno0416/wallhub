package io.github.bruno0416.app.features.hiddentags.presentation.widgets

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.GroupPosition
import io.github.bruno0416.app.core.model.HiddenTag
import io.github.bruno0416.app.core.hiddentags.HIDDEN_TAGS_MAX
import io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagsUiState
import io.github.bruno0416.app.shared.components.EmptyState
import io.github.bruno0416.app.shared.components.ExpressiveListSection
import io.github.bruno0416.app.shared.components.ListSectionTitle
import io.github.bruno0416.app.shared.components.SwitchSpec
import io.github.bruno0416.motion.MotionRole
import io.github.bruno0416.motion.rememberItemMotion

object HiddenTagsListTags {
    const val List = "hidden_tags_list"
    const val MasterSwitch = "hidden_tags_master_switch"
    const val Empty = "hidden_tags_empty"
    const val FullNote = "hidden_tags_full_note"
    const val Privacy = "hidden_tags_privacy"
}

/** What the hidden-tags list can ask for. */
class HiddenTagsListActions(
    val onMasterSwitch: (Boolean) -> Unit,
    val onEdit: (HiddenTag) -> Unit,
    val onToggle: (HiddenTag, Boolean) -> Unit,
    val onDelete: (HiddenTag) -> Unit,
)

/**
 * The loaded screen: master switch, the tags (or the empty explanation with examples) and the
 * privacy note. [contentPadding] carries the scaffold insets plus room for the floating button.
 */
@Composable
fun HiddenTagsList(
    state: HiddenTagsUiState,
    actions: HiddenTagsListActions,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val masterTitle = stringResource(R.string.hidden_tags_master_title)
    val masterBody = stringResource(if (state.enabled) R.string.hidden_tags_master_on else R.string.hidden_tags_master_off)
    // Added and removed tags fade (Enter/Exit roles); the rows and notes below them reflow with
    // the Spatial role instead of jumping.
    val itemMotion = rememberItemMotion(MotionRole.Spatial)
    LazyColumn(
        contentPadding = contentPadding,
        modifier = modifier.fillMaxSize().padding(horizontal = Dimens.screenMargin).testTag(HiddenTagsListTags.List),
    ) {
        item(key = "master") {
            ExpressiveListSection(title = null, modifier = Modifier.padding(top = Dimens.space8)) {
                item(
                    headline = masterTitle,
                    supporting = masterBody,
                    leadingIcon = AppIcons.Hide,
                    switch = SwitchSpec(state.enabled, actions.onMasterSwitch),
                    modifier = Modifier.testTag(HiddenTagsListTags.MasterSwitch),
                )
            }
        }
        if (state.tags.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = AppIcons.Tag,
                    title = stringResource(R.string.hidden_tags_empty_title),
                    scrollable = false,
                    body = stringResource(R.string.hidden_tags_empty_body),
                    modifier = Modifier.testTag(HiddenTagsListTags.Empty),
                )
            }
        } else {
            item(key = "title") {
                ListSectionTitle(stringResource(R.string.hidden_tags_list_title, state.tags.size, HIDDEN_TAGS_MAX))
            }
            if (state.isFull) {
                item(key = "full") {
                    Text(
                        text = stringResource(R.string.hidden_tags_error_full, HIDDEN_TAGS_MAX),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .animateItem(itemMotion.fadeIn, itemMotion.placement, itemMotion.fadeOut)
                            .fillMaxWidth()
                            .padding(bottom = Dimens.space8)
                            .testTag(HiddenTagsListTags.FullNote),
                    )
                }
            }
            itemsIndexed(state.tags, key = { _, tag -> tag.id }) { index, tag ->
                val last = index == state.tags.lastIndex
                HiddenTagRow(
                    tag = tag,
                    scopeLabel = hiddenTagScopeLabel(tag.providerId, state),
                    position = GroupPosition.of(index, state.tags.size),
                    onEdit = { actions.onEdit(tag) },
                    onToggle = { actions.onToggle(tag, it) },
                    onDelete = { actions.onDelete(tag) },
                    modifier = Modifier
                        .animateItem(itemMotion.fadeIn, itemMotion.placement, itemMotion.fadeOut)
                        .padding(bottom = if (last) Dimens.space8 else Dimens.groupItemGap),
                )
            }
            item(key = "rules") {
                Text(
                    text = stringResource(R.string.hidden_tags_rules_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .animateItem(itemMotion.fadeIn, itemMotion.placement, itemMotion.fadeOut)
                        .fillMaxWidth(),
                )
            }
        }
        item(key = "privacy") {
            val native = state.scopes.filter { it.native }.joinToString(", ") { it.name }
            val local = state.scopes.filterNot { it.native }.joinToString(", ") { it.name }
            ExpressiveListSection(
                title = stringResource(R.string.hidden_tags_privacy_title),
                modifier = Modifier
                    .animateItem(itemMotion.fadeIn, itemMotion.placement, itemMotion.fadeOut)
                    .testTag(HiddenTagsListTags.Privacy),
            ) {
                item(
                    headline = resources.getString(R.string.hidden_tags_privacy_device_title),
                    supporting = resources.getString(R.string.hidden_tags_privacy_device_body),
                    leadingIcon = AppIcons.Privacy,
                )
                if (native.isNotEmpty()) {
                    item(
                        headline = resources.getString(R.string.hidden_tags_privacy_native_title, native),
                        supporting = resources.getString(R.string.hidden_tags_privacy_native_body, native),
                        leadingIcon = AppIcons.Search,
                    )
                }
                if (local.isNotEmpty()) {
                    item(
                        headline = resources.getString(R.string.hidden_tags_privacy_local_title, local),
                        supporting = resources.getString(R.string.hidden_tags_privacy_local_body, local),
                        leadingIcon = AppIcons.Lock,
                    )
                }
            }
            Spacer(Modifier.height(Dimens.space8))
        }
    }
}
