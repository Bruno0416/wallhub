package io.github.bruno0416.app.features.explore.presentation.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bruno0416.app.R
import io.github.bruno0416.app.shared.components.revealItem
import io.github.bruno0416.app.shared.sequence.WallpaperSequence
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.explore.presentation.component.ExploreHeaderMetrics
import io.github.bruno0416.app.features.explore.presentation.component.HiddenTagsNoticeSlot
import io.github.bruno0416.app.features.explore.presentation.component.RestoreExploreScroll
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.features.explore.presentation.component.rememberExploreHeaderState
import io.github.bruno0416.app.features.explore.presentation.state.ExploreEffect
import io.github.bruno0416.app.features.explore.presentation.state.ExploreReselect
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import io.github.bruno0416.app.features.explore.presentation.viewmodel.ExploreViewModel

/**
 * Entry point of the Explore tab. It knows no routes: navigation arrives as callbacks.
 *
 * @param onOpenProviderSettings opens a provider's settings (to set up or fix its API key).
 * @param viewModelFactory builds the [ExploreViewModel] (the composition root provides it).
 * @param bottomInset space at the bottom covered by the root chrome (navigation bar and system bar).
 * @param onOpenSearch receives the current query and the display name of its exact tag, if any.
 * @param pendingTagName display name of [pendingSearch]'s exact tag, if any.
 * @param hiddenTagsNotice the hidden-tags notice from the app shell; null shows none.
 * @param reselect a pending tap on the already selected Explore tab: its id and whether it may
 * open the search form; answered once, then reported through [onReselectHandled].
 * @param onSearchActiveChanged reports whether an applied search is shown (for the tab's label).
 */
@Composable
fun ExploreRoute(
    viewModelFactory: ViewModelProvider.Factory,
    onOpenDrawer: () -> Unit,
    onOpenSearch: (current: SearchQuery, tagName: String?) -> Unit,
    onOpenWallpaper: (WallpaperSummary, WallpaperSequence?) -> Unit,
    onOpenProviderSettings: (ProviderId) -> Unit,
    bottomInset: Dp,
    modifier: Modifier = Modifier,
    pendingSearch: SearchQuery? = null,
    pendingTagName: String? = null,
    onPendingSearchConsumed: () -> Unit = {},
    hiddenTagsNotice: HiddenTagsNoticeSlot? = null,
    reselect: Pair<Long, Boolean>? = null,
    onReselectHandled: (Long) -> Unit = {},
    onSearchActiveChanged: (Boolean) -> Unit = {},
) {
    val viewModel: ExploreViewModel = viewModel(factory = viewModelFactory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val gridState = rememberLazyStaggeredGridState()
    RestoreExploreScroll(
        gridState = gridState,
        itemCount = state.items.size,
        endReached = state.paging == PagingStatus.EndReached || state.paging == PagingStatus.PageCapReached ||
            state.paging == PagingStatus.RefinementPaused,
        loadMore = viewModel::loadMore,
    )
    val collapsiblePx = with(LocalDensity.current) { ExploreHeaderMetrics.collapsible.toPx() }
    val headerState = rememberExploreHeaderState(collapsiblePx)
    val snackbarHost = remember { SnackbarHostState() }
    val resources = LocalContext.current.resources

    LaunchedEffect(viewModel, pendingSearch) {
        if (pendingSearch != null) {
            viewModel.submitSearch(pendingSearch, pendingTagName)
            onPendingSearchConsumed()
        }
    }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(viewModel, reselect) {
        val (id, mayOpenSearch) = reselect ?: return@LaunchedEffect
        when (viewModel.reselect(mayOpenSearch)) {
            ExploreReselect.OpenSearch -> onOpenSearch(viewModel.state.value.query, viewModel.state.value.tagLabel)
            ExploreReselect.ReturnedHome -> {
                keyboard?.hide()
                focusManager.clearFocus()
            }
            ExploreReselect.Ignored -> Unit
        }
        onReselectHandled(id)
    }
    val searchActive = state.searchActive
    LaunchedEffect(searchActive) { onSearchActiveChanged(searchActive) }
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshLocalState()
        // While covered (viewer, settings) a hidden-tags change waits until Explore shows again.
        onPauseOrDispose { viewModel.onHidden() }
    }
    // Leaving the screen (or the app) saves the query and the first visible anchor, so a return
    // after process death reopens at the same place.
    LifecycleStartEffect(viewModel) {
        onStopOrDispose { viewModel.persistCurrentSession() }
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ExploreEffect.FavouriteFailed ->
                    snackbarHost.showSnackbar(resources.getString(R.string.explore_favourite_failed))
                ExploreEffect.ScrollToTop -> {
                    headerState.expand()
                    gridState.scrollToItem(0)
                }
                is ExploreEffect.ScrollToItem -> gridState.revealItem(effect.index)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        ExploreScreen(
            state = state,
            gridState = gridState,
            headerState = headerState,
            bottomInset = bottomInset,
            actions = ExploreActions(
                onOpenDrawer = onOpenDrawer,
                onOpenSearch = { onOpenSearch(state.query, state.tagLabel) },
                onOpenWallpaper = { summary -> onOpenWallpaper(summary, viewModel.sequence) },
                onToggleFavourite = viewModel::toggleFavourite,
                onSelectSort = viewModel::selectSort,
                onSelectTimeRange = viewModel::selectTimeRange,
                onToggleCategory = viewModel::toggleCategory,
                onRetry = viewModel::retry,
                onResetFilters = viewModel::resetFilters,
                onLoadMore = viewModel::loadMore,
                onSelectOrientation = viewModel::selectOrientation,
                onSelectMinResolution = viewModel::selectMinResolution,
                onSelectColour = viewModel::selectColour,
                colourResolver = viewModel.colourResolver,
                onSelectCatalog = viewModel::selectCatalog,
                onShuffle = viewModel::shuffle,
                onOpenProviderSettings = { state.provider?.descriptor?.id?.let(onOpenProviderSettings) },
                onFirstVisibleIndex = viewModel::onFirstVisibleIndex,
            ),
            hiddenTagsNotice = hiddenTagsNotice,
        )
        SnackbarHost(
            hostState = snackbarHost,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 8.dp),
        )
    }
}
