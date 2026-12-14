package io.github.bruno0416.app.features.library.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bruno0416.app.R
import io.github.bruno0416.app.shared.components.revealItem
import io.github.bruno0416.app.shared.sequence.WallpaperSequence
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.LibraryItem
import io.github.bruno0416.app.core.model.LibrarySort
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.library.presentation.state.FavoritesEvent
import io.github.bruno0416.app.features.library.presentation.state.FavoritesUiState
import io.github.bruno0416.app.features.library.presentation.state.FavoritesViewModel
import io.github.bruno0416.app.shared.errors.toErrorUiKind
import io.github.bruno0416.app.shared.components.LibraryWallpaperGrid
import io.github.bruno0416.app.shared.components.AppLoadingIndicator
import io.github.bruno0416.app.shared.components.EmptyState
import io.github.bruno0416.app.shared.components.StateArt
import io.github.bruno0416.app.shared.components.ErrorState

/** Favourites section of the Library: newest-first grid, unfavourite with Undo. */
@Composable
fun FavoritesTab(
    viewModel: FavoritesViewModel,
    snackbarHostState: SnackbarHostState,
    onOpenWallpaper: (WallpaperSummary, WallpaperSequence?) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val gridState = rememberLazyStaggeredGridState()
    LaunchedEffect(viewModel, gridState) {
        // The grid's first item is the sort header, so item i sits at grid index i + 1.
        viewModel.revealRequests.collect { gridState.revealItem(it + 1) }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val removedMessage = stringResource(R.string.library_removed_from_favourites)
    val undoLabel = stringResource(R.string.library_undo)
    val failedMessage = stringResource(R.string.library_action_failed)
    val currentViewModel by rememberUpdatedState(viewModel)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is FavoritesEvent.Removed -> {
                    val result = snackbarHostState.showSnackbar(
                        message = removedMessage,
                        actionLabel = undoLabel,
                        withDismissAction = true,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) currentViewModel.undo()
                }
                is FavoritesEvent.Failed -> snackbarHostState.showSnackbar(failedMessage)
            }
        }
    }
    FavoritesContent(
        state = state,
        onOpenWallpaper = { summary -> onOpenWallpaper(summary, viewModel.sequence) },
        gridState = gridState,
        onUnfavourite = viewModel::unfavourite,
        onToggleSort = viewModel::toggleSort,
        onLoadMore = viewModel::loadMore,
        onRetry = viewModel::refresh,
        contentPadding = contentPadding,
        modifier = modifier,
    )
}

@Composable
fun FavoritesContent(
    state: FavoritesUiState,
    onOpenWallpaper: (WallpaperSummary) -> Unit,
    /** Returns whether the tap was accepted. */
    onUnfavourite: (LibraryItem) -> Boolean,
    onToggleSort: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    gridState: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
) {
    Box(modifier = modifier.fillMaxSize()) {
        when {
            state.loading -> AppLoadingIndicator(modifier = Modifier.align(Alignment.Center))
            state.error != null -> ErrorState(
                kind = state.error.toErrorUiKind(),
                onRetry = onRetry,
                modifier = Modifier.align(Alignment.Center),
            )
            state.items.isEmpty() -> EmptyState(
                icon = AppIcons.Favourite,
                art = StateArt.Favourites,
                title = stringResource(R.string.library_empty_title),
                body = stringResource(R.string.library_empty_body),
                modifier = Modifier.align(Alignment.Center).padding(contentPadding),
            )
            else -> LibraryWallpaperGrid(
                items = state.items,
                density = state.density,
                providerNames = state.providerNames,
                onOpen = onOpenWallpaper,
                state = gridState,
                onFavourite = onUnfavourite,
                onLoadMore = onLoadMore,
                contentPadding = contentPadding,
                header = { SortHeader(state, onToggleSort) },
            )
        }
    }
}

@Composable
private fun SortHeader(state: FavoritesUiState, onToggleSort: () -> Unit) {
    val order = stringResource(
        if (state.sort == LibrarySort.NewestFirst) R.string.library_sort_newest else R.string.library_sort_oldest,
    )
    val summary = if (state.endReached) {
        stringResource(R.string.library_summary, pluralStringResource(R.plurals.library_wallpapers_count, state.items.size, state.items.size), order)
    } else {
        order.replaceFirstChar { it.uppercase() }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = Dimens.space4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        IconButton(onClick = onToggleSort) {
            Icon(AppIcons.Sort.regular, contentDescription = stringResource(R.string.library_sort_change))
        }
    }
}
