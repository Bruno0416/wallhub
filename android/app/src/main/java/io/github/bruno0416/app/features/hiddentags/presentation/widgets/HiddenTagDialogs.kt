package io.github.bruno0416.app.features.hiddentags.presentation.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.hiddentags.HIDDEN_TAG_MAX_CHARS
import io.github.bruno0416.app.core.hiddentags.normalizeTag
import io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagEditor
import io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagScope
import io.github.bruno0416.app.shared.components.ExpressiveDropdown

object HiddenTagDialogTags {
    const val NameField = "hidden_tag_name_field"
    const val Scope = "hidden_tag_scope"
    const val Save = "hidden_tag_save"
    const val ConfirmClear = "hidden_tags_clear_confirm"
}

/** One choice of the scope dropdown; [providerId] null means every provider. */
data class ScopeOption(val providerId: ProviderId?)

/** What the hidden-tag editor can ask for. */
class HiddenTagEditorActions(
    val onName: (String) -> Unit,
    val onScope: (ProviderId?) -> Unit,
    val onSave: () -> Unit,
    val onDismiss: () -> Unit,
)

/**
 * Add or edit a hidden tag: free text (several words allowed, exact match) validated while typing,
 * and its scope (every provider or one provider that can exclude tags). Errors such as "Already
 * hidden" appear under the field.
 */
@Composable
fun HiddenTagEditorDialog(
    editor: HiddenTagEditor,
    scopes: List<HiddenTagScope>,
    scopeLabel: @Composable (ProviderId?) -> String,
    actions: HiddenTagEditorActions,
) {
    // An entry scoped to a provider that is no longer offered keeps its scope selectable.
    val options = buildList {
        add(ScopeOption(null))
        scopes.forEach { add(ScopeOption(it.providerId)) }
        editor.providerId?.takeIf { id -> scopes.none { it.providerId == id } }?.let { add(ScopeOption(it)) }
    }
    val error = editor.visibleError
    val errorText = error?.let { hiddenTagErrorText(it) }
    AlertDialog(
        onDismissRequest = actions.onDismiss,
        title = { Text(stringResource(if (editor.isNew) R.string.hidden_tags_add_title else R.string.hidden_tags_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
                OutlinedTextField(
                    value = editor.name,
                    onValueChange = actions.onName,
                    singleLine = true,
                    isError = error != null,
                    label = { Text(stringResource(R.string.hidden_tags_field_label)) },
                    supportingText = {
                        Text(errorText ?: stringResource(R.string.hidden_tags_field_hint, HIDDEN_TAG_MAX_CHARS))
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (editor.canSave) actions.onSave() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(HiddenTagDialogTags.NameField)
                        .semantics { if (errorText != null) error(errorText) },
                )
                ExpressiveDropdown(
                    options = options,
                    selected = ScopeOption(editor.providerId),
                    onSelect = { actions.onScope(it.providerId) },
                    label = { scopeLabel(it.providerId) },
                    fieldLabel = stringResource(R.string.hidden_tags_scope_field),
                    supportingText = stringResource(
                        if (editor.providerId == null) R.string.hidden_tags_scope_all_hint else R.string.hidden_tags_scope_one_hint,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag(HiddenTagDialogTags.Scope),
                )
                val preview = normalizeTag(editor.name)
                if (error == null && preview.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.hidden_tags_match_preview, preview),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            FilledTonalButton(
                onClick = actions.onSave,
                enabled = editor.canSave,
                modifier = Modifier.testTag(HiddenTagDialogTags.Save),
            ) { Text(stringResource(R.string.hidden_tags_save)) }
        },
        dismissButton = { TextButton(onClick = actions.onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

/** Asks before removing every hidden tag; there is no undo for this. */
@Composable
fun ClearHiddenTagsDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Delete.regular, contentDescription = null) },
        iconContentColor = MaterialTheme.colorScheme.error,
        title = { Text(stringResource(R.string.hidden_tags_clear_title)) },
        text = { Text(pluralStringResource(R.plurals.hidden_tags_clear_body, count, count)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier.testTag(HiddenTagDialogTags.ConfirmClear),
            ) { Text(stringResource(R.string.hidden_tags_clear_all)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}
