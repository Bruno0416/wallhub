package io.github.bruno0416.app.features.hiddentags.presentation.widgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.GroupPosition
import io.github.bruno0416.app.core.model.HiddenTag

object HiddenTagRowTags {
    const val Row = "hidden_tag_row"
    const val Toggle = "hidden_tag_toggle"
    const val Delete = "hidden_tag_delete"
}

/**
 * One hidden tag in the grouped list (same surface, shape and insets as the shared grouped rows).
 * Three separate targets so TalkBack reads each one: the text area edits the tag, the switch turns
 * it on or off without deleting it, and the delete button removes it (with Undo). The shared
 * grouped row offers a single trailing action, so this row is feature-local.
 */
@Composable
fun HiddenTagRow(
    tag: HiddenTag,
    scopeLabel: String,
    position: GroupPosition,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val toggleDescription = stringResource(R.string.hidden_tags_toggle_cd, tag.name)
    val toggleState = stringResource(if (tag.enabled) R.string.hidden_tags_state_active else R.string.hidden_tags_state_paused)
    Surface(
        shape = position.shape,
        color = colors.surfaceContainer,
        modifier = modifier.fillMaxWidth().heightIn(min = Dimens.listItemMinHeight).testTag(HiddenTagRowTags.Row),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = Dimens.space8)) {
            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = Dimens.listItemMinHeight)
                    .clickable(
                        onClickLabel = stringResource(R.string.hidden_tags_edit_action),
                        role = Role.Button,
                        onClick = onEdit,
                    )
                    .padding(start = Dimens.space16, end = Dimens.space8, top = Dimens.space12, bottom = Dimens.space12),
            ) {
                Text(
                    text = tag.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (tag.enabled) colors.onSurface else colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (tag.enabled) scopeLabel else stringResource(R.string.hidden_tags_scope_paused, scopeLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            Switch(
                checked = tag.enabled,
                onCheckedChange = onToggle,
                modifier = Modifier
                    .testTag(HiddenTagRowTags.Toggle)
                    .semantics {
                        contentDescription = toggleDescription
                        stateDescription = toggleState
                    },
            )
            IconButton(onClick = onDelete, modifier = Modifier.testTag(HiddenTagRowTags.Delete)) {
                Icon(AppIcons.Delete.regular, contentDescription = stringResource(R.string.hidden_tags_delete_cd, tag.name))
            }
        }
    }
}
