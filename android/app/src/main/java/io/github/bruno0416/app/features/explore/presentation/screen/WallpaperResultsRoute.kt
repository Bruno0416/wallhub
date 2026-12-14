package io.github.bruno0416.app.features.explore.presentation.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.explore.domain.ResultsMode
import io.github.bruno0416.app.features.explore.domain.colourIsRefinement
import io.github.bruno0416.app.features.explore.domain.criterion
import io.github.bruno0416.app.features.explore.domain.paletteIsRefinement
import io.github.bruno0416.app.features.explore.domain.resultsMode
import io.github.bruno0416.app.features.explore.presentation.component.ApiKeySetupState
import io.github.bruno0416.app.features.explore.presentation.component.CriterionChip
import io.github.bruno0416.app.features.explore.presentation.component.ExploreLoadError
import io.github.bruno0416.app.features.explore.presentation.component.ExploreMessage
import io.github.bruno0416.app.features.explore.presentation.component.FeedGrid
import io.github.bruno0416.app.features.explore.presentation.component.FeedHiddenTagsNotice
import io.github.bruno0416.app.features.explore.presentation.component.HiddenTagsNoticeSlot
import io.github.bruno0416.app.features.explore.presentation.component.QuickFilterActions
import io.github.bruno0416.app.features.explore.presentation.component.QuickFilters
import io.github.bruno0416.app.features.explore.presentation.component.RefinementPausedActions
import io.github.bruno0416.app.features.explore.presentation.state.ExploreEffect
import io.github.bruno0416.app.features.explore.presentation.state.ExploreUiState
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.features.explore.presentation.viewmodel.ResultsViewModel
import io.github.bruno0416.app.shared.components.revealItem
import io.github.bruno0416.app.shared.sequence.WallpaperSequence

/** Hero scope of the Results tiles (Explore's tiles use their own, so keys never collide). */
const val RESULTS_HERO_ORIGIN: String = "results"

/**
 * Wallpapers of one search criterion (a tag, a colour, a palette, "similar to") of one provider, in
 * Explore's grid with Explore's quick filters: only the filters the criterion's mode can combine
 * with on this provider are offered (see `ResultsFilterMatrix`). It knows no routes: navigation
 * arrives as callbacks.
 *
 * @param viewModelFactory builds the [ResultsViewModel] (the composition root provides it).
 * @param title what the results are of (a tag name, "Similar wallpapers", a colour...).
 * @param heroOrigin hero scope of the tiles; distinct per kind of results so stacked screens never
 * share a shared-element key.
 * @param hiddenTagsNotice the hidden-tags notice from the app shell; null shows none.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpaperResultsRoute(
    viewModelFactory: ViewModelProvider.Factory,
    title: String,
    onBack: () -> Unit,
    onOpenWallpaper: (WallpaperSummary, WallpaperSequence?) -> Unit,
    modifier: Modifier = Modifier,
    onOpenProviderSettings: (() -> Unit)? = null,
    heroOrigin: String = RESULTS_HERO_ORIGIN,
    hiddenTagsNotice: HiddenTagsNoticeSlot? = null,
) {
    val viewModel: ResultsViewModel = viewModel(factory = viewModelFactory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val gridState = rememberLazyStaggeredGridState()
    val snackbarHost = remember { SnackbarHostState() }
    val resources = LocalContext.current.resources

    LifecycleResumeEffect(viewModel) {
        viewModel.refreshLocalState()
        // While covered (viewer, settings) a hidden-tags change waits until the grid shows again.
        onPauseOrDispose { viewModel.onHidden() }
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ExploreEffect.FavouriteFailed -> snackbarHost.showSnackbar(resources.getString(R.string.explore_favourite_failed))
                ExploreEffect.ScrollToTop -> gridState.scrollToItem(0)
                is ExploreEffect.ScrollToItem -> gridState.revealItem(effect.index)
            }
        }
    }

    val sameCriterion = state.query.criterion == viewModel.initialQuery.criterion
    Scaffold(
        modifier = modifier,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(resultsTitle(state, title, sameCriterion), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(AppIcons.Back.regular, contentDescription = stringResource(R.string.common_back))
                        }
                    },
                )
                ResultsFilterRow(state = state, viewModel = viewModel, criterionTitle = title.takeIf { sameCriterion })
            }
        },
        snackbarHost = { SnackbarHost(snackbarHost) },
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            val paging = state.paging
            val initialError = (paging as? PagingStatus.Error)?.takeIf { it.initial }
            when {
                // The key is the answer, not a retry (as in Explore): no key for a provider that
                // requires one, or the provider answered that the user's key is needed.
                state.showsKeySetup && onOpenProviderSettings != null -> ApiKeySetupState(
                    providerName = state.provider?.descriptor?.displayName.orEmpty(),
                    onOpenSettings = onOpenProviderSettings,
                    account = state.needsAccount,
                )
                initialError != null -> ExploreLoadError(
                    error = initialError,
                    onRetry = viewModel::retry,
                    onOpenProviderSettings = onOpenProviderSettings,
                )
                state.isEmptyResult -> {
                    // Filters narrowed the criterion: undo them first; the criterion alone: go back.
                    val filtered = state.query != viewModel.initialQuery
                    ExploreMessage(
                        icon = AppIcons.Search,
                        title = stringResource(R.string.explore_empty_title),
                        body = stringResource(if (filtered) R.string.explore_empty_body else R.string.explore_results_empty_body),
                        actionLabel = stringResource(if (filtered) R.string.explore_empty_action else R.string.common_back),
                        onAction = if (filtered) viewModel::resetFilters else onBack,
                    )
                }
                else -> ResultsGrid(state = state, viewModel = viewModel, gridState = gridState, heroOrigin = heroOrigin, onOpenWallpaper = onOpenWallpaper)
            }
            FeedHiddenTagsNotice(
                slot = hiddenTagsNotice,
                status = state.exclusions.takeIf { initialError == null },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + Dimens.space8),
            )
        }
    }
}

/** The screen title: the caller's while the criterion is the one it opened with, else the new criterion. */
@Composable
private fun resultsTitle(state: ExploreUiState, title: String, sameCriterion: Boolean): String {
    if (sameCriterion) return title
    val query = state.query
    return when {
        query.palette.isNotEmpty() ->
            pluralStringResource(R.plurals.catalog_results_palette_title, query.palette.size, query.palette.size)
        query.color != null -> "#%06X".format(query.color and 0xFFFFFF)
        else -> state.provider?.descriptor?.displayName.orEmpty()
    }
}

/**
 * The quick filters of the results, led by the exact tag or "similar to" criterion as a removable
 * chip (removing it browses the provider with the same filters). Nothing until the provider is
 * known, and nothing while its key is missing.
 */
@Composable
private fun ResultsFilterRow(state: ExploreUiState, viewModel: ResultsViewModel, criterionTitle: String?) {
    val caps = state.capabilities ?: return
    if (state.showsKeySetup) return
    val mode = state.query.resultsMode()
    val criterionLabel = when (mode) {
        ResultsMode.TagId -> stringResource(R.string.explore_results_tag_chip, criterionTitle ?: stringResource(R.string.explore_tag_unnamed))
        ResultsMode.Similar -> stringResource(R.string.explore_results_similar_chip)
        else -> null
    }
    QuickFilters(
        query = state.query,
        capabilities = caps,
        hasScreen = state.queryDefaults.screen != null,
        actions = QuickFilterActions(
            onSort = viewModel::selectSort,
            onTimeRange = viewModel::selectTimeRange,
            onCategory = viewModel::toggleCategory,
            onOrientation = viewModel::selectOrientation,
            onMinResolution = viewModel::selectMinResolution,
            onColour = viewModel::selectColour,
            colourResolver = viewModel.colourResolver,
            onCatalog = viewModel::selectCatalog,
        ),
        providerName = state.provider?.descriptor?.displayName.orEmpty(),
        filters = state.allowedFilters,
        criterion = criterionLabel?.let { label ->
            {
                CriterionChip(
                    label = label,
                    icon = if (mode == ResultsMode.TagId) AppIcons.Tag.regular else AppIcons.Image.regular,
                    onRemove = viewModel::removeCriterion,
                )
            }
        },
        modifier = Modifier.padding(bottom = Dimens.space8),
    )
}

@Composable
private fun ResultsGrid(
    state: ExploreUiState,
    viewModel: ResultsViewModel,
    gridState: androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState,
    heroOrigin: String,
    onOpenWallpaper: (WallpaperSummary, WallpaperSequence?) -> Unit,
) {
    val caps = state.capabilities
    val refinement = caps != null && (
        (colourIsRefinement(caps) && state.query.color != null) ||
            (paletteIsRefinement(caps) && state.query.palette.isNotEmpty())
        )
    val noteHeight = if (refinement) RefinementNoteHeight else Dimens.space8
    FeedGrid(
        items = state.items,
        favourites = state.favourites,
        density = state.density,
        paging = state.paging,
        gridState = gridState,
        contentPadding = PaddingValues(
            start = Dimens.screenMargin,
            end = Dimens.screenMargin,
            top = noteHeight,
            bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + Dimens.space8,
        ),
        onOpen = { summary -> onOpenWallpaper(summary, viewModel.sequence) },
        onToggleFavourite = viewModel::toggleFavourite,
        onRetry = viewModel::retry,
        onLoadMore = viewModel::loadMore,
        onShuffle = if (state.isSingleBatchRandom) viewModel::shuffle else null,
        heroOrigin = heroOrigin,
        // Local filters (fit, colour, hidden tags) emptied the scanned pages: the user scans on or relaxes them.
        pausedActions = RefinementPausedActions(
            onRelaxFit = if (state.query.fit != null) {
                { viewModel.selectOrientation(DefaultOrientation.Portrait) }
            } else {
                null
            },
            onResetFilters = if (state.query != viewModel.initialQuery) viewModel::resetFilters else null,
        ),
    )
    if (refinement) RefinementNote(colour = state.query.color ?: state.query.palette.firstOrNull())
}

private val RefinementNoteHeight = Dimens.space48

/** Says honestly that a colour on this provider only narrows the results already loaded. */
@Composable
private fun RefinementNote(colour: Int?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.screenMargin).padding(top = Dimens.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (colour != null) {
            Box(
                modifier = Modifier
                    .size(Dimens.iconSmall)
                    .clip(CircleShape)
                    .background(Color(0xFF000000.toInt() or colour)),
            )
        }
        Text(
            text = stringResource(R.string.explore_results_refines_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = Dimens.space8),
        )
    }
}
