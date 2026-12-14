package io.github.bruno0416.app.features.explore.presentation.viewmodel

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.FeedHandle
import io.github.bruno0416.app.core.model.FeedPage
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.Resolution
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TimeRange
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.core.query.colourSupport
import io.github.bruno0416.app.core.query.withCatalog
import io.github.bruno0416.app.core.query.withColour
import io.github.bruno0416.app.core.query.withMinResolution
import io.github.bruno0416.app.core.query.withOrientationChoice
import io.github.bruno0416.app.features.explore.domain.ExploreRepository
import io.github.bruno0416.app.features.explore.domain.compatibleWith
import io.github.bruno0416.app.features.explore.domain.withCategoryToggled
import io.github.bruno0416.app.features.explore.domain.withSort
import io.github.bruno0416.app.features.explore.domain.withTimeRange
import io.github.bruno0416.app.features.explore.domain.withoutCriterion
import io.github.bruno0416.app.features.explore.presentation.state.ExploreEffect
import io.github.bruno0416.app.features.explore.presentation.state.ExploreUiState
import io.github.bruno0416.app.features.explore.presentation.state.HiddenTagsReload
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.features.explore.presentation.state.feedSequence
import io.github.bruno0416.app.features.explore.presentation.state.loadWithAutoScan
import io.github.bruno0416.app.features.explore.presentation.state.watchHiddenTags
import io.github.bruno0416.app.features.explore.presentation.state.withPage
import io.github.bruno0416.app.shared.sequence.WallpaperSequence
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicLong

/**
 * State holder of the Results screen: the grid of one search criterion of one provider (a tag, a
 * colour, a palette, "similar to") with Explore's quick filters. It has its own engine feed
 * context, so it never replaces the Explore feed, and its own pagination.
 *
 * Every filter change reopens the feed (a new generation, fresh paging; stale pages are dropped by
 * generation) with the query made compatible with its mode (see `ResultsFilterMatrix`): an
 * incompatible combination is never sent. Paging alone keeps the random seed. The edited query is
 * kept in [savedState], so Back from the viewer and process death return to the same filters.
 *
 * @param query the criterion's starting query (from the navigation key).
 * @param closeScope outlives this ViewModel, so the feed can be closed from [onCleared].
 * @param hiddenTagsRevision moves after every hidden-tags change; the feed then reopens.
 */
class ResultsViewModel(
    private val repository: ExploreRepository,
    private val providerId: ProviderId,
    query: SearchQuery,
    private val closeScope: CoroutineScope,
    private val seedGenerator: () -> String = ::randomSeed,
    private val savedState: SavedStateHandle = SavedStateHandle(),
    hiddenTagsRevision: Flow<Long> = emptyFlow(),
) : ViewModel() {
    private val context = "results-${contextCounter.incrementAndGet()}"

    /** The query the screen was opened with: its criterion names the screen until it changes. */
    val initialQuery: SearchQuery = query

    private val mutableState = MutableStateFlow(
        ExploreUiState(query = restoreQuery() ?: query, paging = PagingStatus.LoadingFirst),
    )
    val state: StateFlow<ExploreUiState> = mutableState.asStateFlow()

    private val mutableEffects = Channel<ExploreEffect>(Channel.BUFFERED)
    val effects = mutableEffects.receiveAsFlow()

    /**
     * The session a detail viewer pages through: this feed's items and paging, in grid order. Asking
     * for more delegates to [loadMore] (already idempotent); nothing here reopens or reshapes the feed.
     */
    val sequence: WallpaperSequence = feedSequence(
        state = state,
        scope = viewModelScope,
        loadMore = ::loadMore,
        retry = ::retry,
        scrollTo = { index -> mutableEffects.trySend(ExploreEffect.ScrollToItem(index)) },
    )

    private var feed: FeedHandle? = null
    private var pageJob: Job? = null
    private val pendingFavourites = mutableSetOf<WallpaperKey>()

    /** Reopens the feed (same query, fresh paging) when the hidden tags change. */
    private val hiddenTagsReload = HiddenTagsReload {
        if (state.value.provider != null && !state.value.needsApiKey) reopen()
    }

    /** Resolver of the colour picker: the provider palette match, or the colour itself when refining. */
    val colourResolver: suspend (Int) -> Int? = { rgb ->
        val caps = state.value.capabilities
        if (caps == null) {
            null
        } else {
            when (caps.colourSupport()) {
                FilterSupport.Native -> repository.nearestColour(caps.colorPalette, rgb)
                FilterSupport.LocalRefinement -> rgb
                FilterSupport.Unsupported -> null
            }
        }
    }

    init {
        open(state.value.query)
        viewModelScope.watchHiddenTags(hiddenTagsRevision, hiddenTagsReload::onChanged)
    }

    private fun open(query: SearchQuery) {
        pageJob?.cancel()
        mutableState.update {
            it.copy(query = query, items = emptyList(), total = null, exclusions = null, paging = PagingStatus.LoadingFirst)
        }
        pageJob = viewModelScope.launch {
            try {
                if (state.value.provider == null) {
                    val provider = repository.provider(providerId)
                    mutableState.update { it.copy(provider = provider) }
                    guarded("favourites") { repository.favouriteKeys() }?.let { keys -> mutableState.update { it.copy(favourites = keys) } }
                    guarded("density") { repository.density() }?.let { density -> mutableState.update { it.copy(density = density) } }
                    guarded("defaults") { repository.queryDefaults() }?.let { defaults -> mutableState.update { it.copy(queryDefaults = defaults) } }
                }
                if (state.value.needsApiKey) {
                    // Nothing can be requested yet: the screen shows the key setup instead.
                    mutableState.update { it.copy(paging = PagingStatus.Idle) }
                    return@launch
                }
                feed = null
                val handle = repository.openFeed(providerId, query, context)
                feed = handle
                loadPage(handle)
            } catch (error: BridgeException) {
                fail(error, initial = true)
            }
        }
    }

    private fun reopen() = open(state.value.query)

    // Quick filters --------------------------------------------------------------------------

    fun selectSort(sort: SortKey) = editQuery { q, caps -> q.withSort(sort, caps) }

    fun selectTimeRange(range: TimeRange) = editQuery { q, caps -> q.withTimeRange(range, caps) }

    fun toggleCategory(category: WallpaperCategory) = editQuery { q, _ -> q.withCategoryToggled(category) }

    fun selectOrientation(choice: DefaultOrientation) =
        editQuery { q, caps -> q.withOrientationChoice(choice, caps, state.value.queryDefaults.screen) }

    fun selectMinResolution(resolution: Resolution?) = editQuery { q, _ -> q.withMinResolution(resolution) }

    fun selectCatalog(catalog: Catalog) = editQuery { q, _ -> q.withCatalog(catalog) }

    /** Applies (or clears) a colour; a picked colour is resolved to the provider palette first when the filter is native. */
    fun selectColour(rgb: Int?) {
        if (rgb == null) {
            editQuery { q, _ -> q.withColour(null) }
            return
        }
        viewModelScope.launch {
            val colour = try {
                colourResolver(rgb)
            } catch (error: BridgeException) {
                if (error.kind != ErrorKind.Cancelled) Log.w(TAG, "Nearest colour failed: ${error.kind}")
                null
            }
            if (colour != null) editQuery { q, _ -> q.withColour(colour) }
        }
    }

    /** Drops the exact tag or "similar to" criterion, keeping the filters (browsing the provider). */
    fun removeCriterion() = editQuery { q, caps -> q.withoutCriterion(caps) }

    /** Back to the query the screen was opened with (its criterion and default filters). */
    fun resetFilters() = editQuery { _, _ -> initialQuery }

    /**
     * Applies an edit of the current query. The result is made compatible with its mode, and only
     * a real change reopens the feed (new generation, fresh paging, back to the top).
     */
    private fun editQuery(edit: (SearchQuery, io.github.bruno0416.app.core.model.Capabilities) -> SearchQuery) {
        val caps = state.value.capabilities ?: return
        val next = edit(state.value.query, caps).compatibleWith(caps)
        if (next == state.value.query) return
        saveQuery(next)
        open(next)
        mutableEffects.trySend(ExploreEffect.ScrollToTop)
    }

    // Paging ---------------------------------------------------------------------------------

    fun loadMore() {
        val handle = feed ?: return
        val paging = state.value.paging
        if (paging != PagingStatus.Idle && paging != PagingStatus.RefinementPaused) return
        mutableState.update { it.copy(paging = PagingStatus.LoadingMore) }
        pageJob = viewModelScope.launch {
            try {
                loadPage(handle)
            } catch (error: BridgeException) {
                if (feed === handle) fail(error, initial = false, current = true)
            }
        }
    }

    /** Next page, scanning on by itself within [AUTO_SCAN_CYCLES] when local filters emptied it. */
    private suspend fun loadPage(handle: FeedHandle) = loadWithAutoScan(
        next = { repository.nextPage(handle) },
        apply = { apply(handle, it) },
        paging = { state.value.paging },
        isCurrent = { feed === handle },
        onScanning = { mutableState.update { it.copy(paging = PagingStatus.Scanning) } },
    )

    fun retry() {
        val paging = state.value.paging as? PagingStatus.Error ?: return
        if (paging.initial) {
            reopen()
        } else {
            mutableState.update { it.copy(paging = PagingStatus.Idle) }
            loadMore()
        }
    }

    /** Reopens a single-batch random feed with a new seed. */
    fun shuffle() {
        val seeded = state.value.capabilities?.seededRandom == true
        val next = state.value.query.copy(seed = if (seeded) seedGenerator() else null)
        saveQuery(next)
        open(next)
        mutableEffects.trySend(ExploreEffect.ScrollToTop)
    }

    /** Drops a page of a replaced feed or an older generation (a filter change reopened the feed). */
    private fun apply(handle: FeedHandle, page: FeedPage) {
        if (feed !== handle || page.generation != handle.generation) return
        mutableState.update { it.withPage(page) }
    }

    private fun fail(error: BridgeException, initial: Boolean, current: Boolean = false) {
        if (error.kind == ErrorKind.Cancelled) {
            if (current) {
                mutableState.update {
                    if (it.paging == PagingStatus.LoadingMore || it.paging == PagingStatus.Scanning) it.copy(paging = PagingStatus.Idle) else it
                }
            }
            return
        }
        mutableState.update {
            it.copy(paging = PagingStatus.Error(error.kind, error.retryAfterMs, initial = initial && it.items.isEmpty()))
        }
    }

    // Favourites and visibility ---------------------------------------------------------------

    /**
     * Optimistic favourite toggle; rolled back with an [ExploreEffect.FavouriteFailed] on error.
     * Returns false (and changes nothing) while an earlier change of the same wallpaper is saving,
     * so the tile gives no feedback for an ignored tap.
     */
    fun toggleFavourite(summary: WallpaperSummary): Boolean {
        val key = summary.key
        if (!pendingFavourites.add(key)) return false
        val target = key !in state.value.favourites
        setFavouriteLocally(key, target)
        viewModelScope.launch {
            try {
                setFavouriteLocally(key, repository.setFavourite(summary, target))
            } catch (error: BridgeException) {
                setFavouriteLocally(key, !target)
                mutableEffects.send(ExploreEffect.FavouriteFailed(error.kind))
            } finally {
                pendingFavourites.remove(key)
            }
        }
        return true
    }

    private fun setFavouriteLocally(key: WallpaperKey, favourite: Boolean) {
        mutableState.update { it.copy(favourites = if (favourite) it.favourites + key else it.favourites - key) }
    }

    /**
     * The screen is shown again: re-reads favourites (the detail screen may have changed them), the
     * provider's credential (a key set up in its settings) and applies a hidden-tags change made
     * meanwhile.
     */
    fun refreshLocalState() {
        hiddenTagsReload.onShown()
        viewModelScope.launch {
            guarded("favourites") { repository.favouriteKeys() }?.let { keys ->
                if (pendingFavourites.isEmpty()) mutableState.update { it.copy(favourites = keys) }
            }
            val before = state.value.provider ?: return@launch
            val fresh = guarded("provider") { repository.provider(providerId) } ?: return@launch
            if (fresh == before) return@launch
            val wasBlocked = state.value.showsKeySetup
            mutableState.update { it.copy(provider = fresh) }
            if (wasBlocked && !state.value.needsApiKey) reopen()
        }
    }

    /** The screen left the foreground (a viewer or another screen covers it). */
    fun onHidden() = hiddenTagsReload.onHidden()

    private suspend fun <T> guarded(what: String, block: suspend () -> T): T? = try {
        block()
    } catch (error: BridgeException) {
        if (error.kind != ErrorKind.Cancelled) Log.w(TAG, "Results $what failed: ${error.kind}")
        null
    }

    private fun saveQuery(query: SearchQuery) {
        savedState[KEY_QUERY] = Json.encodeToString(SearchQuery.serializer(), query)
    }

    private fun restoreQuery(): SearchQuery? {
        val raw = savedState.get<String>(KEY_QUERY) ?: return null
        return try {
            Json.decodeFromString(SearchQuery.serializer(), raw)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Saved results query discarded: ${e.javaClass.simpleName}")
            null
        }
    }

    override fun onCleared() {
        pageJob?.cancel()
        val id = feed?.feedId
        feed = null
        if (id != null) {
            closeScope.launch {
                try {
                    repository.closeFeed(id)
                } catch (error: BridgeException) {
                    Log.w(TAG, "feed_close failed: ${error.kind}")
                } catch (cancelled: CancellationException) {
                    throw cancelled
                }
            }
        }
    }

    private companion object {
        const val TAG = "ResultsViewModel"
        const val KEY_QUERY = "results.query"
        val contextCounter = AtomicLong()
    }
}
