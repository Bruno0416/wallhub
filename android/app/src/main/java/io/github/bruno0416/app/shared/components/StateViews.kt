package io.github.bruno0416.app.shared.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.FullShape
import io.github.bruno0416.app.core.model.ThemeMode

/** User-facing category of a failed load; decides the icon and the default copy. */
enum class ErrorUiKind(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
) {
    Offline(R.string.common_error_offline_title, R.string.common_error_offline_body),
    RateLimited(R.string.common_error_rate_limited_title, R.string.common_error_rate_limited_body),
    AuthRequired(R.string.common_error_auth_required_title, R.string.common_error_auth_required_body),
    Generic(R.string.common_error_generic_title, R.string.common_error_generic_body),
    NotFound(R.string.common_error_not_found_title, R.string.common_error_not_found_body),
}

internal fun ErrorUiKind.icon(): ImageVector = when (this) {
    ErrorUiKind.Offline -> AppIcons.Offline.regular
    ErrorUiKind.RateLimited -> AppIcons.Clock.regular
    ErrorUiKind.AuthRequired -> AppIcons.Lock.regular
    ErrorUiKind.Generic -> AppIcons.Error.regular
    ErrorUiKind.NotFound -> AppIcons.Search.regular
}

/** Centered illustration-free message: tonal icon, title, body and an optional action. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.space32, vertical = Dimens.space24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(shape = FullShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(Dimens.space64)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(Dimens.iconState),
                )
            }
        }
        Spacer(Modifier.height(Dimens.space16))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        if (body != null) {
            Spacer(Modifier.height(Dimens.space8))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (action != null) {
            Spacer(Modifier.height(Dimens.space24))
            action()
        }
    }
}

/**
 * Error with the default copy for its [kind]. [onRetry] shows the Retry button (pass null when
 * retrying cannot help, for example [ErrorUiKind.AuthRequired]); [action] adds a different
 * action below, such as "Open provider settings". [title] and [message] override the defaults.
 */
@Composable
fun ErrorState(
    kind: ErrorUiKind,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    title: String? = null,
    message: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    EmptyState(
        icon = kind.icon(),
        title = title ?: stringResource(kind.titleRes),
        body = message ?: stringResource(kind.bodyRes),
        modifier = modifier,
        action = if (onRetry == null && action == null) {
            null
        } else {
            {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                    if (onRetry != null) {
                        Button(onClick = onRetry) { Text(stringResource(R.string.common_retry)) }
                    }
                    action?.invoke()
                }
            }
        },
    )
}

@Preview(name = "States light", showBackground = true)
@Composable
private fun StatesPreviewLight() = StatesPreview(ThemeMode.Light)

@Preview(name = "States dark", showBackground = true)
@Composable
private fun StatesPreviewDark() = StatesPreview(ThemeMode.Dark)

@Composable
private fun StatesPreview(mode: ThemeMode) {
    AppTheme(themeMode = mode) {
        Surface {
            Column {
                EmptyState(icon = AppIcons.Library.regular, title = "No favourites yet", body = "Tap the heart on a wallpaper to keep it here.")
                ErrorState(kind = ErrorUiKind.Offline, onRetry = {})
            }
        }
    }
}
