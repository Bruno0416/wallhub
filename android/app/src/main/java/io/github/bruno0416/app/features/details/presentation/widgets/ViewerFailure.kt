package io.github.bruno0416.app.features.details.presentation.widgets

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.features.details.domain.DownloadAccess
import io.github.bruno0416.app.shared.components.EmptyState
import io.github.bruno0416.app.shared.components.ErrorState
import io.github.bruno0416.app.shared.components.ErrorUiKind

/** Why the viewer's picture could not be shown, which decides whether a retry is offered. */
enum class ViewerFailure {
    /** A load that may work later (network, cache): the generic error with Retry. */
    Retryable,

    /**
     * The wallpaper's provider is no longer offered (retired): its images are never fetched again,
     * so a retry could never succeed. A calm explanation, without Retry; the page link stays in the
     * toolbar.
     */
    ProviderUnavailable,
}

/** The failure to show for a picture that did not load, from the provider's [access]. */
fun viewerFailureOf(access: DownloadAccess): ViewerFailure =
    if (access == DownloadAccess.Unavailable) ViewerFailure.ProviderUnavailable else ViewerFailure.Retryable

/** Body of the viewer's failure card for [failure]; [onRetry] is offered only when it can help. */
@Composable
fun ViewerFailureState(
    failure: ViewerFailure,
    providerName: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (failure) {
        ViewerFailure.Retryable -> ErrorState(
            kind = ErrorUiKind.Generic,
            title = stringResource(R.string.details_image_error),
            onRetry = onRetry,
            modifier = modifier,
            // Vertical drags belong to the viewer (swipe up for details), not to the card.
            scrollable = false,
        )
        ViewerFailure.ProviderUnavailable -> EmptyState(
            icon = AppIcons.Image,
            title = stringResource(R.string.details_image_unavailable_title),
            body = stringResource(R.string.details_image_unavailable_body, providerName, stringResource(R.string.app_name)),
            modifier = modifier,
            scrollable = false,
        )
    }
}
