package io.github.bruno0416.app.features.settings.presentation.widgets

import android.icu.text.ListFormatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.features.settings.presentation.screens.DEVELOPER_NAME
import io.github.bruno0416.app.features.settings.presentation.screens.DEVELOPER_PROFILE_URL
import io.github.bruno0416.app.features.settings.presentation.screens.nativeTagExclusionProviders
import io.github.bruno0416.app.shared.components.AppModalBottomSheet
import io.github.bruno0416.app.shared.components.ExpressiveListSection
import io.github.bruno0416.app.shared.components.SheetHeader

/** The short explanations About opens as sheets. */
enum class AboutSheet { Storage, Permissions, Providers, Credits }

/** Test tag of the open About sheet ("about-sheet-<name>"). */
fun aboutSheetTag(sheet: AboutSheet): String = "about-sheet-${sheet.name.lowercase()}"

/**
 * One About sheet. It scrolls when its text is taller than the screen (large fonts), announces its
 * title as the pane title, and closes with Back, a swipe or the accessibility dismiss action.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutSheetHost(
    sheet: AboutSheet,
    productName: String,
    providers: List<ProviderInfo>,
    onDismiss: () -> Unit,
    onOpenLink: (String) -> Unit,
    onOpenStorage: () -> Unit,
    onOpenAppInfo: () -> Unit,
) {
    val title = stringResource(
        when (sheet) {
            AboutSheet.Storage -> R.string.about_storage_title
            AboutSheet.Permissions -> R.string.about_permissions_title
            AboutSheet.Providers -> R.string.about_providers_title
            AboutSheet.Credits -> R.string.about_credits_title
        },
    )
    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.semantics { paneTitle = title }.testTag(aboutSheetTag(sheet)),
    ) {
        SheetHeader(title = title, showDragHandle = false)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.screenMargin)
                .padding(bottom = Dimens.space24),
            verticalArrangement = Arrangement.spacedBy(Dimens.space12),
        ) {
            when (sheet) {
                AboutSheet.Storage -> StorageSheetBody(productName, onOpenStorage)
                AboutSheet.Permissions -> PermissionsSheetBody(productName, onOpenAppInfo)
                AboutSheet.Providers -> ProvidersSheetBody(productName, providers, onOpenLink)
                AboutSheet.Credits -> CreditsSheetBody(productName, onOpenLink)
            }
        }
    }
}

@Composable
private fun Paragraph(text: String, modifier: Modifier = Modifier) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

@Composable
private fun ColumnScope.StorageSheetBody(productName: String, onOpenStorage: () -> Unit) {
    Paragraph(stringResource(R.string.about_storage_library))
    Paragraph(stringResource(R.string.about_storage_cache))
    Paragraph(stringResource(R.string.about_storage_downloads, productName))
    Paragraph(stringResource(R.string.about_storage_backup, productName))
    FilledTonalButton(onClick = onOpenStorage) { Text(stringResource(R.string.about_storage_manage)) }
}

@Composable
private fun ColumnScope.PermissionsSheetBody(productName: String, onOpenAppInfo: () -> Unit) {
    val resources = LocalResources.current
    Paragraph(stringResource(R.string.about_permissions_intro, productName))
    // Only what the merged release manifest declares (INTERNET, ACCESS_NETWORK_STATE, both normal
    // install-time permissions), plus the two questions people ask: saving and notifications.
    ExpressiveListSection(title = null) {
        item(
            headline = resources.getString(R.string.about_permission_internet),
            supporting = resources.getString(R.string.about_permission_internet_body) + "\n" + resources.getString(R.string.about_permission_granted),
            leadingIcon = AppIcons.Provider,
        )
        item(
            headline = resources.getString(R.string.about_permission_network),
            supporting = resources.getString(R.string.about_permission_network_body) + "\n" + resources.getString(R.string.about_permission_granted),
            leadingIcon = AppIcons.Offline,
        )
        item(
            headline = resources.getString(R.string.about_permission_saving),
            supporting = resources.getString(R.string.about_permission_saving_body, productName) + "\n" + resources.getString(R.string.about_permission_none_needed),
            leadingIcon = AppIcons.Download,
        )
        item(
            headline = resources.getString(R.string.about_permission_notifications),
            supporting = resources.getString(R.string.about_permission_notifications_body, productName) + "\n" + resources.getString(R.string.about_permission_not_used),
            leadingIcon = AppIcons.Info,
        )
    }
    FilledTonalButton(onClick = onOpenAppInfo) { Text(stringResource(R.string.about_permissions_settings)) }
}

@Composable
private fun ColumnScope.ProvidersSheetBody(productName: String, providers: List<ProviderInfo>, onOpenLink: (String) -> Unit) {
    val resources = LocalResources.current
    Paragraph(stringResource(R.string.about_providers_intro, productName))
    if (providers.isNotEmpty()) {
        ExpressiveListSection(title = null) {
            providers.forEach { provider ->
                item(
                    headline = provider.descriptor.displayName,
                    supporting = resources.getString(
                        R.string.about_provider_attribution,
                        provider.descriptor.displayName,
                        displayHost(provider.descriptor.websiteUrl),
                    ),
                    leadingIcon = AppIcons.Provider,
                    onClick = { onOpenLink(provider.descriptor.websiteUrl) },
                    trailing = { ExternalMarker() },
                )
            }
        }
    }
    Paragraph(stringResource(R.string.about_providers_source))
    Paragraph(stringResource(R.string.about_providers_rights))
    Paragraph(stringResource(R.string.about_providers_keys))
    val nativeExclusion = nativeTagExclusionProviders(providers)
    val locale = LocalConfiguration.current.locales[0]
    Paragraph(
        if (nativeExclusion.isEmpty()) {
            stringResource(R.string.about_hidden_tags_local)
        } else {
            stringResource(R.string.about_hidden_tags_native, ListFormatter.getInstance(locale).format(nativeExclusion))
        },
        modifier = Modifier.testTag(AboutHiddenTagsTag),
    )
}

/** Test tag of the hidden-tags note in the providers sheet. */
const val AboutHiddenTagsTag = "about-hidden-tags"

@Composable
private fun ColumnScope.CreditsSheetBody(productName: String, onOpenLink: (String) -> Unit) {
    val resources = LocalResources.current
    ExpressiveListSection(title = null) {
        item(
            headline = DEVELOPER_NAME,
            supporting = resources.getString(R.string.about_credit_developer),
            leadingIcon = AppIcons.Person,
            onClick = { onOpenLink(DEVELOPER_PROFILE_URL) },
            trailing = { ExternalMarker() },
        )
        item(
            headline = "Fluent UI System Icons",
            supporting = resources.getString(R.string.about_credit_icons),
            leadingIcon = AppIcons.Sparkle,
        )
        item(
            headline = resources.getString(R.string.about_credit_toolkit_name),
            supporting = resources.getString(R.string.about_credit_toolkit),
            leadingIcon = AppIcons.Code,
        )
        item(
            headline = "Google Sans Flex",
            supporting = resources.getString(R.string.about_credit_font),
            leadingIcon = AppIcons.Document,
        )
        item(
            headline = "Wallhaven · Alpha Coders",
            supporting = resources.getString(R.string.about_credit_providers),
            leadingIcon = AppIcons.Image,
        )
        item(
            headline = "fluent-icons-compose · expressive-motion-compose",
            supporting = resources.getString(R.string.about_credit_libraries, productName, DEVELOPER_NAME),
            leadingIcon = AppIcons.Library,
        )
    }
    Paragraph(stringResource(R.string.about_credits_footer))
}

@Composable
private fun ExternalMarker() {
    Icon(
        imageVector = AppIcons.External.regular,
        contentDescription = stringResource(R.string.about_external_link_cd),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(Dimens.icon),
    )
}
