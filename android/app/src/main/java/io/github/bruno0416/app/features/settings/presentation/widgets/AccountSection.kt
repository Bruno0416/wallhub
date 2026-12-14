package io.github.bruno0416.app.features.settings.presentation.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.OAuthState
import io.github.bruno0416.app.features.settings.presentation.state.AccountFailure
import io.github.bruno0416.app.features.settings.presentation.state.ProviderAccountUiState
import io.github.bruno0416.app.shared.components.ExpressiveListSection

/** User actions of the account section. */
data class AccountActions(
    val onConnect: () -> Unit,
    val onCancel: () -> Unit,
    val onAskDisconnect: () -> Unit,
    val onConfirmDisconnect: () -> Unit,
    val onDismissDisconnect: () -> Unit,
)

object AccountSectionTags {
    const val Status = "account-status"
    const val Connect = "account-connect"
    const val Cancel = "account-cancel"
    const val Disconnect = "account-disconnect"
    const val Failure = "account-failure"
}

/**
 * "<Provider> account": who is connected and the one action that applies (connect, cancel the
 * pending authorization, disconnect). Generic: no provider-specific code.
 */
@Composable
fun AccountSection(
    state: ProviderAccountUiState,
    providerName: String,
    actions: AccountActions,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        ExpressiveListSection(title = resources.getString(R.string.account_section_title, providerName)) {
            item(
                headline = when (state.state) {
                    OAuthState.Connected -> state.username?.let { resources.getString(R.string.account_connected_as, it) }
                        ?: resources.getString(R.string.account_connected)
                    OAuthState.Pending -> resources.getString(R.string.account_pending)
                    OAuthState.ReconnectRequired -> resources.getString(R.string.account_reconnect)
                    OAuthState.Disconnected -> resources.getString(R.string.account_disconnected)
                },
                supporting = when (state.state) {
                    OAuthState.Connected -> resources.getString(R.string.account_connected_body, providerName)
                    OAuthState.Pending -> resources.getString(R.string.account_pending_body)
                    OAuthState.ReconnectRequired -> resources.getString(R.string.account_reconnect_body, providerName)
                    OAuthState.Disconnected -> resources.getString(R.string.account_disconnected_body, providerName)
                },
                leadingIcon = when (state.state) {
                    OAuthState.Connected -> AppIcons.Success
                    OAuthState.Pending -> AppIcons.Clock
                    OAuthState.ReconnectRequired -> AppIcons.Warning
                    OAuthState.Disconnected -> AppIcons.Lock
                },
                modifier = Modifier.testTag(AccountSectionTags.Status),
            )
        }
        state.failure?.let { failure ->
            Text(
                text = stringResource(failure.messageRes()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag(AccountSectionTags.Failure),
            )
        }
        // Free content of a section starts on the surface edge, like its title (Dimens.sectionHeaderInset).
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            when (state.state) {
                OAuthState.Connected -> OutlinedButton(
                    onClick = actions.onAskDisconnect,
                    enabled = !state.working,
                    modifier = Modifier.testTag(AccountSectionTags.Disconnect),
                ) { Text(stringResource(R.string.account_disconnect)) }
                OAuthState.Pending -> {
                    TextButton(
                        onClick = actions.onCancel,
                        modifier = Modifier.testTag(AccountSectionTags.Cancel),
                    ) { Text(stringResource(R.string.common_cancel)) }
                    FilledTonalButton(onClick = actions.onConnect, enabled = !state.working) {
                        Text(stringResource(R.string.account_open_again))
                    }
                }
                OAuthState.Disconnected, OAuthState.ReconnectRequired -> FilledTonalButton(
                    onClick = actions.onConnect,
                    enabled = !state.working && !state.loading,
                    modifier = Modifier.testTag(AccountSectionTags.Connect),
                ) {
                    Icon(AppIcons.Lock.regular, contentDescription = null)
                    Text(
                        stringResource(R.string.account_connect),
                        modifier = Modifier.padding(start = Dimens.space8),
                    )
                }
            }
        }
    }
    if (state.confirmDisconnect) {
        AlertDialog(
            onDismissRequest = actions.onDismissDisconnect,
            title = { Text(stringResource(R.string.account_disconnect_title, providerName)) },
            text = { Text(stringResource(R.string.account_disconnect_body, providerName)) },
            confirmButton = {
                Button(
                    onClick = actions.onConfirmDisconnect,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text(stringResource(R.string.account_disconnect)) }
            },
            dismissButton = {
                TextButton(onClick = actions.onDismissDisconnect) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}

private fun AccountFailure.messageRes(): Int = when (this) {
    AccountFailure.NoBrowser -> R.string.account_failure_no_browser
    AccountFailure.Refused -> R.string.account_failure_refused
    AccountFailure.Connection -> R.string.account_failure_connection
    AccountFailure.Storage -> R.string.account_failure_storage
    AccountFailure.Other -> R.string.account_failure_other
}
