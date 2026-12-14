package io.github.bruno0416.app.features.explore.presentation.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.Resolution
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TimeRange
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.explore.domain.emptyNeedsWiderOrientation
import io.github.bruno0416.app.features.explore.domain.searchSummary
import io.github.bruno0416.app.features.explore.presentation.component.ExploreHeader
import io.github.bruno0416.app.features.explore.presentation.component.ExploreHeaderMetrics
import io.github.bruno0416.app.features.explore.presentation.component.ExploreHeaderState
import io.github.bruno0416.app.features.explore.presentation.component.ExploreLoadError
import io.github.bruno0416.app.features.explore.presentation.component.ExploreMessage
import io.github.bruno0416.app.features.explore.presentation.component.ApiKeySetupState
import io.github.bruno0416.app.features.explore.presentation.component.FeedGrid
import io.github.bruno0416.app.features.explore.presentation.component.FeedHiddenTagsNotice
import io.github.bruno0416.app.features.explore.presentation.component.HiddenTagsNoticeSlot
import androidx.compose.ui.Alignment
import io.github.bruno0416.app.features.explore.presentation.component.QuickFilterActions
import io.github.bruno0416.app.features.explore.presentation.component.QuickFilters
import io.github.bruno0416.app.features.explore.presentation.component.RefinementPausedActions
import io.github.bruno0416.app.features.explore.presentation.state.ExploreUiState
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.shared.colorpicker.NearestColourResolver
import io.github.bruno0416.app.shared.components.HeroKeys
import io.github.bruno0416.motion.ShimmerHost

/** User intents of the Explore screen (plain callbacks; the route maps them to the ViewModel). */
data class ExploreActions(
    val onOpenDrawer: () -> Unit,
    val onOpenSearch: () -> Unit,
    val onOpenWallpaper: (WallpaperSummary) -> Unit,
    val onToggleFavourite: (WallpaperSummary) -> Boolean,
    val onSelectSort: (SortKey) -> Unit,
    val onSelectTimeRange: (TimeRange) -> Unit,
    val onToggleCategory: (WallpaperCategory) -> Unit,
    val onRetry: () -> Unit,
    val onResetFilters: () -> Unit,
    val onLoadMore: () -> Unit,
    val onSelectOrientation: (DefaultOrientation) -> Unit = {},
    val onSelectMinResolution: (Resolution?) -> Unit = {},
    val onSelectColour: (Int?) -> Unit = {},
    val colourResolver: NearestColourResolver = { null },
    val onSelectCatalog: (Catalog) -> Unit = {},
    val onShuffle: () -> Unit = {},
    val onOpenProviderSettings: () -> Unit = {},
    val onFirstVisibleIndex: (Int) -> Unit = {},
)

/**
 * Explore content: collapsing header over a staggered grid. Pure function of [state]: no
 * ViewModel, no bridge. [bottomInset] is the space the root chrome (navigation bar) covers.
 */
@Composable
fun ExploreScreen(
    state: ExploreUiState,
    gridState: LazyStaggeredGridState,
    headerState: ExploreHeaderState,
    bottomInset: Dp,
    actions: ExploreActions,
    modifier: Modifier = Modifier,
    hiddenTagsNotice: HiddenTagsNoticeSlot? = null,
) {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val headerHeight = statusTop + ExploreHeaderMetrics.expanded
    val capabilities = state.capabilities
    val paging = state.paging
    val initialError = (paging as? PagingStatus.Error)?.takeIf { it.initial }
    val showGrid = initialError == null && !state.isEmptyResult && !state.needsApiKey

    // First page of tiles on screen: lets `am start -W` / logcat `Fully drawn` measure time to content.
    ReportDrawnWhen { state.items.isNotEmpty() }
    Box(modifier = modifier.fillMaxSize()) {
        if (showGrid) {
            ShimmerHost(active = paging == PagingStatus.LoadingFirst || paging == PagingStatus.Scanning) {
                FeedGrid(
                    items = state.items,
                    favourites = state.favourites,
                    density = state.density,
                    paging = paging,
                    gridState = gridState,
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = headerHeight,
                        bottom = bottomInset + 8.dp,
                    ),
                    onOpen = actions.onOpenWallpaper,
                    onToggleFavourite = actions.onToggleFavourite,
                    onRetry = actions.onRetry,
                    onLoadMore = actions.onLoadMore,
                    onShuffle = actions.onShuffle.takeIf { state.isSingleBatchRandom },
                    onFirstVisibleIndex = actions.onFirstVisibleIndex,
                    heroOrigin = HeroKeys.ORIGIN_EXPLORE,
                    pausedActions = RefinementPausedActions(
                        onRelaxFit = if (state.query.fit != null) {
                            { actions.onSelectOrientation(DefaultOrientation.Portrait) }
                        } else {
                            null
                        },
                        onResetFilters = actions.onResetFilters,
                    ),
                    modifier = Modifier.nestedScroll(headerState.connection),
                )
            }
        } else {
            // Extra bottom space lifts the centred message to the optical centre used in Figma.
            val topPadding = Modifier.padding(top = headerHeight, bottom = bottomInset + MessageLift)
            if (state.needsApiKey) {
                ApiKeySetupState(
                    providerName = state.provider?.descriptor?.displayName.orEmpty(),
                    onOpenSettings = actions.onOpenProviderSettings,
                    modifier = topPadding,
                    account = state.needsAccount,
                )
            } else if (initialError != null) {
                ExploreLoadError(
                    error = initialError,
                    onRetry = actions.onRetry,
                    onOpenProviderSettings = actions.onOpenProviderSettings,
                    modifier = topPadding,
                )
            } else {
                // Never a dead end: when the defaults themselves leave nothing (an orientation the
                // catalogue lacks), widen the orientation instead of "resetting" to the same query.
                val widenOrientation = capabilities != null && emptyNeedsWiderOrientation(state.query, capabilities, state.queryDefaults)
                ExploreMessage(
                    icon = AppIcons.Search,
                    title = stringResource(R.string.explore_empty_title),
                    body = stringResource(R.string.explore_empty_body),
                    actionLabel = stringResource(
                        if (widenOrientation) R.string.catalog_empty_show_all_orientations else R.string.explore_empty_action,
                    ),
                    onAction = if (widenOrientation) {
                        { actions.onSelectOrientation(DefaultOrientation.Any) }
                    } else {
                        actions.onResetFilters
                    },
                    modifier = topPadding,
                )
            }
        }
        FeedHiddenTagsNotice(
            slot = hiddenTagsNotice,
            status = state.exclusions.takeIf { showGrid },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + Dimens.space8),
        )
        val tagText = state.query.tagId?.let { state.tagLabel ?: stringResource(R.string.explore_tag_unnamed) }
        val search = state.query.searchSummary(tagText)
        val title = state.provider?.descriptor?.displayName.orEmpty()
        ExploreHeader(
            title = title,
            search = search,
            onClearSearch = actions.onResetFilters,
            searchHint = if (title.isEmpty()) {
                stringResource(R.string.explore_search_hint_generic)
            } else {
                stringResource(R.string.explore_search_hint, title)
            },
            collapsedFraction = if (showGrid) headerState.collapsedFraction else 0f,
            onOpenDrawer = actions.onOpenDrawer,
            onOpenSearch = actions.onOpenSearch,
        ) {
            // Nothing to filter until the provider has its key (the setup state shows instead).
            if (capabilities != null && !state.needsApiKey) {
                QuickFilters(
                    query = state.query,
                    capabilities = capabilities,
                    hasScreen = state.queryDefaults.screen != null,
                    providerName = title,
                    filters = state.allowedFilters,
                    actions = QuickFilterActions(
                        onSort = actions.onSelectSort,
                        onTimeRange = actions.onSelectTimeRange,
                        onCategory = actions.onToggleCategory,
                        onOrientation = actions.onSelectOrientation,
                        onMinResolution = actions.onSelectMinResolution,
                        onColour = actions.onSelectColour,
                        colourResolver = actions.colourResolver,
                        onCatalog = actions.onSelectCatalog,
                    ),
                )
            }
        }
    }
}

private val MessageLift = Dimens.space64 + Dimens.space48
