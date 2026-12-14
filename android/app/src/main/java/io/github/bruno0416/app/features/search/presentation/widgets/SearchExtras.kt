package io.github.bruno0416.app.features.search.presentation.widgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.SavedSearch
import io.github.bruno0416.app.core.model.TagSuggestion
import io.github.bruno0416.app.features.search.domain.SAVED_SEARCH_NAME_MAX
import io.github.bruno0416.app.features.search.domain.SaveSearchError
import io.github.bruno0416.app.features.search.presentation.state.SaveSearchDialog
import io.github.bruno0416.app.shared.components.EmptyState
import io.github.bruno0416.app.shared.components.ExpressiveDropdown
import io.github.bruno0416.app.shared.components.SectionHeader
import java.text.NumberFormat

object SearchExtraTags {
    const val SaveAction = "search_save_action"
    const val SaveNameField = "search_save_name"
    const val SaveConfirm = "search_save_confirm"
    const val SaveError = "search_save_error"
    const val CatalogField = "search_catalog_field"
    const val SetupAction = "search_setup_action"
    fun suggestion(name: String) = "search_suggestion_$name"
    fun savedSearch(name: String) = "search_saved_$name"
}

/** Tag autocomplete entries of the active provider, with how many wallpapers each tag has. */
@Composable
fun TagSuggestionSection(
    suggestions: List<TagSuggestion>,
    onPick: (TagSuggestion) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (suggestions.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(text = stringResource(R.string.search_suggestions_title))
        suggestions.forEach { tag ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimens.touchTarget)
                    .testTag(SearchExtraTags.suggestion(tag.name))
                    .clickable(onClickLabel = stringResource(R.string.search_suggestion_add_cd, tag.name), role = Role.Button) { onPick(tag) }
                    .padding(horizontal = Dimens.screenMargin),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    AppIcons.Tag.regular,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Dimens.icon),
                )
                Text(
                    text = tag.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = Dimens.space16),
                )
                tag.count?.let { count ->
                    Text(
                        text = NumberFormat.getIntegerInstance().format(count),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Searches saved for the active provider: tap runs one, the cross deletes it. */
@Composable
fun SavedSearchSection(
    saved: List<SavedSearch>,
    canSaveCurrent: Boolean,
    onRun: (SavedSearch) -> Unit,
    onDelete: (SavedSearch) -> Unit,
    onSaveCurrent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (saved.isEmpty() && !canSaveCurrent) return
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            text = stringResource(R.string.search_saved_title),
            action = {
                if (canSaveCurrent) {
                    TextButton(onClick = onSaveCurrent, modifier = Modifier.testTag(SearchExtraTags.SaveAction)) {
                        Text(stringResource(R.string.search_saved_save_action))
                    }
                }
            },
        )
        saved.forEach { search ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimens.touchTarget)
                    .testTag(SearchExtraTags.savedSearch(search.name))
                    .clickable(onClickLabel = stringResource(R.string.search_saved_run_cd, search.name), role = Role.Button) { onRun(search) }
                    .padding(start = Dimens.screenMargin, end = Dimens.space4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    AppIcons.Search.regular,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Dimens.icon),
                )
                Text(
                    text = search.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = Dimens.space16),
                )
                IconButton(onClick = { onDelete(search) }, modifier = Modifier.size(Dimens.touchTarget)) {
                    Icon(
                        AppIcons.Close.regular,
                        contentDescription = stringResource(R.string.search_saved_delete_cd, search.name),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Name dialog of "save this search": 1 to 80 characters, with an inline error under the field. */
@Composable
fun SaveSearchNameDialog(
    dialog: SaveSearchDialog,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf<String?>(null) }
    // The error belongs to the name that was submitted, not to what is typed afterwards.
    val error = dialog.error?.takeIf { submitted == name }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.search_saved_dialog_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(SAVED_SEARCH_NAME_MAX + 1) },
                singleLine = true,
                isError = error != null,
                label = { Text(stringResource(R.string.search_saved_name_label)) },
                supportingText = {
                    Text(
                        text = error?.let { stringResource(it.messageRes()) }
                            ?: stringResource(R.string.search_saved_name_hint, SAVED_SEARCH_NAME_MAX),
                        modifier = Modifier.testTag(SearchExtraTags.SaveError),
                    )
                },
                modifier = Modifier.fillMaxWidth().testTag(SearchExtraTags.SaveNameField),
            )
        },
        confirmButton = {
            FilledTonalButton(
                onClick = {
                    submitted = name
                    onConfirm(name)
                },
                enabled = !dialog.saving,
                modifier = Modifier.testTag(SearchExtraTags.SaveConfirm),
            ) { Text(stringResource(R.string.search_saved_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

private fun SaveSearchError.messageRes(): Int = when (this) {
    SaveSearchError.Empty -> R.string.search_saved_error_empty
    SaveSearchError.TooLong -> R.string.search_saved_error_too_long
    SaveSearchError.Duplicate -> R.string.search_saved_error_duplicate
    SaveSearchError.Failed -> R.string.search_saved_error_failed
}

/** Catalogue choice of a provider with several (for example mobile and desktop wallpapers). */
@Composable
fun CatalogSection(
    capabilities: Capabilities,
    selected: Catalog?,
    onSelect: (Catalog) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (capabilities.catalogs.size < 2) return
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(text = stringResource(R.string.search_catalog_title))
        ExpressiveDropdown(
            options = capabilities.catalogs,
            selected = selected ?: capabilities.defaultCatalog ?: capabilities.catalogs.first(),
            onSelect = onSelect,
            label = { stringResource(it.labelRes()) },
            modifier = Modifier.padding(horizontal = Dimens.screenMargin).testTag(SearchExtraTags.CatalogField),
        )
    }
}

private fun Catalog.labelRes(): Int = when (this) {
    Catalog.Mobile -> R.string.search_catalog_mobile
    Catalog.Desktop -> R.string.search_catalog_desktop
}

/** The provider needs the user's personal API key: explains it and opens that provider's settings. */
@Composable
fun SearchSetupState(
    providerName: String,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    account: Boolean = false,
) {
    EmptyState(
        icon = AppIcons.ApiKey.regular,
        title = stringResource(if (account) R.string.search_account_required_title else R.string.search_key_required_title),
        body = stringResource(
            if (account) R.string.search_account_required_body else R.string.search_key_required_body,
            providerName,
        ),
        modifier = modifier,
        action = {
            FilledTonalButton(onClick = onOpenSettings, modifier = Modifier.testTag(SearchExtraTags.SetupAction)) {
                Text(stringResource(R.string.search_setup_provider, providerName))
            }
        },
    )
}
