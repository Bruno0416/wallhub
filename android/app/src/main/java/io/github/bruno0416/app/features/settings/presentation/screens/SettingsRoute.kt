package io.github.bruno0416.app.features.settings.presentation.screens

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import android.icu.text.ListFormatter
import io.github.bruno0416.app.shared.components.AppModalBottomSheet
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.bootstrap.AppContainer
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.DuplicatePolicy
import io.github.bruno0416.app.core.model.GridDensity
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.ThemePreference
import io.github.bruno0416.app.features.settings.presentation.state.SettingsSheet
import io.github.bruno0416.app.features.settings.presentation.state.SettingsUiState
import io.github.bruno0416.app.features.settings.presentation.state.SettingsViewModel
import io.github.bruno0416.app.features.settings.domain.readiness
import io.github.bruno0416.app.features.settings.presentation.widgets.Choice
import io.github.bruno0416.app.features.settings.presentation.widgets.SettingsRowIcons
import io.github.bruno0416.app.features.settings.presentation.widgets.ChoiceSheetContent
import io.github.bruno0416.app.features.settings.presentation.widgets.LanguageTags
import io.github.bruno0416.app.features.settings.presentation.widgets.ThemeSheetContent
import io.github.bruno0416.app.features.settings.presentation.widgets.descriptionRes
import io.github.bruno0416.app.features.settings.presentation.widgets.labelRes
import io.github.bruno0416.app.features.settings.presentation.widgets.languageName
import io.github.bruno0416.app.shared.components.ExpressiveListSection
import io.github.bruno0416.app.shared.components.GroupedListTrailingIcon
import io.github.bruno0416.app.shared.components.GroupedListTrailingValue
import io.github.bruno0416.app.shared.components.SwitchSpec
import io.github.bruno0416.app.shared.formatting.formatFileSize
import java.util.Locale

/**
 * Settings overview. Rows exist only when the engine honours them: there is no Wi-Fi-only or
 * save-location row, and content defaults live on each provider's own screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsRoute(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenProvider: (ProviderId) -> Unit,
    onOpenStorage: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenHiddenTags: () -> Unit = {},
    sdkInt: Int = Build.VERSION.SDK_INT,
) {
    val viewModel: SettingsViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                SettingsViewModel(container.preferencesRepository, container.providerSettingsRepository, container.storageRepository, sdkInt)
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val failed = stringResource(R.string.settings_save_failed)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    LaunchedEffect(viewModel) { viewModel.events.collect { snackbar.showSnackbar(failed) } }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.Back.regular, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        SettingsContent(
            state = state,
            onOpenSheet = viewModel::openSheet,
            onSearchHistory = viewModel::setSearchHistoryEnabled,
            onClearHistory = viewModel::askClearHistory,
            onResetSaveExplanation = viewModel::resetDownloadExplanation,
            onOpenProvider = onOpenProvider,
            onOpenStorage = onOpenStorage,
            onOpenAbout = onOpenAbout,
            onOpenHiddenTags = onOpenHiddenTags,
            onAmoled = viewModel::setAmoled,
            productName = container.productName,
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
            bottomPadding = padding.calculateBottomPadding(),
        )
    }

    state.sheet?.let { sheet ->
        AppModalBottomSheet(onDismissRequest = viewModel::closeSheet) {
            when (sheet) {
                SettingsSheet.Theme -> ThemeSheetContent(
                    theme = state.preferences.theme,
                    deviceColors = state.preferences.dynamicColor,
                    sdkInt = sdkInt,
                    onTheme = viewModel::setTheme,
                    onDeviceColors = viewModel::setDeviceColors,
                )
                SettingsSheet.Grid -> ChoiceSheetContent(
                    title = stringResource(R.string.settings_grid_title),
                    choices = GridDensity.entries.map { Choice(it, stringResource(it.labelRes()), stringResource(it.descriptionRes())) },
                    selected = state.preferences.density,
                    onSelect = { viewModel.setDensity(it); viewModel.closeSheet() },
                )
                SettingsSheet.Language -> ChoiceSheetContent(
                    title = stringResource(R.string.settings_language_title),
                    choices = LanguageTags.map { Choice(it, languageName(it) ?: stringResource(R.string.settings_language_system)) },
                    selected = state.preferences.locale,
                    onSelect = { viewModel.setLocale(it); viewModel.closeSheet() },
                )
                SettingsSheet.Orientation -> ChoiceSheetContent(
                    title = stringResource(R.string.settings_orientation_title),
                    choices = DefaultOrientation.entries.map { Choice(it, stringResource(it.labelRes())) },
                    selected = state.preferences.defaultOrientation,
                    onSelect = { viewModel.setDefaultOrientation(it); viewModel.closeSheet() },
                )
                SettingsSheet.Duplicates -> ChoiceSheetContent(
                    title = stringResource(R.string.settings_duplicates_title),
                    choices = DuplicatePolicy.entries.map { Choice(it, stringResource(it.labelRes()), stringResource(it.descriptionRes())) },
                    selected = state.preferences.duplicatePolicy,
                    onSelect = { viewModel.setDuplicatePolicy(it); viewModel.closeSheet() },
                )
            }
        }
    }
    if (state.confirmClearHistory) {
        AlertDialog(
            onDismissRequest = viewModel::dismissClearHistory,
            icon = { Icon(AppIcons.Delete.regular, contentDescription = null) },
            iconContentColor = MaterialTheme.colorScheme.error,
            title = { Text(stringResource(R.string.settings_clear_history_title)) },
            text = { Text(stringResource(R.string.settings_clear_history_body)) },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmClearHistory,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                ) { Text(stringResource(R.string.common_clear)) }
            },
            dismissButton = { TextButton(onClick = viewModel::dismissClearHistory) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

/** Test tag of the AMOLED row. */
const val AmoledRowTag = "amoled-row"

@Composable
fun SettingsContent(
    state: SettingsUiState,
    onOpenSheet: (SettingsSheet) -> Unit,
    onSearchHistory: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    onOpenProvider: (ProviderId) -> Unit,
    onOpenStorage: () -> Unit,
    onOpenAbout: () -> Unit,
    productName: String,
    onResetSaveExplanation: () -> Unit = {},
    onOpenHiddenTags: () -> Unit = {},
    onAmoled: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val resources = LocalResources.current
    val prefs = state.preferences
    val chevron = AppIcons.ChevronRight.regular
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenMargin)
            .padding(bottom = bottomPadding + Dimens.space24),
    ) {
        ExpressiveListSection(title = stringResource(R.string.settings_section_appearance)) {
            item(
                headline = resources.getString(R.string.settings_theme_title),
                supporting = resources.getString(
                    when (prefs.theme) {
                        ThemePreference.System -> R.string.settings_theme_system_desc
                        ThemePreference.Light -> R.string.settings_theme_light_desc
                        ThemePreference.Dark -> R.string.settings_theme_dark_desc
                    },
                ),
                leadingIcon = SettingsRowIcons.Theme,
                onClick = { onOpenSheet(SettingsSheet.Theme) },
                trailing = { GroupedListTrailingValue(stringResource(prefs.theme.labelRes())) },
            )
            item(
                headline = resources.getString(R.string.settings_amoled_title),
                supporting = resources.getString(R.string.settings_amoled_body),
                leadingIcon = SettingsRowIcons.Amoled,
                switch = SwitchSpec(prefs.amoled, onAmoled),
                modifier = Modifier.testTag(AmoledRowTag),
            )
            item(
                headline = resources.getString(R.string.settings_grid_title),
                supporting = resources.getString(prefs.density.descriptionRes()),
                leadingIcon = SettingsRowIcons.Grid,
                onClick = { onOpenSheet(SettingsSheet.Grid) },
                trailing = { GroupedListTrailingValue(stringResource(prefs.density.labelRes())) },
            )
            item(
                headline = resources.getString(R.string.settings_language_title),
                supporting = resources.getString(if (prefs.locale == null) R.string.settings_language_system_desc else R.string.settings_language_chosen_desc),
                leadingIcon = SettingsRowIcons.Language,
                onClick = { onOpenSheet(SettingsSheet.Language) },
                trailing = { GroupedListTrailingValue(languageName(prefs.locale) ?: stringResource(R.string.settings_language_system)) },
            )
        }
        ExpressiveListSection(title = stringResource(R.string.settings_section_search)) {
            item(
                headline = resources.getString(R.string.settings_orientation_title),
                supporting = resources.getString(R.string.settings_orientation_body),
                leadingIcon = SettingsRowIcons.DefaultOrientation,
                onClick = { onOpenSheet(SettingsSheet.Orientation) },
                trailing = { GroupedListTrailingValue(stringResource(prefs.defaultOrientation.labelRes())) },
            )
            item(
                headline = resources.getString(R.string.settings_remember_title),
                supporting = resources.getString(R.string.settings_remember_body),
                leadingIcon = SettingsRowIcons.RememberSearches,
                switch = SwitchSpec(prefs.searchHistoryEnabled, onSearchHistory),
            )
            item(
                headline = resources.getString(R.string.settings_clear_history_title),
                supporting = resources.getQuantityString(R.plurals.settings_saved_searches, state.historyCount, state.historyCount),
                leadingIcon = SettingsRowIcons.ClearHistory,
                onClick = if (state.historyCount > 0) onClearHistory else null,
            )
            item(
                headline = resources.getString(R.string.settings_hidden_tags_title),
                supporting = resources.getString(
                    if (prefs.hiddenTagsEnabled) R.string.settings_hidden_tags_body else R.string.settings_hidden_tags_off,
                ),
                leadingIcon = SettingsRowIcons.HiddenTags,
                onClick = onOpenHiddenTags,
                trailing = { GroupedListTrailingIcon(chevron) },
            )
        }
        if (state.providers.isNotEmpty()) {
            ExpressiveListSection(title = stringResource(R.string.settings_section_providers)) {
                state.providers.forEach { provider ->
                    item(
                        headline = provider.descriptor.displayName,
                        supporting = providerSummary(provider, resources),
                        leadingIcon = SettingsRowIcons.Provider,
                        onClick = { onOpenProvider(provider.descriptor.id) },
                        trailing = { GroupedListTrailingIcon(chevron) },
                    )
                }
            }
        }
        if (state.accountTests.isNotEmpty()) {
            ExpressiveListSection(title = stringResource(R.string.settings_section_account_tests)) {
                state.accountTests.forEach { descriptor ->
                    item(
                        headline = descriptor.displayName,
                        supporting = resources.getString(R.string.settings_account_test_summary),
                        leadingIcon = SettingsRowIcons.Provider,
                        onClick = { onOpenProvider(descriptor.id) },
                        trailing = { GroupedListTrailingIcon(chevron) },
                    )
                }
            }
        }
        ExpressiveListSection(title = stringResource(R.string.settings_section_downloads)) {
            item(
                headline = resources.getString(R.string.settings_duplicates_title),
                supporting = resources.getString(R.string.settings_duplicates_body),
                leadingIcon = SettingsRowIcons.Duplicates,
                onClick = { onOpenSheet(SettingsSheet.Duplicates) },
                trailing = { GroupedListTrailingValue(stringResource(prefs.duplicatePolicy.labelRes())) },
            )
            item(
                headline = resources.getString(R.string.settings_save_explain_title),
                supporting = resources.getString(if (prefs.downloadExplained) R.string.settings_save_explain_body else R.string.settings_save_explain_done),
                leadingIcon = SettingsRowIcons.SaveExplanation,
                onClick = if (prefs.downloadExplained) onResetSaveExplanation else null,
            )
        }
        ExpressiveListSection(title = stringResource(R.string.settings_section_storage)) {
            item(
                headline = resources.getString(R.string.settings_storage_title),
                supporting = state.cacheBytes?.let { resources.getString(R.string.settings_storage_cache, formatFileSize(it)) }
                    ?: resources.getString(R.string.settings_storage_body),
                leadingIcon = SettingsRowIcons.Storage,
                onClick = onOpenStorage,
                trailing = { GroupedListTrailingIcon(chevron) },
            )
        }
        ExpressiveListSection(title = stringResource(R.string.settings_section_about)) {
            item(
                headline = resources.getString(R.string.settings_about_title, productName),
                leadingIcon = SettingsRowIcons.About,
                onClick = onOpenAbout,
                trailing = { GroupedListTrailingIcon(chevron) },
            )
        }
    }
}

/** "API key optional · Safe and Sketchy available", from the descriptor, the key and the capabilities. */
private fun providerSummary(provider: ProviderInfo, resources: android.content.res.Resources): String {
    val status = resources.getString(provider.readiness().labelRes())
    val available = provider.descriptor.capabilities.ratings
        .filter { !it.requiresAuth || provider.hasCredential }
        .map { resources.getString(it.rating.labelRes()) }
    if (available.isEmpty()) return status
    val ratings = resources.getString(
        R.string.settings_provider_ratings,
        ListFormatter.getInstance(Locale.getDefault()).format(available),
    )
    return resources.getString(R.string.settings_provider_summary, status, ratings)
}
