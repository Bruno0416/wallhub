package io.github.bruno0416.app.features.settings.presentation.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.bruno0416.app.BuildConfig
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.bootstrap.AppContainer
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.Radii
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.features.settings.presentation.state.AboutViewModel
import io.github.bruno0416.app.features.settings.presentation.widgets.AboutSheet
import io.github.bruno0416.app.features.settings.presentation.widgets.AboutSheetHost
import io.github.bruno0416.app.shared.components.ExpressiveListSection
import io.github.bruno0416.app.shared.components.GroupedListTrailingIcon
import kotlinx.coroutines.launch

const val AboutLogoTag = "about-logo"

/** The developer's public identity (GitHub account), shown in About and the credits. */
const val DEVELOPER_NAME = "Bruno0416"
const val DEVELOPER_PROFILE_URL = "https://github.com/Bruno0416"

/**
 * Names of the providers that exclude hidden tags on their side, so the tags travel with the
 * search to them ([FilterSupport.Native]); every other provider never receives them.
 */
fun nativeTagExclusionProviders(providers: List<ProviderInfo>): List<String> =
    providers.filter { it.descriptor.capabilities.tagExclusion == FilterSupport.Native }.map { it.descriptor.displayName }

/** Where the About overview leads (the composition root maps them to destinations). */
class AboutNavigation(
    val onOpenPrivacyPolicy: () -> Unit,
    val onOpenLicences: () -> Unit,
    val onOpenStorage: () -> Unit,
)

/**
 * About: the app's identity (logo, name, build version, one line on what it does, developer), then
 * three groups of destinations. Long reading (privacy policy, licences) opens dedicated pages;
 * short explanations (storage, permissions, providers, credits) open sheets.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutRoute(
    container: AppContainer,
    onBack: () -> Unit,
    navigation: AboutNavigation,
    modifier: Modifier = Modifier,
) {
    val viewModel: AboutViewModel = viewModel(
        factory = viewModelFactory { initializer { AboutViewModel(container.providerSettingsRepository) } },
    )
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    var sheet by rememberSaveable { mutableStateOf<AboutSheet?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val linkFailed = stringResource(R.string.about_link_failed)
    val openLink: (String) -> Unit = { url ->
        if (!container.externalLinks.open(url)) scope.launch { snackbar.showSnackbar(linkFailed) }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about_title, container.productName)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.Back.regular, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        AboutContent(
            productName = container.productName,
            versionName = container.versionName,
            onOpenSheet = { sheet = it },
            navigation = navigation,
            onOpenLink = openLink,
            sourceUrl = BuildConfig.SOURCE_URL.takeIf { it.isNotBlank() },
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
            bottomPadding = padding.calculateBottomPadding(),
        )
    }
    sheet?.let { current ->
        AboutSheetHost(
            sheet = current,
            productName = container.productName,
            providers = providers,
            onDismiss = { sheet = null },
            onOpenLink = openLink,
            onOpenStorage = {
                sheet = null
                navigation.onOpenStorage()
            },
            onOpenAppInfo = { container.systemSettings.openAppDetails() },
        )
    }
}

/**
 * The overview. [sourceUrl] null hides the source-code row (the repository is not public yet).
 */
@Composable
fun AboutContent(
    productName: String,
    versionName: String,
    onOpenSheet: (AboutSheet) -> Unit,
    navigation: AboutNavigation,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    sourceUrl: String? = null,
    bottomPadding: Dp = 0.dp,
) {
    val resources = LocalResources.current
    val chevron: @Composable () -> Unit = { GroupedListTrailingIcon(AppIcons.ChevronRight.regular) }
    val external: @Composable () -> Unit = {
        Icon(
            imageVector = AppIcons.External.regular,
            contentDescription = stringResource(R.string.about_external_link_cd),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Dimens.icon),
        )
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenMargin)
            .padding(bottom = bottomPadding + Dimens.space24),
    ) {
        AboutIdentity(productName = productName, versionName = versionName)
        ExpressiveListSection(title = stringResource(R.string.about_group_privacy)) {
            item(
                headline = resources.getString(R.string.about_privacy_policy_title),
                supporting = resources.getString(R.string.about_privacy_policy_summary, productName),
                leadingIcon = AppIcons.Policy,
                onClick = navigation.onOpenPrivacyPolicy,
                trailing = chevron,
            )
            item(
                headline = resources.getString(R.string.about_storage_title),
                supporting = resources.getString(R.string.about_storage_summary),
                leadingIcon = AppIcons.Storage,
                onClick = { onOpenSheet(AboutSheet.Storage) },
                trailing = chevron,
            )
            item(
                headline = resources.getString(R.string.about_permissions_title),
                supporting = resources.getString(R.string.about_permissions_summary, productName),
                leadingIcon = AppIcons.Permissions,
                onClick = { onOpenSheet(AboutSheet.Permissions) },
                trailing = chevron,
            )
        }
        ExpressiveListSection(title = stringResource(R.string.about_group_legal)) {
            item(
                headline = resources.getString(R.string.about_providers_title),
                supporting = resources.getString(R.string.about_providers_summary),
                leadingIcon = AppIcons.Image,
                onClick = { onOpenSheet(AboutSheet.Providers) },
                trailing = chevron,
            )
            item(
                headline = resources.getString(R.string.about_licences_title),
                supporting = resources.getString(R.string.about_licences_summary, productName),
                leadingIcon = AppIcons.Licences,
                onClick = navigation.onOpenLicences,
                trailing = chevron,
            )
            item(
                headline = resources.getString(R.string.about_credits_title),
                supporting = resources.getString(R.string.about_credits_summary, productName),
                leadingIcon = AppIcons.Heart,
                onClick = { onOpenSheet(AboutSheet.Credits) },
                trailing = chevron,
            )
        }
        ExpressiveListSection(title = stringResource(R.string.about_group_project)) {
            item(
                headline = resources.getString(R.string.about_developer_title),
                supporting = resources.getString(R.string.about_developer_summary, DEVELOPER_NAME),
                leadingIcon = AppIcons.Person,
                onClick = { onOpenLink(DEVELOPER_PROFILE_URL) },
                trailing = external,
            )
            if (sourceUrl != null) {
                item(
                    headline = resources.getString(R.string.about_source_title),
                    supporting = resources.getString(R.string.about_source_summary),
                    leadingIcon = AppIcons.Code,
                    onClick = { onOpenLink(sourceUrl) },
                    trailing = external,
                )
            }
        }
    }
}

@Composable
private fun AboutIdentity(productName: String, versionName: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = Dimens.space16, bottom = Dimens.space8),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.space4),
    ) {
        // Brand asset: drawn as authored (no tint, no dynamic colour), clipped like a launcher icon.
        Image(
            painter = painterResource(R.drawable.brand_symbol),
            contentDescription = stringResource(R.string.about_logo_description, productName),
            modifier = Modifier
                .padding(bottom = Dimens.space12)
                .size(Dimens.brandSymbol)
                .clip(RoundedCornerShape(Radii.lgIncreased))
                .testTag(AboutLogoTag),
        )
        Text(productName, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = stringResource(R.string.about_version, versionName),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.about_tagline),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Dimens.space8),
        )
        Text(
            text = stringResource(R.string.about_developer, DEVELOPER_NAME),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
