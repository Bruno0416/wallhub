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
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.ProviderSession
import io.github.bruno0416.app.core.model.Resolution
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TimeRange
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.explore.domain.ExploreRepository
import io.github.bruno0416.app.core.query.QueryDefaults
import io.github.bruno0416.app.core.query.colourSupport
import io.github.bruno0416.app.features.explore.domain.defaultExploreQuery
import io.github.bruno0416.app.core.query.withCatalog
import io.github.bruno0416.app.features.explore.domain.withCategoryToggled
import io.github.bruno0416.app.core.query.withColour
import io.github.bruno0416.app.core.query.withMinResolution
import io.github.bruno0416.app.core.query.withCurrentFitPolicy
import io.github.bruno0416.app.core.query.withOrientationChoice
import io.github.bruno0416.app.features.explore.domain.withSort
import io.github.bruno0416.app.features.explore.domain.withTimeRange
import io.github.bruno0416.app.features.explore.presentation.state.ExploreEffect
import io.github.bruno0416.app.features.explore.presentation.state.ExploreReselect
import io.github.bruno0416.app.features.explore.domain.withoutSearchTerms
import io.github.bruno0416.app.features.explore.presentation.state.feedSequence
import io.github.bruno0416.app.shared.sequence.WallpaperSequence
import io.github.bruno0416.app.features.explore.presentation.state.ExploreUiState
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.features.explore.presentation.state.loadWithAutoScan
import io.github.bruno0416.app.features.explore.presentation.state.HiddenTagsReload
import io.github.bruno0416.app.features.explore.presentation.state.watchHiddenTags
import io.github.bruno0416.app.features.explore.presentation.state.withPage
import io.github.bruno0416.app.features.explore.domain.compatibleWith
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/**
 * State holder of the Explore tab. It follows the active provider (the drawer selection): on a
 * switch it saves the leaving provider's session (query and first visible wallpaper), restores the
 * entering provider's session or opens its default query, and requests pages on demand. Pagination,
 * deduplication and query building stay in the engine, which keeps one feed per provider and query,
 * so two providers never share a list.
 *
 * Stale responses are dropped: a page counts only while its `generation` equals the current feed's
 * (a new query replaces the feed and bumps the generation, and cancels the in-flight request).
 *
 * The applied query and its provider are kept in [savedState] so process death reopens the same
 * feed. A change of the default-orientation preference affects only fresh queries (first open of a
 * provider without a session, reset), never a restored one.
 *
 * @param closeScope outlives this ViewModel, so the feed can be closed from [onCleared].
 * @param clock timestamp of saved sessions, epoch milliseconds.
 * @param seedGenerator new random-sort seed for "shuffle again".
 * @param hiddenTagsRevision moves after every hidden-tags change; the feed then reopens with the
 * same query (see [HiddenTagsReload]).
 */
class ExploreViewModel(
    private val repository: ExploreRepository,
    private val closeScope: CoroutineScope,
    private val savedState: SavedStateHandle = SavedStateHandle(),
    private val clock: () -> Long = System::currentTimeMillis,
    private val seedGenerator: () -> String = ::randomSeed,
    hiddenTagsRevision: Flow<Long> = emptyFlow(),
) : ViewModel() {
    private val mutableState = MutableStateFlow(ExploreUiState())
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
    private var providerJob: Job? = null
    private val pendingFavourites = mutableSetOf<WallpaperKey>()

    /** External id of the first wallpaper on screen, the anchor of the saved session. */
    private var firstVisibleId: String? = null

    /** Anchor of a restored session that is still to be reached by paging. */
    private var anchorToSeek: String? = null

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

    /** Reopens the feed (same query, fresh paging) when the hidden tags change. */
    private val hiddenTagsReload = HiddenTagsReload {
        val s = state.value
        if (s.provider != null && !s.needsApiKey) applyQuery(s.query, force = true)
    }

    init {
        observeProviders()
        viewModelScope.watchHiddenTags(hiddenTagsRevision, hiddenTagsReload::onChanged)
    }

    /** The screen left the foreground (a viewer or another screen covers it). */
    fun onHidden() = hiddenTagsReload.onHidden()

    private fun observeProviders() {
        providerJob?.cancel()
        mutableState.update { it.copy(paging = PagingStatus.LoadingFirst) }
        providerJob = viewModelScope.launch {
            try {
                repository.activeProviders().collectLatest { switchTo(it) }
            } catch (error: BridgeException) {
                fail(error, initial = true)
            }
        }
    }

    // Provider ---------------------------------------------------------------------------------

    private suspend fun switchTo(provider: ProviderInfo) {
        val previous = state.value.provider
        val id = provider.descriptor.id
        if (previous != null && previous.descriptor.id == id) {
            updateProviderInfo(provider)
            return
        }
        pageJob?.cancel()
        previous?.let { persistSession(it.descriptor.id) }
        closeCurrentFeed()
        if (previous != null) clearHomeQuery()

        val defaults = readDefaults()
        val caps = provider.descriptor.capabilities
        val restored = if (previous == null) restoreQuery(id) else null
        val session = if (restored == null) runCatchingBridge("session") { repository.session(id) } else null
        val query = (restored ?: session?.query)?.withCurrentFitPolicy(defaults.screen)
            ?: defaultExploreQuery(caps, defaults)
        val tagLabel = if (restored != null && query.tagId != null) savedState.get<String>(KEY_TAG_LABEL) else null
        anchorToSeek = session?.anchorExternalId
        // Reset only now, with the state change: a switch cancelled before this point must still
        // save the leaving provider's anchor, and a restored anchor is kept until it is reached.
        firstVisibleId = session?.anchorExternalId
        saveQuery(id, query, tagLabel)
        mutableState.update {
            it.copy(
                provider = provider,
                query = query,
                items = emptyList(),
                total = null,
                exclusions = null,
                tagLabel = tagLabel,
                queryDefaults = defaults,
                paging = PagingStatus.LoadingFirst,
            )
        }
        if (previous != null) mutableEffects.trySend(ExploreEffect.ScrollToTop)
        runCatchingBridge("favourites") { repository.favouriteKeys() }
            ?.let { keys -> mutableState.update { it.copy(favourites = keys) } }
        runCatchingBridge("density") { repository.density() }
            ?.let { density -> mutableState.update { it.copy(density = density) } }
        if (state.value.needsApiKey) {
            mutableState.update { it.copy(paging = PagingStatus.Idle) }
            return
        }
        pageJob = viewModelScope.launch {
            try {
                loadFirstPage(id, query)
            } catch (error: BridgeException) {
                fail(error, initial = true)
            }
        }
    }

    /** The same provider with a changed credential state: set it up, or load once a key arrives. */
    private fun updateProviderInfo(provider: ProviderInfo) {
        if (provider == state.value.provider) return
        val wasSetup = state.value.needsApiKey
        mutableState.update { it.copy(provider = provider) }
        if (state.value.needsApiKey) {
            pageJob?.cancel()
            viewModelScope.launch { closeCurrentFeed() }
            mutableState.update { it.copy(items = emptyList(), total = null, paging = PagingStatus.Idle) }
        } else if (wasSetup) {
            applyQuery(state.value.query, force = true)
        }
    }

    private suspend fun readDefaults(): QueryDefaults =
        runCatchingBridge("defaults") { repository.queryDefaults() } ?: state.value.queryDefaults

    /** One automatic retry per credential failure when nothing visible changed (a replaced key). */
    private var credentialRetried = false

    /** What the last successful session save wrote; an identical one is skipped. */
    private var lastSaved: Triple<ProviderId, SearchQuery, String?>? = null

    private suspend fun persistSession(providerId: ProviderId) {
        val query = state.value.query
        val anchor = firstVisibleId
        val saved = Triple(providerId, query, anchor)
        if (saved == lastSaved) return
        // Not cancellable: a provider switch superseded by another must still save exactly once.
        withContext(NonCancellable) {
            val ok = runCatchingBridge("session save") {
                repository.saveSession(ProviderSession(providerId, query, anchor, clock()))
            }
            if (ok != null) lastSaved = saved
        }
    }

    /** Saves the current query and first visible anchor (called when Explore stops); skips when unchanged. */
    fun persistCurrentSession() {
        val id = state.value.provider?.descriptor?.id ?: return
        closeScope.launch { persistSession(id) }
    }

    /** Reports the wallpaper index at the top of the grid; it becomes the anchor of the saved session. */
    fun onFirstVisibleIndex(index: Int) {
        state.value.items.getOrNull(index)?.let { firstVisibleId = it.key.externalId }
    }

    // Quick filters --------------------------------------------------------------------------

    fun selectSort(sort: SortKey) {
        val capabilities = state.value.capabilities ?: return
        applyQuery(state.value.query.withSort(sort, capabilities))
    }

    fun selectTimeRange(range: TimeRange) {
        val capabilities = state.value.capabilities ?: return
        applyQuery(state.value.query.withTimeRange(range, capabilities))
    }

    fun toggleCategory(category: WallpaperCategory) {
        applyQuery(state.value.query.withCategoryToggled(category))
    }

    fun selectOrientation(choice: DefaultOrientation) {
        val capabilities = state.value.capabilities ?: return
        applyQuery(state.value.query.withOrientationChoice(choice, capabilities, state.value.queryDefaults.screen))
    }

    fun selectMinResolution(resolution: Resolution?) {
        applyQuery(state.value.query.withMinResolution(resolution))
    }

    /** Applies a colour from the picker (resolved to the provider palette when the filter is native). */
    fun selectColour(rgb: Int?) {
        if (rgb == null) {
            applyQuery(state.value.query.withColour(null))
            return
        }
        viewModelScope.launch {
            val colour = try {
                colourResolver(rgb)
            } catch (error: BridgeException) {
                if (error.kind != ErrorKind.Cancelled) Log.w(TAG, "Nearest colour failed: ${error.kind}")
                null
            }
            if (colour != null) applyQuery(state.value.query.withColour(colour))
        }
    }

    fun selectCatalog(catalog: Catalog) {
        applyQuery(state.value.query.withCatalog(catalog))
    }

    /** Reopens a single-batch random feed with a new seed (a new shuffle). */
    fun shuffle() {
        val capabilities = state.value.capabilities ?: return
        val seed = if (capabilities.seededRandom) seedGenerator() else null
        applyQuery(state.value.query.copy(seed = seed), force = true)
    }

    /**
     * Shows the results of a query built by the Search screen (same provider, fresh pagination).
     * [tagName] names its exact tag ([SearchQuery.tagId]) for the search bar.
     */
    fun submitSearch(query: SearchQuery, tagName: String? = null) {
        val current = state.value
        // Remember the home feed the first search leaves, so "back to home" restores its filters.
        if (current.provider != null && !current.searchActive) saveHomeQuery(current.query)
        applyQuery(query, force = true, tagLabel = tagName?.takeIf { query.tagId != null && it.isNotBlank() })
    }

    /**
     * Answers a tap on the selected Explore tab. With an applied search it returns to the provider
     * home ([returnHome]) and says [ExploreReselect.ReturnedHome]; otherwise it says
     * [ExploreReselect.OpenSearch] when [mayOpenSearch], so the screen opens the search form. A tap
     * right after a return home is absorbed, so a quick double tap does not reopen the form.
     */
    fun reselect(mayOpenSearch: Boolean): ExploreReselect {
        val now = clock()
        if (now - lastReturnHomeAt < RESELECT_SETTLE_MS) return ExploreReselect.Ignored
        return when {
            state.value.searchActive -> {
                returnHome()
                lastReturnHomeAt = now
                ExploreReselect.ReturnedHome
            }
            mayOpenSearch && state.value.provider != null -> ExploreReselect.OpenSearch
            else -> ExploreReselect.Ignored
        }
    }

    /**
     * Leaves the applied search (text, exact tag, colour, palette, similar, saved search) for the
     * active provider's home feed: the home filters remembered when the search started, or the
     * current query without its search criteria. The search's feed is replaced (its request is
     * cancelled and its late pages dropped by generation); the provider, the home filters and every
     * local preference stay.
     */
    fun returnHome() {
        val provider = state.value.provider ?: return
        val id = provider.descriptor.id
        val remembered = savedState.get<String>(KEY_HOME_QUERY)
            ?.takeIf { savedState.get<String>(KEY_HOME_PROVIDER) == id }
            ?.let(::decodeQuery)
        val home = (remembered ?: state.value.query.withoutSearchTerms())
            .withCurrentFitPolicy(state.value.queryDefaults.screen)
        clearHomeQuery()
        applyQuery(home, force = true, tagLabel = null)
    }

    private fun saveHomeQuery(query: SearchQuery) {
        val id = state.value.provider?.descriptor?.id ?: return
        savedState[KEY_HOME_PROVIDER] = id
        savedState[KEY_HOME_QUERY] = Json.encodeToString(SearchQuery.serializer(), query)
    }

    private fun clearHomeQuery() {
        savedState[KEY_HOME_PROVIDER] = null
        savedState[KEY_HOME_QUERY] = null
    }

    /** Time of the last [returnHome] by a reselect; see [reselect]. */
    private var lastReturnHomeAt = Long.MIN_VALUE / 2

    /** Back to the provider's default sort, categories and orientation. */
    fun resetFilters() {
        val capabilities = state.value.capabilities ?: return
        viewModelScope.launch {
            val defaults = readDefaults()
            mutableState.update { it.copy(queryDefaults = defaults) }
            applyQuery(defaultExploreQuery(capabilities, defaults), force = true)
        }
    }

    /**
     * Replaces the feed with [requested] (made compatible with its mode first, see
     * [compatibleWith]): a new feed and generation, fresh paging. [tagLabel] defaults to the
     * current label while the exact tag is unchanged.
     */
    private fun applyQuery(
        requested: SearchQuery,
        force: Boolean = false,
        tagLabel: String? = state.value.tagLabel.takeIf { requested.tagId != null && requested.tagId == state.value.query.tagId },
    ) {
        val provider = state.value.provider ?: return
        val query = requested.compatibleWith(provider.descriptor.capabilities)
        if (!force && query == state.value.query) return
        pageJob?.cancel()
        anchorToSeek = null
        firstVisibleId = null
        saveQuery(provider.descriptor.id, query, tagLabel)
        mutableState.update {
            it.copy(
                query = query,
                items = emptyList(),
                total = null,
                exclusions = null,
                tagLabel = tagLabel,
                paging = PagingStatus.LoadingFirst,
            )
        }
        mutableEffects.trySend(ExploreEffect.ScrollToTop)
        if (state.value.needsApiKey) {
            mutableState.update { it.copy(paging = PagingStatus.Idle) }
            return
        }
        pageJob = viewModelScope.launch {
            try {
                loadFirstPage(provider.descriptor.id, query)
            } catch (error: BridgeException) {
                fail(error, initial = true)
            }
        }
    }

    private suspend fun loadFirstPage(providerId: ProviderId, query: SearchQuery) {
        feed = null
        val handle = repository.openFeed(providerId, query)
        feed = handle
        loadPage(handle)
        seekAnchor(handle)
    }

    /**
     * Loads the next page of [handle]; when local filters emptied a whole scan budget, keeps
     * scanning by itself within [AUTO_SCAN_CYCLES] (shown as [PagingStatus.Scanning]).
     */
    private suspend fun loadPage(handle: FeedHandle) = loadWithAutoScan(
        next = { repository.nextPage(handle) },
        apply = { apply(handle, it) },
        paging = { state.value.paging },
        isCurrent = { feed === handle },
        onScanning = { mutableState.update { it.copy(paging = PagingStatus.Scanning) } },
    )

    /** Pages on until the saved anchor is loaded (a few pages at most), then scrolls to it. */
    private suspend fun seekAnchor(handle: FeedHandle) {
        val target = anchorToSeek ?: return
        anchorToSeek = null
        var pages = 0
        while (feed === handle && state.value.paging == PagingStatus.Idle && pages++ < MAX_ANCHOR_PAGES &&
            state.value.items.none { it.key.externalId == target }
        ) {
            mutableState.update { it.copy(paging = PagingStatus.LoadingMore) }
            apply(handle, repository.nextPage(handle))
        }
        val index = state.value.items.indexOfFirst { it.key.externalId == target }
        if (feed === handle && index >= 0) mutableEffects.trySend(ExploreEffect.ScrollToItem(index))
    }

    // Paging ---------------------------------------------------------------------------------

    /** Requests the next page when idle; a no-op while loading, at the end or after an error. */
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

    /** Retries what failed: the first page (or provider list) or the next page. */
    fun retry() {
        val paging = state.value.paging as? PagingStatus.Error ?: return
        if (paging.initial) {
            val provider = state.value.provider
            if (provider == null) observeProviders() else applyQuery(state.value.query, force = true)
        } else {
            mutableState.update { it.copy(paging = PagingStatus.Idle) }
            loadMore()
        }
    }

    private fun apply(handle: FeedHandle, page: FeedPage) {
        if (feed !== handle || page.generation != handle.generation) return
        credentialRetried = false
        mutableState.update { it.withPage(page) }
    }

    /** [current]: the failed request belongs to the live feed (a cancelled one then just ends). */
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

    // Favourites and preferences ---------------------------------------------------------------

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
     * Re-reads what other screens may have changed: favourites, density, the orientation preference
     * (for the next fresh query) and the provider's credential (a key set up in its settings).
     */
    fun refreshLocalState() {
        hiddenTagsReload.onShown()
        viewModelScope.launch {
            runCatchingBridge("favourites") { repository.favouriteKeys() }?.let { keys ->
                if (pendingFavourites.isEmpty()) mutableState.update { it.copy(favourites = keys) }
            }
            runCatchingBridge("density") { repository.density() }?.let { density ->
                mutableState.update { it.copy(density = density) }
            }
            runCatchingBridge("defaults") { repository.queryDefaults() }?.let { defaults ->
                mutableState.update { it.copy(queryDefaults = defaults) }
            }
            val current = state.value.provider ?: return@launch
            runCatchingBridge("provider") { repository.activeProvider() }
                ?.takeIf { it.descriptor.id == current.descriptor.id }
                ?.let { fresh ->
                    val changed = fresh != state.value.provider
                    updateProviderInfo(fresh)
                    // A key fixed in the provider settings: try the failed first page again.
                    val paging = state.value.paging
                    if (paging is PagingStatus.Error && paging.initial && paging.kind.isCredentialError() &&
                        (changed || !credentialRetried)
                    ) {
                        credentialRetried = true
                        applyQuery(state.value.query, force = true)
                    }
                }
        }
    }

    /** Failures of secondary reads are logged and ignored: they never block the feed. */
    private suspend fun <T> runCatchingBridge(what: String, block: suspend () -> T): T? = try {
        block()
    } catch (error: BridgeException) {
        if (error.kind != ErrorKind.Cancelled) Log.w(TAG, "Explore $what failed: ${error.kind}")
        null
    }

    private suspend fun closeCurrentFeed() {
        val id = feed?.feedId ?: return
        feed = null
        runCatchingBridge("feed close") { repository.closeFeed(id) }
    }

    override fun onCleared() {
        pageJob?.cancel()
        providerJob?.cancel()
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

    private fun saveQuery(providerId: ProviderId, query: SearchQuery, tagLabel: String?) {
        savedState[KEY_PROVIDER] = providerId
        savedState[KEY_QUERY] = Json.encodeToString(SearchQuery.serializer(), query)
        savedState[KEY_TAG_LABEL] = tagLabel
    }

    /** The query saved for [providerId] before process death; null for another provider or none. */
    private fun restoreQuery(providerId: ProviderId): SearchQuery? {
        if (savedState.get<String>(KEY_PROVIDER) != providerId) return null
        return savedState.get<String>(KEY_QUERY)?.let(::decodeQuery)
    }

    private fun decodeQuery(raw: String): SearchQuery? = try {
        Json.decodeFromString(SearchQuery.serializer(), raw)
    } catch (e: IllegalArgumentException) {
        Log.w(TAG, "Saved query discarded: ${e.javaClass.simpleName}")
        null
    }

    private companion object {
        const val TAG = "ExploreViewModel"
        const val KEY_QUERY = "explore.query"
        const val KEY_PROVIDER = "explore.provider"
        const val KEY_TAG_LABEL = "explore.tag_label"
        const val KEY_HOME_QUERY = "explore.home_query"
        const val KEY_HOME_PROVIDER = "explore.home_provider"

        /** A reselect this soon after a return home is the second tap of the same gesture. */
        const val RESELECT_SETTLE_MS = 450L
        const val MAX_ANCHOR_PAGES = 4
    }
}

/** Errors a corrected API key can fix. */
internal fun ErrorKind.isCredentialError(): Boolean =
    this == ErrorKind.InvalidApiKey || this == ErrorKind.AuthenticationRequired

private const val SEED_LENGTH = 8
private const val SEED_ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789"

/** A short random seed for the random sort. */
internal fun randomSeed(): String =
    (1..SEED_LENGTH).map { SEED_ALPHABET[kotlin.random.Random.nextInt(SEED_ALPHABET.length)] }.joinToString("")
