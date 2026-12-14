package io.github.bruno0416.app.features.collections.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.bootstrap.AppContainer
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.Radii
import io.github.bruno0416.app.core.model.Folder
import io.github.bruno0416.app.features.collections.presentation.state.CollectionsEvent
import io.github.bruno0416.app.features.collections.presentation.state.CollectionsUiState
import io.github.bruno0416.app.features.collections.presentation.state.CollectionsViewModel
import io.github.bruno0416.app.features.collections.presentation.widgets.CollectionCard
import io.github.bruno0416.app.features.collections.presentation.widgets.CollectionNameDialog
import io.github.bruno0416.app.features.collections.presentation.widgets.DeleteCollectionDialog
import io.github.bruno0416.app.shared.errors.toErrorUiKind
import io.github.bruno0416.app.shared.components.AppLoadingIndicator
import io.github.bruno0416.app.shared.components.EmptyState
import io.github.bruno0416.app.shared.components.StateArt
import io.github.bruno0416.app.shared.components.ErrorState
import androidx.compose.foundation.interaction.MutableInteractionSource
import io.github.bruno0416.motion.MotionRole
import io.github.bruno0416.motion.pressFeedback
import io.github.bruno0416.motion.rememberItemMotion

/**
 * Collections section of the Library (the `collectionsContent` slot of `LibraryRoute`): cover
 * grid, "New collection" button, create / rename / delete dialogs.
 */
@Composable
fun CollectionsRoute(
    container: AppContainer,
    onOpenCollection: (id: Long, name: String) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val viewModel: CollectionsViewModel = viewModel(
        factory = viewModelFactory { initializer { CollectionsViewModel(container.collectionsRepository) } },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val failed = stringResource(R.string.collections_action_failed)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { if (it is CollectionsEvent.Failed) snackbar.showSnackbar(failed) }
    }
    Box(modifier = modifier.fillMaxSize()) {
        CollectionsContent(
            state = state,
            onOpen = { onOpenCollection(it.id, it.name) },
            onNew = viewModel::startCreate,
            onRename = viewModel::startRename,
            onDelete = viewModel::askDelete,
            onRetry = viewModel::refresh,
            contentPadding = contentPadding,
        )
        if (state.collections.isNotEmpty()) {
            ExtendedFloatingActionButton(
                onClick = viewModel::startCreate,
                icon = { Icon(AppIcons.Add.regular, contentDescription = null) },
                text = { Text(stringResource(R.string.collections_new_action)) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(contentPadding)
                    .padding(Dimens.screenMargin),
            )
        }
        SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter).padding(contentPadding))
    }
    state.form?.let { form ->
        CollectionNameDialog(
            form = form,
            onTextChange = viewModel::editName,
            onConfirm = viewModel::submitForm,
            onDismiss = viewModel::dismissForm,
        )
    }
    state.deleting?.let { folder ->
        DeleteCollectionDialog(
            name = folder.name,
            itemCount = folder.itemCount,
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::dismissDelete,
        )
    }
}

@Composable
fun CollectionsContent(
    state: CollectionsUiState,
    onOpen: (Folder) -> Unit,
    onNew: () -> Unit,
    onRename: (Folder) -> Unit,
    onDelete: (Folder) -> Unit,
    onRetry: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        when {
            state.loading -> AppLoadingIndicator(modifier = Modifier.align(Alignment.Center))
            state.error != null -> ErrorState(kind = state.error.toErrorUiKind(), onRetry = onRetry, modifier = Modifier.align(Alignment.Center))
            state.collections.isEmpty() -> EmptyState(
                icon = AppIcons.Folder,
                art = StateArt.Collections,
                title = stringResource(R.string.collections_empty_title),
                body = stringResource(R.string.collections_empty_body),
                modifier = Modifier.align(Alignment.Center).padding(contentPadding),
                action = { Button(onClick = onNew) { Text(stringResource(R.string.collections_new_action)) } },
            )
            else -> CollectionsGrid(state, contentPadding, onOpen, onRename, onDelete, onNew)
        }
    }
}

/** The collections and the "new" tile; created and deleted collections fade, the rest reflow. */
@Composable
private fun CollectionsGrid(
    state: CollectionsUiState,
    contentPadding: PaddingValues,
    onOpen: (Folder) -> Unit,
    onRename: (Folder) -> Unit,
    onDelete: (Folder) -> Unit,
    onNew: () -> Unit,
) {
    val itemMotion = rememberItemMotion(MotionRole.Spatial)
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Dimens.screenMargin,
            end = Dimens.screenMargin,
            top = Dimens.space8,
            bottom = contentPadding.calculateBottomPadding() + FabClearance,
        ),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space16),
        verticalArrangement = Arrangement.spacedBy(Dimens.space16),
    ) {
        items(state.collections, key = { it.id }) { folder ->
            CollectionCard(
                folder = folder,
                onClick = { onOpen(folder) },
                onRename = { onRename(folder) },
                onDelete = { onDelete(folder) },
                modifier = Modifier.animateItem(itemMotion.fadeIn, itemMotion.placement, itemMotion.fadeOut),
            )
        }
        item(key = "new", span = { GridItemSpan(1) }) {
            NewCollectionTile(
                onClick = onNew,
                modifier = Modifier.animateItem(itemMotion.fadeIn, itemMotion.placement, itemMotion.fadeOut),
            )
        }
    }
}

@Composable
private fun NewCollectionTile(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(Radii.xl),
        color = AppTheme.colors.skeleton,
        interactionSource = interactionSource,
        // Same press response as the collection cards (Press motion role).
        modifier = modifier.aspectRatio(1f).pressFeedback(interactionSource),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = AppIcons.Collections.regular,
                contentDescription = stringResource(R.string.collections_new_action),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dimens.iconFolderCard),
            )
        }
    }
}

private val FabClearance = Dimens.space64 + Dimens.space32
