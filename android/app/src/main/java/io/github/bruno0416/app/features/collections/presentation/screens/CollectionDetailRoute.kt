package io.github.bruno0416.app.features.collections.presentation.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.bootstrap.AppContainer
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.Radii
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.collections.presentation.state.CollectionDetailEvent
import io.github.bruno0416.app.features.collections.presentation.state.CollectionDetailUiState
import io.github.bruno0416.app.features.collections.presentation.state.CollectionDetailViewModel
import io.github.bruno0416.app.features.collections.presentation.widgets.CollectionNameDialog
import io.github.bruno0416.app.features.collections.presentation.widgets.DeleteCollectionDialog
import io.github.bruno0416.app.shared.components.AppLoadingIndicator
import io.github.bruno0416.app.shared.components.AppModalBottomSheet
import io.github.bruno0416.app.shared.components.EmptyState
import io.github.bruno0416.app.shared.components.StateArt
import io.github.bruno0416.app.shared.components.ErrorState
import io.github.bruno0416.app.shared.components.ExpressiveListSection
import io.github.bruno0416.app.shared.components.HeroKeys
import io.github.bruno0416.app.shared.components.LibraryWallpaperGrid
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenu
import io.github.bruno0416.app.shared.components.menu.ExpressiveMenuItem
import io.github.bruno0416.app.shared.components.menu.MenuItemPosition
import io.github.bruno0416.app.shared.components.menu.menuAnchorSemantics
import io.github.bruno0416.app.shared.components.menu.menuAnchorStateDescription
import io.github.bruno0416.app.shared.components.revealItem
import io.github.bruno0416.app.shared.errors.toErrorUiKind
import io.github.bruno0416.app.shared.sequence.WallpaperSequence
import io.github.bruno0416.motion.MotionTransitions
import io.github.bruno0416.motion.heroBounds

/** Wallpapers of one collection, with rename, delete and remove-item. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionDetailRoute(
    container: AppContainer,
    folderId: Long,
    name: String,
    onBack: () -> Unit,
    onOpenWallpaper: (WallpaperSummary, WallpaperSequence?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: CollectionDetailViewModel = viewModel(
        key = "collection-$folderId",
        factory = viewModelFactory {
            initializer {
                CollectionDetailViewModel(folderId, name, container.collectionsRepository, container.providerNames, container.preferencesRepository)
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    val removedText = stringResource(R.string.collections_item_removed)
    val undo = stringResource(R.string.library_undo)
    val failed = stringResource(R.string.collections_action_failed)
    val gridState = rememberLazyStaggeredGridState()
    LaunchedEffect(viewModel, gridState) {
        // The grid's first item is the summary header, so item i sits at grid index i + 1.
        viewModel.revealRequests.collect { gridState.revealItem(it + 1) }
    }
    val currentViewModel by rememberUpdatedState(viewModel)
    val currentOnBack by rememberUpdatedState(onBack)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is CollectionDetailEvent.Removed -> {
                    val result = snackbar.showSnackbar(removedText, actionLabel = undo, withDismissAction = true, duration = SnackbarDuration.Long)
                    if (result == SnackbarResult.ActionPerformed) currentViewModel.undoRemove()
                }
                is CollectionDetailEvent.Failed -> snackbar.showSnackbar(failed)
                CollectionDetailEvent.Deleted -> currentOnBack()
            }
        }
    }

    var menuOpen by remember { mutableStateOf(false) }
    Scaffold(
        modifier = modifier.heroBounds(
            key = HeroKeys.collection(folderId),
            spec = MotionTransitions.collectionHero(),
            cornerRadius = 0.dp,
            counterpartCornerRadius = Radii.xl,
        ),
        topBar = {
            TopAppBar(
                title = { Text(state.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.Back.regular, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    Box {
                        IconButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier.menuAnchorSemantics(menuOpen, menuAnchorStateDescription(menuOpen)) { menuOpen = it },
                        ) {
                            Icon(AppIcons.More.regular, contentDescription = stringResource(R.string.collections_more))
                        }
                        ExpressiveMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            ExpressiveMenuItem(
                                text = stringResource(R.string.collections_rename_action),
                                onClick = { menuOpen = false; viewModel.startRename() },
                                position = MenuItemPosition.First,
                                leadingIcon = AppIcons.Edit.regular,
                            )
                            ExpressiveMenuItem(
                                text = stringResource(R.string.common_delete),
                                onClick = { menuOpen = false; viewModel.askDelete() },
                                position = MenuItemPosition.Last,
                                leadingIcon = AppIcons.Delete.regular,
                                destructive = true,
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        CollectionDetailContent(
            state = state,
            onOpenWallpaper = { summary -> onOpenWallpaper(summary, viewModel.sequence) },
            gridState = gridState,
            onToggleFavorite = viewModel::toggleFavorite,
            onLongClick = viewModel::openActions,
            onLoadMore = viewModel::loadMore,
            onRetry = viewModel::refresh,
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
            // The top inset is already applied above; the grid must not add it twice.
            bottomPadding = PaddingValues(bottom = padding.calculateBottomPadding()),
        )
    }

    state.form?.let { form ->
        CollectionNameDialog(form, viewModel::editName, viewModel::submitRename, viewModel::dismissForm)
    }
    if (state.confirmDelete) {
        DeleteCollectionDialog(state.name, state.items.size.takeIf { state.endReached }, viewModel::confirmDelete, viewModel::dismissDelete)
    }
    state.actionsFor?.let { item ->
        AppModalBottomSheet(onDismissRequest = viewModel::dismissActions) {
            ExpressiveListSection(title = null, modifier = Modifier.padding(horizontal = Dimens.screenMargin).padding(bottom = Dimens.space24)) {
                item(
                    headline = resources.getString(R.string.collections_remove_item),
                    leadingIcon = AppIcons.Delete,
                    onClick = { viewModel.removeItem(item) },
                )
            }
        }
    }
}

@Composable
fun CollectionDetailContent(
    state: CollectionDetailUiState,
    onOpenWallpaper: (WallpaperSummary) -> Unit,
    /** Returns whether the tap was accepted (false while that item is still saving). */
    onToggleFavorite: (io.github.bruno0416.app.core.model.LibraryItem) -> Boolean,
    onLongClick: (io.github.bruno0416.app.core.model.LibraryItem) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier,
    gridState: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
) {
    Box(modifier = modifier.fillMaxSize()) {
        when {
            state.loading -> AppLoadingIndicator(modifier = Modifier.align(Alignment.Center))
            state.error != null -> ErrorState(kind = state.error.toErrorUiKind(), onRetry = onRetry, modifier = Modifier.align(Alignment.Center))
            state.items.isEmpty() -> EmptyState(
                icon = AppIcons.Folder,
                art = StateArt.Collections,
                title = stringResource(R.string.collections_detail_empty_title),
                body = stringResource(R.string.collections_detail_empty_body),
                modifier = Modifier.align(Alignment.Center).padding(bottomPadding),
            )
            else -> LibraryWallpaperGrid(
                items = state.items,
                density = state.density,
                providerNames = state.providerNames,
                onOpen = onOpenWallpaper,
                state = gridState,
                onFavourite = onToggleFavorite,
                onLongClick = onLongClick,
                onLoadMore = onLoadMore,
                heroOrigin = HeroKeys.originOfCollection(state.folderId),
                contentPadding = bottomPadding,
                header = { DetailSummary(state) },
            )
        }
    }
}

@Composable
private fun DetailSummary(state: CollectionDetailUiState) {
    val count = pluralStringResource(R.plurals.library_wallpapers_count, state.items.size, state.items.size)
    val providers = state.items.map { it.summary.key.providerId }.distinct()
    val text = when {
        !state.endReached || providers.isEmpty() -> if (state.endReached) count else ""
        providers.size == 1 -> stringResource(R.string.collections_summary_one_provider, count, state.providerNames[providers[0]] ?: providers[0])
        else -> stringResource(R.string.collections_summary_many_providers, count, providers.size)
    }
    if (text.isNotEmpty()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = Dimens.space8),
        )
    }
}
