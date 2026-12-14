package io.github.bruno0416.app.features.explore.presentation.state

import io.github.bruno0416.app.features.explore.domain.searchSummary

import androidx.compose.runtime.Immutable
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.ExclusionStatus
import io.github.bruno0416.app.core.model.FeedPage
import io.github.bruno0416.app.features.explore.domain.ResultsFilters
import io.github.bruno0416.app.features.explore.domain.allowedFilters
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.query.QueryDefaults
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.GridDensity
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.shared.components.ErrorUiKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** Where the feed is in its paging life cycle. */
sealed interface PagingStatus {
    /** Ready to load the next page on demand. */
    data object Idle : PagingStatus

    /** The first page of the current query is loading. */
    data object LoadingFirst : PagingStatus

    data object LoadingMore : PagingStatus

    data object EndReached : PagingStatus

    /**
     * The provider's page cap for the user's plan stopped the feed. More items exist, so this is
     * not the end of the results.
     */
    data object PageCapReached : PagingStatus

    /**
     * A local refinement (e.g. "Fits my screen", colour) matched nothing in the last scanned batch
     * and the app is checking further pages by itself, within [AUTO_SCAN_CYCLES].
     */
    data object Scanning : PagingStatus

    /**
     * A local refinement matched nothing in the scanned batches and the automatic scan budget is
     * used up, but the feed has more. Nothing loads automatically; the user scans on or relaxes
     * the filters.
     */
    data object RefinementPaused : PagingStatus

    /**
     * A load failed. [initial] is true when nothing could be shown yet (full-screen error), false
     * when pages are already on screen (inline footer error). [retryAfterMs] is the provider's
     * rate-limit hint.
     */
    data class Error(val kind: ErrorKind, val retryAfterMs: Long?, val initial: Boolean) : PagingStatus
}

@Immutable
data class ExploreUiState(
    val provider: ProviderInfo? = null,
    val query: SearchQuery = SearchQuery(),
    val items: List<WallpaperSummary> = emptyList(),
    val favourites: Set<WallpaperKey> = emptySet(),
    val paging: PagingStatus = PagingStatus.LoadingFirst,
    val density: GridDensity = GridDensity.Comfortable,
    /** Orientation preference and screen a fresh query starts from; the quick filters use the screen. */
    val queryDefaults: QueryDefaults = QueryDefaults(),
    /** Total results the provider reported for the current query, when it reports one. */
    val total: Long? = null,
    /** How the user's hidden tags applied to the current feed (last page's report); null: none applies. */
    val exclusions: ExclusionStatus? = null,
    /**
     * Display name of the query's exact tag ([SearchQuery.tagId]); null when unknown (a restored
     * query) or when the query has no tag id.
     */
    val tagLabel: String? = null,
) {
    val capabilities: Capabilities? get() = provider?.descriptor?.capabilities

    /** The filters the current query's mode can carry on this provider (the controls to offer). */
    val allowedFilters: ResultsFilters? get() = capabilities?.let { query.allowedFilters(it) }

    /**
     * The feed shows an applied search (text, exact tag, colour, palette, similar or other search
     * criteria) rather than the provider home. Derived from the applied query, never from a draft.
     */
    val searchActive: Boolean get() = query.searchSummary(tagLabel).isActive

    /** The query finished and nothing matched. */
    val isEmptyResult: Boolean get() = items.isEmpty() && paging == PagingStatus.EndReached

    /**
     * The provider needs the user's own key (or connected account) and none is stored: nothing can
     * be requested yet.
     */
    val needsApiKey: Boolean
        get() = provider?.let { it.descriptor.auth.requiresCredential && !it.hasCredential } == true

    /** The credential the provider needs is an account, not a key: picks the setup copy. */
    val needsAccount: Boolean get() = provider?.descriptor?.auth == AuthMode.OAuthAccount

    /** Random sort of a provider that serves one unpaged batch: reshuffle instead of loading more. */
    val isSingleBatchRandom: Boolean get() = isSingleBatchRandom(capabilities, query)

    /**
     * The key is the answer instead of a retry: the provider requires a key and has none, or nothing
     * could be shown because the provider answered that the user's key is needed.
     */
    val showsKeySetup: Boolean
        get() = needsApiKey ||
            (paging as? PagingStatus.Error)?.let { it.initial && it.kind == ErrorKind.AuthenticationRequired } == true
}

/** Random sort of a provider that serves one unpaged batch. */
fun isSingleBatchRandom(capabilities: Capabilities?, query: SearchQuery): Boolean =
    capabilities?.randomSingleBatch == true && query.sort == SortKey.Random

/**
 * The paging status after [page] arrived for [query]. A single-batch random feed ends with its one
 * batch.
 */
fun pagingAfter(page: FeedPage, capabilities: Capabilities?, query: SearchQuery): PagingStatus = when {
    page.pageCapReached -> PagingStatus.PageCapReached
    page.endReached || isSingleBatchRandom(capabilities, query) -> PagingStatus.EndReached
    page.items.isEmpty() && page.refinement?.budgetExhausted == true -> PagingStatus.RefinementPaused
    else -> PagingStatus.Idle
}

/** This state after [page] of its current feed arrived: merged items, total, paging and hidden-tag report. */
fun ExploreUiState.withPage(page: FeedPage): ExploreUiState = copy(
    items = mergePage(items, page),
    total = page.total ?: total,
    paging = pagingAfter(page, capabilities, query),
    exclusions = page.exclusions,
)

/**
 * Reopens a feed when the user's hidden tags change (the engine applies them when a feed opens):
 * at once while the screen is shown, otherwise once it is shown again, so a viewer paging this
 * feed on top of it is never emptied under the user. Not thread-safe: call on the main thread.
 */
class HiddenTagsReload(private val reload: () -> Unit) {
    private var shown = true
    private var stale = false

    /** The hidden tags changed. */
    fun onChanged() {
        if (shown) reload() else stale = true
    }

    /** The screen is shown (resumed) again: a change made meanwhile reopens the feed now. */
    fun onShown() {
        shown = true
        if (stale) {
            stale = false
            reload()
        }
    }

    fun onHidden() {
        shown = false
    }
}

/** Calls [onChanged] on every change of [revision] after its current value. */
fun CoroutineScope.watchHiddenTags(revision: Flow<Long>, onChanged: () -> Unit): Job =
    launch { revision.distinctUntilChanged().drop(1).collect { onChanged() } }

/** [current] followed by the items of [page] that are not already shown. */
fun mergePage(current: List<WallpaperSummary>, page: FeedPage): List<WallpaperSummary> {
    val known = current.mapTo(HashSet()) { it.key }
    return current + page.items.filter { it.key !in known }
}

/** What a tap on the already selected Explore tab did (see `ExploreViewModel.reselect`). */
enum class ExploreReselect {
    /** No applied search: the screen opens the search form. */
    OpenSearch,

    /** An applied search was left for the provider home. */
    ReturnedHome,

    /** Nothing to do (no provider yet, or the second tap of a double tap). */
    Ignored,
}

/** One-off events for the screen (snackbars). */
sealed interface ExploreEffect {
    /** A favourite change failed and was rolled back. */
    data class FavouriteFailed(val kind: ErrorKind) : ExploreEffect

    /** The query changed: the new feed starts at the top. */
    data object ScrollToTop : ExploreEffect

    /** A restored provider session reached the item that was first on screen when it was left. */
    data class ScrollToItem(val index: Int) : ExploreEffect
}

/**
 * Extra engine calls made automatically when a call's whole scan budget (4 remote pages, 2 for a
 * provider with a small per-minute quota) matched nothing: one, so at most 8 (or 4) pages are read
 * for one empty screen before the user is asked. Measured and justified in
 * docs/architecture/pagination.md#automatic-scan.
 */
const val AUTO_SCAN_CYCLES = 1

/**
 * Loads pages through [next] and [apply] until a page leaves the feed in a state other than
 * [PagingStatus.RefinementPaused], or the automatic budget is spent: at most [AUTO_SCAN_CYCLES]
 * continuations, each announced through [onScanning]. [isCurrent] stops it as soon as the feed was
 * replaced (a filter or provider change).
 */
suspend fun loadWithAutoScan(
    next: suspend () -> FeedPage,
    apply: (FeedPage) -> Unit,
    paging: () -> PagingStatus,
    isCurrent: () -> Boolean,
    onScanning: () -> Unit,
) {
    var cycles = 0
    while (true) {
        apply(next())
        if (!isCurrent() || paging() != PagingStatus.RefinementPaused || cycles >= AUTO_SCAN_CYCLES) return
        cycles++
        onScanning()
    }
}

/** Number of items before the end of the loaded list at which the next page is requested. */
const val PREFETCH_DISTANCE = 8

/** Whether the grid should ask for another page, given the last visible item. */
fun shouldLoadMore(lastVisibleIndex: Int, itemCount: Int, paging: PagingStatus): Boolean =
    paging == PagingStatus.Idle && (itemCount == 0 || lastVisibleIndex >= itemCount - PREFETCH_DISTANCE)

/** Presentation category of an engine error. */
fun ErrorKind.toUiKind(): ErrorUiKind = when (this) {
    ErrorKind.Offline, ErrorKind.ConnectionFailure, ErrorKind.Timeout ->ErrorUiKind.Offline
    ErrorKind.RateLimited -> ErrorUiKind.RateLimited
    ErrorKind.InvalidApiKey, ErrorKind.AuthenticationRequired, ErrorKind.ContentRestricted -> ErrorUiKind.AuthRequired
    ErrorKind.QuotaExhausted -> ErrorUiKind.RateLimited
    ErrorKind.NotFound -> ErrorUiKind.NotFound
    else -> ErrorUiKind.Generic
}

/** Columns and gutter (dp) of the staggered grid for a density preference. */
data class GridSpec(val columns: Int, val gutterDp: Int)

/**
 * Density preference to grid. Comfortable is the default and shows two columns (Figma
 * `grid-comfortable-2col`); Compact packs four; Large shows one big column.
 */
fun gridSpecFor(density: GridDensity): GridSpec = when (density) {
    GridDensity.Large -> GridSpec(columns = 1, gutterDp = 8)
    GridDensity.Comfortable -> GridSpec(columns = 2, gutterDp = 8)
    GridDensity.Compact -> GridSpec(columns = 4, gutterDp = 4)
}
