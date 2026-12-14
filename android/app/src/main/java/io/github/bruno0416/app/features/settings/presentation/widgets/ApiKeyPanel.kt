package io.github.bruno0416.app.features.settings.presentation.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.app.theme.TextFieldShape
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.Radii
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.features.settings.presentation.state.ApiKeyStage
import io.github.bruno0416.app.features.settings.presentation.state.DraftKey

const val ApiKeyFieldTag = "api-key-field"

/** Fixed placeholder for a stored key; carries no information about the real value. */
const val MaskedKey = "••••••••"

/** Callbacks of [ApiKeyPanel]. */
class ApiKeyActions(
    val onStartEditing: () -> Unit,
    val onDraftChange: (String) -> Unit,
    val onSubmit: () -> Unit,
    val onCancel: () -> Unit,
    val onAskRemove: () -> Unit,
    val onConfirmRemove: () -> Unit,
    val onCancelRemove: () -> Unit,
    val onOpenHelp: () -> Unit,
)

/**
 * API key section of a provider screen, covering all seven states of the key flow. The copy is
 * provider-agnostic: [purpose] (from the descriptor's auth mode and capabilities) picks the
 * explanation and [keySource] (host of the key help page) says where a key comes from. A stored
 * key is never readable again: only a fixed mask ([MaskedKey]) is shown.
 */
@Composable
fun ApiKeyPanel(
    stage: ApiKeyStage,
    draft: DraftKey,
    failure: ErrorKind?,
    providerName: String,
    keySource: String,
    actions: ApiKeyActions,
    modifier: Modifier = Modifier,
    purpose: KeyPurpose = KeyPurpose.UnlocksRatings,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
        Text(
            text = when (purpose) {
                KeyPurpose.UnlocksRatings -> stringResource(R.string.provider_key_intro)
                KeyPurpose.Optional -> stringResource(R.string.provider_key_optional_intro, providerName, keySource)
                KeyPurpose.Required -> stringResource(R.string.provider_key_required_intro, providerName, keySource)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (stage) {
            ApiKeyStage.NoKey -> {
                StatusCard(
                    AppIcons.Info.regular,
                    stringResource(
                        when (purpose) {
                            KeyPurpose.Required -> R.string.provider_key_required_none_title
                            else -> R.string.provider_key_none_title
                        },
                    ),
                    when (purpose) {
                        KeyPurpose.UnlocksRatings -> stringResource(R.string.provider_key_none_body)
                        KeyPurpose.Optional -> stringResource(R.string.provider_key_optional_none_body)
                        KeyPurpose.Required -> stringResource(R.string.provider_key_required_none_body, providerName)
                    },
                    StatusTone.Neutral,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                    Button(onClick = actions.onStartEditing, modifier = Modifier.heightIn(min = Dimens.touchTarget)) { Text(stringResource(R.string.provider_key_add)) }
                    TextButton(onClick = actions.onOpenHelp, modifier = Modifier.heightIn(min = Dimens.touchTarget)) {
                        Text(stringResource(R.string.provider_key_help))
                    }
                }
            }
            ApiKeyStage.Entering, ApiKeyStage.Validating, ApiKeyStage.Invalid, ApiKeyStage.ConnectionError -> {
                KeyEntry(stage, draft, failure, providerName, actions)
            }
            ApiKeyStage.Valid, ApiKeyStage.ConfirmRemove -> {
                StatusCard(
                    AppIcons.Success.regular,
                    stringResource(R.string.provider_key_valid_title),
                    stringResource(if (purpose == KeyPurpose.UnlocksRatings) R.string.provider_key_valid_body else R.string.provider_key_required_valid_body),
                    StatusTone.Success,
                )
                // The key itself is never readable again; only a fixed mask is shown.
                Text(
                    text = stringResource(R.string.provider_key_masked, MaskedKey),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                    FilledTonalButton(onClick = actions.onStartEditing) { Text(stringResource(R.string.provider_key_replace)) }
                    TextButton(onClick = actions.onAskRemove) { Text(stringResource(R.string.provider_key_remove)) }
                }
            }
        }
    }
    if (stage == ApiKeyStage.ConfirmRemove) {
        AlertDialog(
            onDismissRequest = actions.onCancelRemove,
            icon = { Icon(AppIcons.Delete.regular, contentDescription = null) },
            iconContentColor = MaterialTheme.colorScheme.error,
            title = { Text(stringResource(R.string.provider_key_remove_title)) },
            text = { Text(stringResource(R.string.provider_key_remove_body)) },
            confirmButton = {
                Button(
                    onClick = actions.onConfirmRemove,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                ) { Text(stringResource(R.string.provider_key_remove)) }
            },
            dismissButton = { TextButton(onClick = actions.onCancelRemove) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

@Composable
private fun KeyEntry(
    stage: ApiKeyStage,
    draft: DraftKey,
    failure: ErrorKind?,
    providerName: String,
    actions: ApiKeyActions,
) {
    val validating = stage == ApiKeyStage.Validating
    val submit = { if (draft.value.isNotBlank()) actions.onSubmit() }
    OutlinedTextField(
        shape = TextFieldShape,
        value = draft.value,
        onValueChange = actions.onDraftChange,
        modifier = Modifier.fillMaxWidth().testTag(ApiKeyFieldTag),
        label = { Text(stringResource(R.string.provider_key_label)) },
        singleLine = true,
        enabled = !validating,
        isError = stage == ApiKeyStage.Invalid,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        supportingText = if (stage == ApiKeyStage.Invalid) {
            { Text(stringResource(R.string.provider_key_invalid_body)) }
        } else {
            null
        },
    )
    if (stage == ApiKeyStage.ConnectionError) {
        val offline = failure == ErrorKind.Offline || failure == ErrorKind.Timeout || failure == ErrorKind.ConnectionFailure
        StatusCard(
            AppIcons.Offline.regular,
            stringResource(R.string.provider_key_connection_title),
            if (offline) stringResource(R.string.provider_key_connection_body, providerName) else stringResource(R.string.provider_key_error_body),
            StatusTone.Error,
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        Button(onClick = submit, enabled = draft.value.isNotBlank() && !validating) {
            if (validating) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Text(stringResource(R.string.provider_key_checking), modifier = Modifier.padding(start = Dimens.space8))
            } else {
                Text(stringResource(if (stage == ApiKeyStage.ConnectionError) R.string.common_retry else R.string.provider_key_save))
            }
        }
        TextButton(onClick = actions.onCancel) { Text(stringResource(R.string.common_cancel)) }
    }
}

private enum class StatusTone { Neutral, Success, Error }

@Composable
private fun StatusCard(icon: ImageVector, title: String, body: String, tone: StatusTone) {
    val container: Color
    val content: Color
    when (tone) {
        StatusTone.Neutral -> { container = MaterialTheme.colorScheme.surfaceContainerHigh; content = MaterialTheme.colorScheme.onSurface }
        StatusTone.Success -> { container = AppTheme.colors.successContainer; content = AppTheme.colors.onSuccessContainer }
        StatusTone.Error -> { container = MaterialTheme.colorScheme.errorContainer; content = MaterialTheme.colorScheme.onErrorContainer }
    }
    Surface(shape = RoundedCornerShape(Radii.xl), color = container, contentColor = content, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(Dimens.space16), horizontalArrangement = Arrangement.spacedBy(Dimens.space12)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(Dimens.icon))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(body, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
