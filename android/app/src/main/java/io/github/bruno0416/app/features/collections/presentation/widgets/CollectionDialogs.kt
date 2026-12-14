package io.github.bruno0416.app.features.collections.presentation.widgets

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.testTag
import io.github.bruno0416.app.app.theme.TextFieldShape
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.features.collections.presentation.state.NameError
import io.github.bruno0416.app.features.collections.presentation.state.NameForm

const val NameFieldTag = "collection-name-field"

/** Supporting text under a name field: the engine's verdict, or the length hint. */
@Composable
fun nameSupportingText(error: NameError?): String = when (error) {
    NameError.Invalid -> stringResource(R.string.collections_name_invalid)
    NameError.AlreadyExists -> stringResource(R.string.collections_name_exists)
    NameError.Failed -> stringResource(R.string.collections_name_failed)
    null -> stringResource(R.string.collections_name_hint)
}

/** Name field shared by the dialog and the inline form of the add-to-collection sheet. */
@Composable
fun CollectionNameField(
    form: NameForm,
    onTextChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    requestFocus: Boolean = true,
) {
    val focus = remember { FocusRequester() }
    if (requestFocus) LaunchedEffect(Unit) { focus.requestFocus() }
    OutlinedTextField(
        shape = TextFieldShape,
        value = form.text,
        onValueChange = onTextChange,
        modifier = modifier.focusRequester(focus).testTag(NameFieldTag),
        label = { Text(stringResource(R.string.collections_name_label)) },
        singleLine = true,
        isError = form.error != null,
        supportingText = {
            Text(nameSupportingText(form.error))
        },
        trailingIcon = if (form.text.isNotEmpty()) {
            {
                IconButton(onClick = { onTextChange("") }) {
                    Icon(AppIcons.Close.regular, contentDescription = stringResource(R.string.common_clear), modifier = Modifier.size(Dimens.icon))
                }
            }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
    )
}

/** Create (New collection) or rename dialog with inline validation from the engine. */
@Composable
fun CollectionNameDialog(
    form: NameForm,
    onTextChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (form.isRename) R.string.collections_rename_title else R.string.collections_new_title))
        },
        text = { CollectionNameField(form, onTextChange, onConfirm) },
        confirmButton = {
            Button(onClick = onConfirm, enabled = form.canSubmit) {
                Text(stringResource(if (form.isRename) R.string.collections_rename_confirm else R.string.collections_create_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

/** Destructive confirmation: only the collection goes, its wallpapers stay in the library. */
@Composable
fun DeleteCollectionDialog(
    name: String,
    itemCount: Int?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Delete.regular, contentDescription = null) },
        iconContentColor = MaterialTheme.colorScheme.error,
        title = { Text(stringResource(R.string.collections_delete_title, name)) },
        text = {
            Text(
                if (itemCount != null) {
                    pluralStringResource(R.plurals.collections_delete_body, itemCount, itemCount)
                } else {
                    stringResource(R.string.collections_delete_body_unknown)
                },
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) { Text(stringResource(R.string.common_delete)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}
