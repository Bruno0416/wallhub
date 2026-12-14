package io.github.bruno0416.app.features.explore.presentation.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.features.explore.presentation.state.toUiKind
import io.github.bruno0416.app.shared.components.AppLoadingIndicator
import io.github.bruno0416.app.shared.components.EmptyState
import io.github.bruno0416.app.shared.components.ErrorUiKind
import io.github.bruno0416.app.shared.components.StateArt
import io.github.bruno0416.app.shared.components.StateArtwork
import io.github.bruno0416.fluent.icons.IconPair
import kotlinx.coroutines.delay

/** Seconds left of a provider rate-limit hint, counting down once a second. 0 = may retry. */
@Composable
fun rememberRetryCountdown(retryAfterMs: Long?): Int {
    var seconds by remember(retryAfterMs) {
        mutableIntStateOf(if (retryAfterMs == null) 0 else ((retryAfterMs + 999) / 1000).toInt())
    }
    LaunchedEffect(retryAfterMs) {
        while (seconds > 0) {
            delay(1000)
            seconds -= 1
        }
    }
    return seconds
}

/**
 * Full-height message of Explore (offline, error, rate limited, empty): headline, body and one
 * tonal action. Errors match the Figma offline frame (no illustration); an empty result passes
 * [icon] to show it on its expressive shape ([StateArtwork]), like the other empty states.
 * Scrolls when it does not fit (small screens, large text).
 */
@Composable
fun ExploreMessage(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    actionEnabled: Boolean = true,
    icon: IconPair? = null,
    art: StateArt = StateArt.NoResults,
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.space40, vertical = Dimens.space24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                StateArtwork(icon = icon, art = art)
                Spacer(Modifier.height(Dimens.space24))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(Dimens.space12))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Dimens.space16))
            FilledTonalButton(onClick = onAction, enabled = actionEnabled) { Text(actionLabel) }
        }
    }
}

/**
 * Full-screen state for a failed first load. Credential errors (a missing or rejected key) point to
 * the provider settings instead of offering a retry that cannot help; an exhausted daily quota says
 * when it resets.
 *
 * @param onOpenProviderSettings opens the provider's settings; null hides that action.
 */
@Composable
fun ExploreLoadError(
    error: PagingStatus.Error,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenProviderSettings: (() -> Unit)? = null,
) {
    val kind = error.kind.toUiKind()
    val credential = error.kind == ErrorKind.InvalidApiKey || error.kind == ErrorKind.AuthenticationRequired
    if (credential && onOpenProviderSettings != null) {
        ExploreMessage(
            title = stringResource(
                if (error.kind == ErrorKind.InvalidApiKey) R.string.explore_invalid_key_title else R.string.explore_key_required_title,
            ),
            body = stringResource(
                if (error.kind == ErrorKind.InvalidApiKey) R.string.explore_invalid_key_body else R.string.explore_auth_required_body,
            ),
            actionLabel = stringResource(R.string.explore_open_provider_settings),
            onAction = onOpenProviderSettings,
            modifier = modifier,
        )
        return
    }
    val title = stringResource(
        when {
            error.kind == ErrorKind.QuotaExhausted -> R.string.explore_quota_title
            kind == ErrorUiKind.Offline -> R.string.explore_offline_title
            kind == ErrorUiKind.RateLimited -> R.string.explore_rate_limited_title
            else -> R.string.explore_error_title
        },
    )
    val body = stringResource(
        when {
            error.kind == ErrorKind.QuotaExhausted -> R.string.error_quota_exhausted
            kind == ErrorUiKind.Offline -> R.string.explore_offline_body
            kind == ErrorUiKind.RateLimited -> R.string.explore_rate_limited_body
            else -> kind.bodyRes
        },
    )
    val countdown = rememberRetryCountdown(if (error.kind == ErrorKind.RateLimited) error.retryAfterMs else null)
    ExploreMessage(
        title = title,
        body = body,
        actionLabel = if (countdown > 0) stringResource(R.string.explore_try_again_in, countdown) else stringResource(R.string.explore_try_again),
        onAction = onRetry,
        actionEnabled = countdown == 0,
        modifier = modifier,
    )
}

/**
 * The provider needs the user's personal API key ([account]: a connected account) before it can
 * show anything: a short explanation and a button to that provider's settings. No request is sent
 * while this shows.
 */
@Composable
fun ApiKeySetupState(
    providerName: String,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    account: Boolean = false,
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        EmptyState(
            icon = AppIcons.ApiKey,
            title = stringResource(if (account) R.string.explore_account_required_title else R.string.explore_key_required_title),
            body = stringResource(
                if (account) R.string.explore_account_required_body else R.string.explore_key_required_body,
                providerName,
            ),
            action = {
                FilledTonalButton(onClick = onOpenSettings) {
                    Text(stringResource(R.string.explore_setup_provider, providerName))
                }
            },
        )
    }
}

/** Test tags of the feed footer. */
object ExploreFooterTags {
    const val EndNote = "explore-footer-end-note"
    const val Scanning = "explore-footer-scanning"
    const val Paused = "explore-footer-paused"
}

/**
 * Ways out of a paused refinement besides scanning on, offered while nothing is on screen. Each is
 * null when it does not apply (e.g. [onRelaxFit] without "Fits my screen").
 */
data class RefinementPausedActions(
    val onRelaxFit: (() -> Unit)? = null,
    val onResetFilters: (() -> Unit)? = null,
)

/** Says why the first wallpapers take longer: more pages are being checked automatically. */
@Composable
fun ScanningNote(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.explore_scanning),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.space24, vertical = Dimens.space12)
            .testTag(ExploreFooterTags.Scanning),
    )
}

/** End of the grid: next-page progress, an inline retry, or the end-of-results note. */
@Composable
fun ExploreFooter(
    paging: PagingStatus,
    hasItems: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onShuffle: (() -> Unit)? = null,
    onScanMore: () -> Unit = {},
    singleItem: Boolean = false,
    pausedActions: RefinementPausedActions = RefinementPausedActions(),
) {
    when {
        paging == PagingStatus.RefinementPaused -> Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = Dimens.space24, horizontal = Dimens.space24)
                .testTag(ExploreFooterTags.Paused),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.explore_refinement_paused),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Dimens.space8))
            Text(
                text = stringResource(R.string.explore_refinement_paused_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Dimens.space12))
            FilledTonalButton(onClick = onScanMore) { Text(stringResource(R.string.explore_scan_more)) }
            if (!hasItems) {
                pausedActions.onRelaxFit?.let { relax ->
                    TextButton(onClick = relax) { Text(stringResource(R.string.explore_relax_fit)) }
                }
                pausedActions.onResetFilters?.let { reset ->
                    TextButton(onClick = reset) { Text(stringResource(R.string.explore_empty_action)) }
                }
            }
        }

        paging == PagingStatus.Scanning -> Column(
            modifier = modifier.fillMaxWidth().padding(vertical = Dimens.space16),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppLoadingIndicator()
            ScanningNote()
        }

        paging == PagingStatus.LoadingMore -> Box(
            modifier = modifier.fillMaxWidth().padding(vertical = Dimens.space16),
            contentAlignment = Alignment.Center,
        ) { AppLoadingIndicator() }

        paging is PagingStatus.Error && !paging.initial -> {
            val countdown = rememberRetryCountdown(if (paging.kind == ErrorKind.RateLimited) paging.retryAfterMs else null)
            Column(
                modifier = modifier.fillMaxWidth().padding(vertical = Dimens.space16),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.explore_load_more_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onRetry, enabled = countdown == 0) {
                    Text(
                        if (countdown > 0) stringResource(R.string.explore_try_again_in, countdown) else stringResource(R.string.explore_try_again),
                    )
                }
            }
        }

        paging == PagingStatus.PageCapReached -> Box(
            modifier = modifier.fillMaxWidth().padding(vertical = Dimens.space24, horizontal = Dimens.space24),
            contentAlignment = Alignment.Center,
        ) {
            // Not "end of results": more exist beyond what the provider's plan serves.
            Text(
                text = stringResource(R.string.explore_page_cap_reached),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        paging == PagingStatus.EndReached && hasItems && onShuffle != null -> Box(
            modifier = modifier.fillMaxWidth().padding(vertical = Dimens.space16),
            contentAlignment = Alignment.Center,
        ) {
            FilledTonalButton(onClick = onShuffle) {
                Icon(AppIcons.Random.regular, contentDescription = null, modifier = Modifier.size(Dimens.iconSmall))
                // One wallpaper at a time: "Another one"; a batch: "Shuffle again".
                Text(
                    stringResource(if (singleItem) R.string.explore_shuffle_another else R.string.explore_shuffle_again),
                    modifier = Modifier.padding(start = Dimens.space8),
                )
            }
        }

        paging == PagingStatus.EndReached && hasItems -> Box(
            modifier = modifier.fillMaxWidth().padding(vertical = Dimens.space24),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.explore_end_reached),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag(ExploreFooterTags.EndNote),
            )
        }
    }
}
