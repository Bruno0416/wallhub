package io.github.bruno0416.app.features.settings.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.bootstrap.AppContainer
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.Radii
import io.github.bruno0416.app.core.model.CacheStats
import io.github.bruno0416.app.shared.errors.toErrorUiKind
import io.github.bruno0416.app.features.settings.presentation.state.StorageUiState
import io.github.bruno0416.app.features.settings.presentation.state.StorageViewModel
import io.github.bruno0416.app.shared.components.AppLoadingIndicator
import io.github.bruno0416.app.shared.components.ErrorState
import io.github.bruno0416.app.features.settings.presentation.widgets.SettingsRowIcons
import io.github.bruno0416.app.shared.components.ExpressiveListSection
import io.github.bruno0416.app.shared.formatting.formatFileSize

/** Cache usage and cleanup. Never touches favourites, collections or downloads. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageRoute(
    container: AppContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: StorageViewModel = viewModel(
        factory = viewModelFactory { initializer { StorageViewModel(container.storageRepository) } },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val clearedText = stringResource(R.string.storage_cleared)
    LaunchedEffect(state.cleared) {
        if (state.cleared) {
            snackbar.showSnackbar(clearedText)
            viewModel.clearedShown()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.storage_title)) },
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
            val stats = state.stats
            when {
                state.loading -> AppLoadingIndicator(modifier = Modifier.align(Alignment.Center))
                state.error != null && stats == null -> ErrorState(kind = state.error!!.toErrorUiKind(), onRetry = viewModel::load, modifier = Modifier.align(Alignment.Center))
                stats != null -> StorageContent(
                    state = state,
                    stats = stats,
                    onClearCache = viewModel::askClear,
                    onClearHistory = viewModel::askClearHistory,
                    bottomPadding = padding.calculateBottomPadding(),
                )
            }
        }
    }
    if (state.confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.storage_clear_cache_title),
            body = stringResource(R.string.storage_clear_cache_body),
            confirm = stringResource(R.string.common_clear),
            onConfirm = viewModel::confirmClear,
            onDismiss = viewModel::dismissClear,
        )
    }
    if (state.confirmClearHistory) {
        ConfirmDialog(
            title = stringResource(R.string.settings_clear_history_title),
            body = stringResource(R.string.settings_clear_history_body),
            confirm = stringResource(R.string.common_clear),
            onConfirm = viewModel::confirmClearHistory,
            onDismiss = viewModel::dismissClearHistory,
        )
    }
}

@Composable
fun StorageContent(
    state: StorageUiState,
    stats: CacheStats,
    onClearCache: () -> Unit,
    onClearHistory: () -> Unit,
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenMargin)
            .padding(bottom = bottomPadding + Dimens.space24),
    ) {
        UsageCard(stats)
        ExpressiveListSection(title = stringResource(R.string.storage_section_manage)) {
            item(
                headline = resources.getString(R.string.storage_clear_cache_title),
                supporting = resources.getString(R.string.storage_clear_cache_desc, formatFileSize(stats.imageBytes)),
                leadingIcon = SettingsRowIcons.ClearCache,
                onClick = if (stats.imageBytes > 0 && !state.clearing) onClearCache else null,
            )
            item(
                headline = resources.getString(R.string.settings_clear_history_title),
                supporting = resources.getQuantityString(R.plurals.settings_saved_searches, state.historyCount, state.historyCount),
                leadingIcon = SettingsRowIcons.ClearHistory,
                onClick = if (state.historyCount > 0) onClearHistory else null,
            )
        }
        ExpressiveListSection(title = stringResource(R.string.storage_section_privacy)) {
            item(
                headline = resources.getString(R.string.storage_privacy_title),
                supporting = resources.getString(R.string.storage_privacy_body),
                leadingIcon = SettingsRowIcons.Privacy,
            )
            item(
                headline = resources.getString(R.string.storage_internet_title),
                supporting = resources.getString(R.string.storage_internet_body, resources.getString(R.string.app_name)),
                leadingIcon = SettingsRowIcons.Origin,
            )
        }
    }
}

@Composable
private fun UsageCard(stats: CacheStats) {
    Surface(shape = RoundedCornerShape(Radii.xl), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Dimens.space16)) {
            Text(
                text = stringResource(R.string.storage_cache_used, formatFileSize(stats.imageBytes)),
                style = MaterialTheme.typography.titleMedium,
            )
            val fraction = if (stats.limitBytes > 0) (stats.imageBytes.toFloat() / stats.limitBytes).coerceIn(0f, 1f) else 0f
            Box(
                modifier = Modifier
                    .padding(vertical = Dimens.space12)
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                Box(Modifier.fillMaxWidth(fraction).height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            }
            Text(
                text = stringResource(R.string.storage_cache_detail, pluralStringResource(R.plurals.storage_images, stats.imageFiles.toInt(), stats.imageFiles.toInt()), formatFileSize(stats.limitBytes)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ConfirmDialog(title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Delete.regular, contentDescription = null) },
        iconContentColor = MaterialTheme.colorScheme.error,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}
