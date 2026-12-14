package io.github.bruno0416.app.features.settings.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.FlowRow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.bootstrap.AppContainer
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.features.settings.presentation.state.ProviderAccountViewModel
import io.github.bruno0416.app.features.settings.presentation.widgets.AccountActions
import io.github.bruno0416.app.features.settings.presentation.widgets.AccountSection
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.bruno0416.app.shared.errors.toErrorUiKind
import io.github.bruno0416.app.features.settings.presentation.state.ProviderSettingsUiState
import io.github.bruno0416.app.features.settings.presentation.state.ProviderSettingsViewModel
import io.github.bruno0416.app.features.settings.presentation.widgets.ApiKeyActions
import io.github.bruno0416.app.features.settings.presentation.widgets.ApiKeyPanel
import io.github.bruno0416.app.features.settings.presentation.widgets.QuotaPanel
import io.github.bruno0416.app.features.settings.presentation.widgets.descriptionRes
import io.github.bruno0416.app.features.settings.presentation.widgets.displayHost
import io.github.bruno0416.app.features.settings.presentation.widgets.icon
import io.github.bruno0416.app.features.settings.presentation.widgets.keyPurpose
import io.github.bruno0416.app.features.settings.presentation.widgets.keySourceUrl
import io.github.bruno0416.app.features.settings.presentation.widgets.labelRes
import io.github.bruno0416.app.shared.components.ExpressiveListSection
import io.github.bruno0416.app.shared.components.ListSectionTitle
import io.github.bruno0416.app.shared.components.AppLoadingIndicator
import io.github.bruno0416.app.shared.components.ErrorState

/** One provider: API key (when it accepts one) and the content ratings the user allows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProviderSettingsRoute(
    container: AppContainer,
    providerId: ProviderId,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: ProviderSettingsViewModel = viewModel(
        key = "provider-settings-$providerId",
        factory = viewModelFactory { initializer { ProviderSettingsViewModel(providerId, container.providerSettingsRepository) } },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val ratingFailed = stringResource(R.string.provider_rating_failed)
    LaunchedEffect(state.ratingError) {
        if (state.ratingError) {
            snackbar.showSnackbar(ratingFailed)
            viewModel.dismissRatingError()
        }
    }
    val provider = state.provider
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(provider?.descriptor?.displayName ?: "") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.Back.regular, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            when {
                state.loading -> AppLoadingIndicator(modifier = Modifier.align(Alignment.Center))
                state.loadError != null -> ErrorState(kind = state.loadError!!.toErrorUiKind(), onRetry = viewModel::load, modifier = Modifier.align(Alignment.Center))
                provider != null -> ProviderSettingsContent(
                    state = state,
                    actions = ApiKeyActions(
                        onStartEditing = viewModel::startEditing,
                        onDraftChange = viewModel::updateDraft,
                        onSubmit = viewModel::submit,
                        onCancel = viewModel::cancelEditing,
                        onAskRemove = viewModel::askRemove,
                        onConfirmRemove = viewModel::confirmRemove,
                        onCancelRemove = viewModel::cancelRemove,
                        onOpenHelp = { container.externalLinks.open(provider.descriptor.keySourceUrl()) },
                    ),
                    onToggleRating = viewModel::toggleRating,
                    onCheckQuota = viewModel::refreshQuota,
                    bottomPadding = padding.calculateBottomPadding(),
                    account = if (state.usesAccount) {
                        { ProviderAccountRoute(container, providerId, provider.descriptor.displayName, onChanged = viewModel::load) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ProviderSettingsContent(
    state: ProviderSettingsUiState,
    actions: ApiKeyActions,
    onToggleRating: (ContentRating) -> Unit,
    modifier: Modifier = Modifier,
    onCheckQuota: () -> Unit = {},
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    /** Account section of a provider that needs one; null for the others. */
    account: (@Composable () -> Unit)? = null,
) {
    val provider = state.provider ?: return
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenMargin)
            .padding(bottom = bottomPadding + Dimens.space24),
    ) {
        // No column spacing: every section title carries the vertical rhythm (16 dp above,
        // 8 dp below), as on the settings overview.
        if (state.accountOnly) {
            // Sign-in test only: no status, key, ratings or downloads to show.
            ListSectionTitle(stringResource(R.string.provider_account_only_title))
            Text(
                text = stringResource(R.string.provider_account_only_body, provider.descriptor.displayName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(ProviderAccountOnlyTag),
            )
            account?.invoke()
            return@Column
        }
        ProviderStatusSection(state)
        account?.invoke()
        val purpose = provider.descriptor.keyPurpose()
        if (state.acceptsKey && purpose != null) {
            ListSectionTitle(stringResource(R.string.provider_section_key))
            ApiKeyPanel(
                stage = state.stage,
                draft = state.draft,
                failure = state.failure,
                providerName = provider.descriptor.displayName,
                keySource = displayHost(provider.descriptor.keySourceUrl()),
                actions = actions,
                purpose = purpose,
            )
            if (provider.descriptor.quota != null || state.quota != null) {
                QuotaPanel(
                    policy = provider.descriptor.quota,
                    quota = state.quota,
                    checking = state.quotaChecking,
                    error = state.quotaError,
                    canCheck = state.hasKey,
                    onCheck = onCheckQuota,
                    modifier = Modifier.padding(top = Dimens.space8),
                )
            }
        }
        if (provider.descriptor.capabilities.ratings.isNotEmpty()) {
            ContentRatings(state, provider.descriptor.capabilities.ratings, onToggleRating)
        }
        provider.descriptor.contentNotice?.let { notice ->
            ListSectionTitle(stringResource(R.string.provider_notice_title))
            Text(
                text = notice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Header of the provider screen: access status (from the auth mode and the stored key) and what
 * the provider's terms allow for downloads.
 */
@Composable
private fun ProviderStatusSection(state: ProviderSettingsUiState) {
    val provider = state.provider ?: return
    val readiness = state.readiness ?: return
    val download = provider.descriptor.capabilities.download
    val resources = LocalResources.current
    ExpressiveListSection(title = stringResource(R.string.provider_section_status)) {
        item(
            headline = resources.getString(readiness.labelRes()),
            supporting = resources.getString(readiness.descriptionRes()),
            leadingIcon = readiness.icon(),
            modifier = Modifier.testTag(ProviderStatusRowTag),
        )
        item(
            headline = resources.getString(R.string.provider_download_title),
            supporting = resources.getString(download.labelRes()),
            leadingIcon = download.icon(),
            modifier = Modifier.testTag(ProviderDownloadRowTag),
        )
    }
}

const val ProviderStatusRowTag = "provider-status"
const val ProviderAccountOnlyTag = "provider-account-only"
const val ProviderDownloadRowTag = "provider-download"

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ContentRatings(
    state: ProviderSettingsUiState,
    ratings: List<io.github.bruno0416.app.core.model.RatingCapability>,
    onToggleRating: (ContentRating) -> Unit,
) {
    val provider = state.provider ?: return
    ListSectionTitle(stringResource(R.string.provider_section_content))
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            ratings.forEach { capability ->
                val rating = capability.rating
                val selected = state.settings?.enabledRatings?.contains(rating) == true
                FilterChip(
                    selected = selected,
                    onClick = { onToggleRating(rating) },
                    enabled = state.ratingEnabled(rating),
                    colors = lockedOnChipColors(selected),
                    label = { Text(stringResource(rating.labelRes())) },
                    leadingIcon = if (selected) {
                        { Icon(AppIcons.Check.regular, contentDescription = null) }
                    } else {
                        null
                    },
                    modifier = Modifier.testTag("rating-${rating.name}"),
                )
            }
        }
        if (provider.descriptor.capabilities.ratings.any { it.requiresAuth } && !state.hasKey) {
            Text(
                text = stringResource(R.string.provider_mature_needs_key),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * A rating that is on and cannot be switched (Safe) keeps the selected look instead of the
 * disabled grey; ratings that are off and unavailable stay in the default disabled style.
 */
@Composable
private fun lockedOnChipColors(selected: Boolean): SelectableChipColors {
    val scheme = MaterialTheme.colorScheme
    return if (selected) {
        FilterChipDefaults.filterChipColors(
            disabledSelectedContainerColor = scheme.secondaryContainer,
            disabledLabelColor = scheme.onSecondaryContainer,
            disabledLeadingIconColor = scheme.onSecondaryContainer,
        )
    } else {
        FilterChipDefaults.filterChipColors()
    }
}

/** The account section with its ViewModel; cancels a pending authorization abandoned in the browser. */
@Composable
private fun ProviderAccountRoute(
    container: AppContainer,
    providerId: ProviderId,
    providerName: String,
    onChanged: () -> Unit,
) {
    val viewModel: ProviderAccountViewModel = viewModel(
        key = "provider-account-$providerId",
        factory = container.providerAccountViewModelFactory(providerId, onChanged),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.onResume()
        onPauseOrDispose { }
    }
    AccountSection(
        state = state,
        providerName = providerName,
        actions = AccountActions(
            onConnect = viewModel::connect,
            onCancel = viewModel::cancel,
            onAskDisconnect = viewModel::askDisconnect,
            onConfirmDisconnect = viewModel::disconnect,
            onDismissDisconnect = viewModel::dismissDisconnect,
        ),
    )
}
