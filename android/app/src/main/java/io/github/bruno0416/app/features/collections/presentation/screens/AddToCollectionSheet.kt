package io.github.bruno0416.app.features.collections.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.selection.toggleable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.bruno0416.app.shared.components.AppModalBottomSheet
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.bootstrap.AppContainer
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.Folder
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.collections.presentation.state.AddToCollectionUiState
import io.github.bruno0416.app.features.collections.presentation.state.AddToCollectionViewModel
import io.github.bruno0416.app.features.collections.presentation.widgets.CollectionNameDialog
import io.github.bruno0416.app.features.collections.presentation.widgets.CollectionCover
import io.github.bruno0416.app.shared.errors.toErrorUiKind
import io.github.bruno0416.app.shared.components.AppLoadingIndicator
import io.github.bruno0416.app.shared.components.ErrorState
import io.github.bruno0416.app.shared.components.SheetHeader
import androidx.compose.material3.SnackbarHost
import androidx.compose.foundation.layout.Box

/**
 * Bottom sheet for the details screen: tick the collections that should contain [summary],
 * or create a new one inline. Changes are saved as they are made.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToCollectionSheet(
    container: AppContainer,
    summary: WallpaperSummary,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: AddToCollectionViewModel = viewModel(
        key = "add-to-collection-${summary.key.providerId}-${summary.key.externalId}",
        factory = viewModelFactory { initializer { AddToCollectionViewModel(summary, container.collectionsRepository) } },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val failed = stringResource(R.string.collections_action_failed)
    LaunchedEffect(viewModel) { viewModel.events.collect { snackbar.showSnackbar(failed) } }
    AppModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
        Box {
            AddToCollectionContent(
                state = state,
                onToggle = viewModel::toggle,
                onStartCreate = viewModel::startCreate,
                onNameChange = viewModel::editName,
                onSubmitCreate = viewModel::submitCreate,
                onCancelCreate = viewModel::cancelCreate,
                onRetry = viewModel::load,
                onDone = onDismiss,
            )
            SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
fun AddToCollectionContent(
    state: AddToCollectionUiState,
    onToggle: (Folder) -> Unit,
    onStartCreate: () -> Unit,
    onNameChange: (String) -> Unit,
    onSubmitCreate: () -> Unit,
    onCancelCreate: () -> Unit,
    onRetry: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(bottom = Dimens.space16)) {
        SheetHeader(
            title = stringResource(R.string.collections_add_title),
            showDragHandle = false,
            action = { TextButton(onClick = onDone) { Text(stringResource(R.string.common_done)) } },
        )
        when {
            state.loading -> AppLoadingIndicator(modifier = Modifier.align(Alignment.CenterHorizontally).padding(Dimens.space32))
            state.error != null -> ErrorState(kind = state.error.toErrorUiKind(), onRetry = onRetry)
            else -> {
                LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                    items(state.collections, key = { it.id }) { folder ->
                        CollectionRow(folder, checked = folder.id in state.memberOf, onToggle = { onToggle(folder) })
                    }
                }
                FilledTonalButton(
                    onClick = onStartCreate,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.screenMargin, vertical = Dimens.space8),
                ) {
                    Icon(AppIcons.Add.regular, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Text(stringResource(R.string.collections_new_action), modifier = Modifier.padding(start = ButtonDefaults.IconSpacing))
                }
                state.form?.let { form ->
                    CollectionNameDialog(
                        form = form,
                        onTextChange = onNameChange,
                        onConfirm = onSubmitCreate,
                        onDismiss = onCancelCreate,
                    )
                }
            }
        }
    }
}

@Composable
private fun CollectionRow(folder: Folder, checked: Boolean, onToggle: () -> Unit) {
    ListItem(
        headlineContent = { Text(folder.name) },
        supportingContent = {
            Text(pluralStringResource(R.plurals.library_wallpapers_count, folder.itemCount, folder.itemCount))
        },
        leadingContent = {
            CollectionCover(
                thumbs = folder.coverThumbs,
                placeholderSize = Dimens.iconFolderRow,
                modifier = Modifier.size(Dimens.space48).clip(RoundedCornerShape(Dimens.space8)),
            )
        },
        trailingContent = {
            if (checked) {
                Icon(AppIcons.Check.regular, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        },
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        modifier = Modifier
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics { selected = checked },
    )
}
