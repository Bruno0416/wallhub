package io.github.bruno0416.app.features.search.presentation.state

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.AspectRatioSpec
import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.FileType
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.PaletteMatch
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.core.model.Resolution
import io.github.bruno0416.app.core.model.SavedSearch
import io.github.bruno0416.app.core.model.SearchHistoryEntry
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TimeRange
import io.github.bruno0416.app.core.model.TagSuggestion
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.core.query.withCurrentFitPolicy
import io.github.bruno0416.app.shared.colorpicker.NearestColourResolver
import io.github.bruno0416.app.features.search.domain.ColourControls
import io.github.bruno0416.app.features.search.domain.QUICK_COLOUR_ANCHORS
import io.github.bruno0416.app.features.search.domain.RECENT_SEARCH_LIMIT
import io.github.bruno0416.app.features.search.domain.RatingAvailability
import io.github.bruno0416.app.features.search.domain.ResolutionMode
import io.github.bruno0416.app.features.search.domain.SearchContext
import io.github.bruno0416.app.features.search.domain.ActiveTag
import io.github.bruno0416.app.features.search.domain.TagSuggestionCache
import io.github.bruno0416.app.features.search.domain.appendTag
import io.github.bruno0416.app.features.search.domain.validateSavedSearchName
import io.github.bruno0416.app.features.search.domain.SaveSearchError
import io.github.bruno0416.app.features.search.domain.SearchDraft
import io.github.bruno0416.app.features.search.domain.SearchDraftStore
import io.github.bruno0416.app.features.search.domain.SearchHistoryRepository
import io.github.bruno0416.app.features.search.domain.SearchRepository
import io.github.bruno0416.app.features.search.domain.effectiveSort
import io.github.bruno0416.app.features.search.domain.effectiveTimeRange
import io.github.bruno0416.app.features.search.domain.fromQuery
import io.github.bruno0416.app.features.search.domain.ratingAvailabilities
import io.github.bruno0416.app.features.search.domain.reconciledWith
import io.github.bruno0416.app.features.search.domain.resolutionPresets
import io.github.bruno0416.app.features.search.domain.toQuery
import io.github.bruno0416.app.features.search.domain.toggledColour
import io.github.bruno0416.app.features.search.domain.addedColour
import io.github.bruno0416.app.features.search.domain.withPalette
import io.github.bruno0416.app.features.search.domain.withoutColour
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/**
 * State holder of the Search screen. It keeps the user's [SearchDraft] (persisted in
 * [SavedStateHandle] so it survives process death), reads the active provider's capabilities and
 * maps the draft to a [SearchQuery] on submit. Query rules and validation stay in the engine.
 *
 * @param initialQuery the query Explore currently shows; used only when there is no saved draft.
 * @param draftStore keeps the draft when Back closes Search (the ViewModel dies, the process does not).
 * @param appScope outlives this ViewModel: the recent-search write must not be cancelled by leaving.
 * @param initialTagName display name of [initialQuery]'s exact tag, when it has one.
 * @param suggestionCache answered suggestion terms (process-lifetime, shared by every Search screen).
 * @param clock epoch milliseconds, for the suggestion pause after a rate limit.
 */
class SearchViewModel(
    private val repository: SearchRepository,
    private val history: SearchHistoryRepository,
    private val savedState: SavedStateHandle,
    private val initialQuery: SearchQuery?,
    private val appScope: CoroutineScope,
    private val draftStore: SearchDraftStore = SearchDraftStore(),
    private val initialTagName: String? = null,
    private val suggestionCache: TagSuggestionCache = TagSuggestionCache(),
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SearchUiState(draft = restoreDraft() ?: SearchDraft()))
    val state: StateFlow<SearchUiState> = mutableState.asStateFlow()

    private var historyEnabled = true

    /** The user typed or edited before the context loaded (so that text outranks a restored one). */
    private var draftEdited = false
    private var suggestJob: Job? = null

    /** [TagSuggestionCache.key] of the request [suggestJob] is waiting for or running. */
    private var suggestKey: String? = null

    /** No suggestion request before this time (epoch ms): the provider answered "rate limited". */
    private var suggestionsPausedUntil = 0L

    /**
     * Resolver for the colour wheel: the nearest provider palette colour (a local engine call) for a
     * `Native` colour filter; the colour itself when the provider accepts any colour.
     */
    val colourResolver: NearestColourResolver = { rgb ->
        val caps = mutableState.value.capabilities
        when (caps?.let(ColourControls::of)?.colour) {
            FilterSupport.Native -> caps.colorPalette.takeIf { it.isNotEmpty() }?.let { repository.nearestColour(it, rgb) }
            FilterSupport.LocalRefinement -> rgb
            FilterSupport.Unsupported, null -> null
        }
    }

    init {
        load()
    }

    fun load() {
        mutableState.update { it.copy(load = SearchLoad.Loading) }
        viewModelScope.launch {
            try {
                val context = repository.context()
                val caps = context.provider.descriptor.capabilities
                val availability = ratingAvailabilities(context.provider, context.settings)
                historyEnabled = context.historyEnabled
                val pref = context.defaultOrientation
                val providerId = context.provider.descriptor.id
                val draft = restoreDraft(providerId)
                    ?: initialQuery?.let { SearchDraft.fromQuery(it, caps, pref, initialTagName) }
                    ?: SearchDraft.initial(caps, pref)
                val typed = if (draftEdited) mutableState.value.draft.text else ""
                // Text typed while the context was loading wins over the restored text (and tag).
                val merged = if (typed.isNotEmpty() && draft.text.isEmpty()) draft.withText(typed) else draft
                saveDraft(merged, providerId)
                mutableState.update {
                    it.copy(
                        load = SearchLoad.Ready,
                        provider = context.provider,
                        draft = merged,
                        ratingAvailability = availability,
                        defaultOrientation = pref,
                        resolutionPresets = resolutionPresets(repository.screenSpec(), merged.orientation),
                    )
                }
                loadRecents(context)
                guarded("saved searches") { repository.savedSearches(context.provider.descriptor.id) }
                    ?.let { list -> mutableState.update { it.copy(savedSearches = list) } }
                resolveQuickColours(ColourControls.of(caps), caps.colorPalette)
            } catch (error: BridgeException) {
                if (error.kind == ErrorKind.Cancelled) throw error
                mutableState.update { it.copy(load = SearchLoad.Failed(error.kind)) }
            }
        }
    }

    // Text --------------------------------------------------------------------------------------

    /**
     * Re-reads the active provider when Search comes back to the front (a key may have been set
     * up in the provider settings meanwhile), keeping the draft. A different provider reloads the form.
     */
    fun refreshProvider() {
        if (state.value.load != SearchLoad.Ready) return
        viewModelScope.launch {
            try {
                val context = repository.context()
                if (context.provider.descriptor.id != state.value.provider?.descriptor?.id) {
                    load()
                    return@launch
                }
                historyEnabled = context.historyEnabled
                mutableState.update {
                    it.copy(
                        provider = context.provider,
                        ratingAvailability = ratingAvailabilities(context.provider, context.settings),
                    )
                }
            } catch (error: BridgeException) {
                if (error.kind == ErrorKind.Cancelled) throw error
                Log.w(TAG, "Search provider refresh failed: ${error.kind}")
            }
        }
    }

    /** Typed words; non-blank words replace an active exact tag (they cannot be combined). */
    fun setText(text: String) {
        edit { it.withText(text) }
        scheduleSuggestions(text)
    }

    fun clearText() {
        edit { it.withText("") }
        scheduleSuggestions("")
    }

    // Tag suggestions -------------------------------------------------------------------------------

    /**
     * Asks the provider for tags matching [text] once typing paused ([SUGGESTION_DEBOUNCE_MS]) and
     * at least [SUGGESTION_MIN_CHARS] characters are typed. Quota-friendly:
     * - a term answered before (this session, any Search screen) comes from [suggestionCache];
     * - a newer keystroke cancels the pending request, but the same term (e.g. a trailing space)
     *   never starts a second request while one is waiting or in flight;
     * - after a rate limit no request is made until the provider's `Retry-After` (or
     *   [SUGGESTION_PAUSE_MS]) has passed; nothing is retried automatically.
     */
    private fun scheduleSuggestions(text: String) {
        val s = state.value
        val provider = s.provider
        val term = text.trim()
        if (s.capabilities?.tagSuggestions != true || provider == null || term.length < SUGGESTION_MIN_CHARS) {
            cancelSuggestions()
            if (s.suggestions.isNotEmpty()) mutableState.update { it.copy(suggestions = emptyList()) }
            return
        }
        val providerId = provider.descriptor.id
        val catalog = s.draft.catalog ?: s.capabilities?.defaultCatalog
        val key = TagSuggestionCache.key(term, catalog)
        if (key == suggestKey && suggestJob?.isActive == true) return
        cancelSuggestions()
        val now = clock()
        suggestionCache.get(providerId, term, catalog)?.let { cached ->
            // A cached answer costs no request; once the pause is over its note goes away too.
            val pausedMs = if (now < suggestionsPausedUntil) state.value.suggestionsPausedMs else null
            mutableState.update { it.copy(suggestions = cached, suggestionsPausedMs = pausedMs) }
            return
        }
        if (now < suggestionsPausedUntil) {
            mutableState.update { it.copy(suggestions = emptyList(), suggestionsPausedMs = suggestionsPausedUntil - now) }
            return
        }
        suggestKey = key
        suggestJob = viewModelScope.launch {
            delay(SUGGESTION_DEBOUNCE_MS)
            val list = try {
                repository.tagSuggestions(providerId, term, catalog).also { suggestionCache.put(providerId, term, catalog, it) }
            } catch (error: BridgeException) {
                if (error.kind == ErrorKind.Cancelled) throw error
                Log.w(TAG, "Search tag suggestions failed: ${error.kind}")
                if (error.kind == ErrorKind.RateLimited || error.kind == ErrorKind.QuotaExhausted) {
                    val pause = error.retryAfterMs?.takeIf { it > 0 } ?: SUGGESTION_PAUSE_MS
                    suggestionsPausedUntil = clock() + pause
                    mutableState.update { it.copy(suggestionsPausedMs = pause) }
                }
                null
            }
            if (mutableState.value.draft.text.trim() == term) {
                // The pause note stays only while a rate-limit pause is still running.
                val paused = list == null && clock() < suggestionsPausedUntil
                mutableState.update {
                    it.copy(suggestions = list.orEmpty(), suggestionsPausedMs = if (paused) it.suggestionsPausedMs else null)
                }
            }
        }
    }

    private fun cancelSuggestions() {
        suggestJob?.cancel()
        suggestJob = null
        suggestKey = null
    }

    /**
     * Uses a suggested tag. A provider that searches by tag id makes it the active exact tag (it
     * replaces the typed words; typing words later replaces the tag). Otherwise it becomes a
     * required tag when the provider filters by tag name, else it replaces the typed text. The
     * suggestions close.
     */
    fun addTag(tag: TagSuggestion) {
        cancelSuggestions()
        val caps = state.value.capabilities
        val byId = caps?.tagIdFilter == true && tag.id.isNotBlank()
        val byTag = state.value.controls?.tags == true
        edit { d ->
            when {
                byId -> d.withActiveTag(ActiveTag(tag.id, tag.name))
                byTag -> d.copy(text = "", tags = appendTag(d.tags, tag.name))
                else -> d.copy(text = tag.name)
            }
        }
        mutableState.update { it.copy(suggestions = emptyList()) }
    }

    /** Removes the active exact tag: the search is by words again. */
    fun removeActiveTag() = edit { it.withActiveTag(null) }

    // Categories, sort, colour --------------------------------------------------------------------

    /** The last selected category cannot be deselected (a search always has one). */
    fun toggleCategory(category: WallpaperCategory) {
        val caps = state.value.capabilities ?: return
        edit { d ->
            val current = d.categories.ifEmpty { caps.defaultCategories }
            val next = if (category in current) current - category else current + category
            if (next.isEmpty()) d else d.copy(categories = next)
        }
    }

    fun applySort(sort: SortKey, timeRange: TimeRange?) = edit { it.copy(sort = sort, timeRange = timeRange) }

    /**
     * Applies one colour the user picked (replacing any palette): the swatch shows it; the query
     * uses its provider match with a `Native` colour filter, the colour itself otherwise.
     */
    fun applyColour(rgb: Int) {
        val anyColour = state.value.colourControls?.acceptsAnyColour == true
        edit {
            it.withoutColour().copy(
                requestedColor = rgb,
                providerColor = rgb.takeIf { c -> anyColour || c in palette() },
                paletteMatch = it.paletteMatch,
            )
        }
        if (anyColour) return
        viewModelScope.launch {
            val match = try {
                colourResolver(rgb)
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeException) {
                Log.w(TAG, "Nearest colour failed: ${e.kind}")
                null
            }
            // Ignore a late answer when the user already picked something else.
            if (mutableState.value.draft.requestedColor == rgb) edit { it.copy(providerColor = match) }
        }
    }

    fun clearColour() = edit { it.withoutColour() }

    // Palette search ------------------------------------------------------------------------------

    /**
     * Uses [colours] as the colour choice: none clears it, one is a plain colour search, two to five
     * are a palette search when the provider declares it (otherwise only the first colour is used).
     */
    fun applyColours(colours: List<Int>) {
        val distinct = colours.distinct()
        val multi = state.value.colourControls?.multiColour == true
        when {
            distinct.isEmpty() -> clearColour()
            distinct.size == 1 || !multi -> applyColour(distinct.first())
            else -> edit { it.withPalette(distinct) }
        }
    }

    /** A quick swatch in palette mode: selects it, or deselects it when already chosen. */
    fun toggleColour(rgb: Int) = applyColours(toggledColour(state.value.draft.selectedColours, rgb))

    /** Adds a colour from the wheel to the selection (palette mode); a full palette is unchanged. */
    fun addColour(rgb: Int) = applyColours(addedColour(state.value.draft.selectedColours, rgb))

    fun removeColour(rgb: Int) = applyColours(state.value.draft.selectedColours - rgb)

    fun setPaletteMatch(match: PaletteMatch) = edit { it.copy(paletteMatch = match) }

    // Advanced filters ----------------------------------------------------------------------------

    fun setOrientation(orientation: OrientationFilter) {
        edit { it.copy(orientation = orientation) }
        refreshPresets()
    }

    fun setFitMyScreen(enabled: Boolean) = edit { it.copy(fitMyScreen = enabled) }

    /** Choosing a size mode for the first time fills the inputs with this device's size. */
    fun setResolutionMode(mode: ResolutionMode) = edit { d ->
        if (mode == ResolutionMode.Any || d.resolution() != null) {
            d.copy(resolutionMode = mode)
        } else {
            val preset = state.value.resolutionPresets.firstOrNull()
            d.copy(
                resolutionMode = mode,
                resolutionWidth = preset?.width?.toString().orEmpty(),
                resolutionHeight = preset?.height?.toString().orEmpty(),
            )
        }
    }

    fun setResolutionWidth(text: String) = edit { it.copy(resolutionWidth = text.filter(Char::isDigit).take(SearchDraft.MAX_DIMENSION_DIGITS)) }

    fun setResolutionHeight(text: String) = edit { it.copy(resolutionHeight = text.filter(Char::isDigit).take(SearchDraft.MAX_DIMENSION_DIGITS)) }

    fun applyResolutionPreset(size: Resolution) =
        edit { it.copy(resolutionWidth = size.width.toString(), resolutionHeight = size.height.toString()) }

    /** A ratio that contradicts the orientation switches the orientation (the summary shows it). */
    fun setRatio(ratio: AspectRatioSpec?) {
        edit { it.copy(ratio = ratio, orientation = it.orientation.reconciledWith(ratio)) }
        refreshPresets()
    }

    fun setFileType(type: FileType?) = edit { it.copy(fileType = type) }

    fun setTags(tags: String) = edit { it.copy(tags = tags) }

    /** Catalogue choice; clearing the typed suggestions, which belong to the previous catalogue. */
    fun setCatalog(catalog: Catalog) {
        edit { it.copy(catalog = catalog) }
        scheduleSuggestions(state.value.draft.text)
    }

    fun toggleRating(rating: ContentRating) {
        if (state.value.ratingAvailability[rating] != RatingAvailability.Available) return
        edit { d ->
            val next = if (rating in d.ratings) d.ratings - rating else d.ratings + rating
            d.copy(ratings = next.ifEmpty { listOf(ContentRating.Safe) })
        }
    }

    /** Resets the advanced filters to their defaults; words, colour, categories and sort stay. */
    fun resetFilters() = edit {
        val fresh = state.value.capabilities?.let { caps -> SearchDraft.initial(caps, state.value.defaultOrientation) } ?: SearchDraft()
        it.copy(
            orientation = fresh.orientation,
            fitMyScreen = fresh.fitMyScreen,
            resolutionMode = ResolutionMode.Any,
            resolutionWidth = "",
            resolutionHeight = "",
            ratio = null,
            fileType = null,
            ratings = fresh.ratings,
            tags = "",
        )
    }

    // Recent searches -----------------------------------------------------------------------------

    fun deleteRecent(entry: SearchHistoryEntry) {
        mutableState.update { s -> s.copy(recents = s.recents.filterNot { it.id == entry.id }) }
        viewModelScope.launch { guarded("delete recent") { history.delete(entry.id) } }
    }

    fun clearRecents() {
        mutableState.update { it.copy(recents = emptyList()) }
        viewModelScope.launch { guarded("clear recents") { history.clear() } }
    }

    // Saved searches ------------------------------------------------------------------------------

    fun openSaveDialog() {
        if (state.value.canSubmit) mutableState.update { it.copy(saveDialog = SaveSearchDialog()) }
    }

    fun dismissSaveDialog() = mutableState.update { it.copy(saveDialog = null) }

    /** Saves the current form as [name] (1 to 80 characters); a duplicate name shows an inline error. */
    fun saveSearch(name: String) {
        val provider = state.value.provider ?: return
        validateSavedSearchName(name)?.let { error ->
            mutableState.update { it.copy(saveDialog = SaveSearchDialog(error = error)) }
            return
        }
        val query = currentQuery() ?: return
        mutableState.update { it.copy(saveDialog = SaveSearchDialog(saving = true)) }
        viewModelScope.launch {
            try {
                val saved = repository.saveSearch(provider.descriptor.id, name.trim(), query)
                mutableState.update { s ->
                    s.copy(savedSearches = listOf(saved) + s.savedSearches.filterNot { it.id == saved.id }, saveDialog = null)
                }
            } catch (error: BridgeException) {
                if (error.kind == ErrorKind.Cancelled) throw error
                val shown = when (error.kind) {
                    ErrorKind.AlreadyExists -> SaveSearchError.Duplicate
                    else -> SaveSearchError.Failed
                }
                mutableState.update { it.copy(saveDialog = SaveSearchDialog(error = shown)) }
            }
        }
    }

    fun deleteSavedSearch(saved: SavedSearch) {
        mutableState.update { s -> s.copy(savedSearches = s.savedSearches.filterNot { it.id == saved.id }) }
        viewModelScope.launch {
            guarded("delete saved search") { repository.deleteSavedSearch(saved.id) } ?: reloadSavedSearches()
        }
    }

    private suspend fun reloadSavedSearches() {
        val provider = state.value.provider ?: return
        guarded("saved searches") { repository.savedSearches(provider.descriptor.id) }
            ?.let { list -> mutableState.update { it.copy(savedSearches = list) } }
    }

    /**
     * The query of a saved search, to run as it was saved; never rebuilt from the current form. Only
     * "Fit my screen" follows the current rule and screen: a search saved under an older, stricter
     * rule or on another screen would otherwise filter out almost everything.
     */
    fun runSavedSearch(saved: SavedSearch): SearchQuery {
        draftStore.clear(state.value.provider?.descriptor?.id)
        return saved.query.withCurrentFitPolicy(repository.screenSpec())
    }

    // Submit ----------------------------------------------------------------------------------------

    /**
     * The query to run, or null while Search is not enabled. Words are saved to the recent
     * searches when history is enabled; the write outlives the screen.
     */
    fun submit(): SearchQuery? {
        val s = state.value
        val provider = s.provider ?: return null
        val query = currentQuery() ?: return null
        val words = query.text
        // A submitted search becomes Explore's query, which seeds the next opening.
        draftStore.clear(provider.descriptor.id)
        if (historyEnabled && words.isNotBlank()) {
            appScope.launch { guarded("save recent") { history.add(provider.descriptor.id, words) } }
        }
        return query
    }

    /**
     * Display name of the exact tag the last [submit] searched (null when it searched no tag id), so
     * the screen showing the results can name it.
     */
    fun submittedTagName(query: SearchQuery): String? =
        query.tagId?.let { id -> state.value.draft.activeTag?.takeIf { it.id == id }?.name }

    // Internals ---------------------------------------------------------------------------------------

    /** The query of the current form, or null while the form cannot be submitted. */
    private fun currentQuery(): SearchQuery? {
        val s = state.value
        val caps = s.capabilities ?: return null
        if (!s.canSubmit) return null
        return s.draft.toQuery(caps, s.availableRatings, repository.screenSpec())
    }

    private fun palette(): List<Int> = state.value.capabilities?.colorPalette.orEmpty()

    private fun edit(transform: (SearchDraft) -> SearchDraft) {
        val next = transform(mutableState.value.draft)
        // Before the context is read the draft is not complete; saving it would hide the restore.
        val providerId = mutableState.value.provider?.descriptor?.id
        if (mutableState.value.load == SearchLoad.Ready) saveDraft(next, providerId) else draftEdited = true
        mutableState.update { it.copy(draft = next) }
    }

    private fun refreshPresets() {
        val orientation = mutableState.value.draft.orientation
        mutableState.update { it.copy(resolutionPresets = resolutionPresets(repository.screenSpec(), orientation)) }
    }

    private fun saveDraft(draft: SearchDraft, providerId: ProviderId?) {
        savedState[KEY_DRAFT] = Json.encodeToString(SearchDraft.serializer(), draft)
        savedState[KEY_DRAFT_PROVIDER] = providerId
        draftStore.save(providerId, draft)
    }

    /** The saved draft; with a known [providerId], only one written for that provider. */
    private fun restoreDraft(providerId: ProviderId? = null): SearchDraft? {
        val raw = savedState.get<String>(KEY_DRAFT) ?: return draftStore.draftFor(providerId)
        val savedFor = savedState.get<String>(KEY_DRAFT_PROVIDER)
        if (providerId != null && savedFor != null && savedFor != providerId) return null
        return try {
            Json.decodeFromString(SearchDraft.serializer(), raw)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Saved draft discarded: ${e.javaClass.simpleName}")
            null
        }
    }

    private suspend fun loadRecents(context: SearchContext) {
        if (!context.historyEnabled) return
        guarded("recents") { history.recent(context.provider.descriptor.id, RECENT_SEARCH_LIMIT) }
            ?.let { list -> mutableState.update { it.copy(recents = list) } }
    }

    /**
     * Quick swatches: the fixed anchors as they are when any colour is accepted (or only a palette
     * search exists), else resolved to the provider palette.
     */
    private suspend fun resolveQuickColours(controls: ColourControls, palette: List<Int>) {
        if (!controls.any) return
        if (controls.colour != FilterSupport.Native || palette.isEmpty()) {
            mutableState.update { it.copy(quickColours = QUICK_COLOUR_ANCHORS) }
            return
        }
        val resolved = QUICK_COLOUR_ANCHORS.mapNotNull { anchor ->
            guarded("quick colour") { repository.nearestColour(palette, anchor) }
        }.distinct()
        mutableState.update { it.copy(quickColours = resolved) }
    }

    /** Secondary engine calls are logged and ignored: they never block the form. */
    private suspend fun <T> guarded(what: String, block: suspend () -> T): T? = try {
        block()
    } catch (error: BridgeException) {
        if (error.kind == ErrorKind.Cancelled) throw error
        Log.w(TAG, "Search $what failed: ${error.kind}")
        null
    }

    private companion object {
        const val TAG = "Search"
        const val KEY_DRAFT = "search.draft"
        const val KEY_DRAFT_PROVIDER = "search.draft.provider"
        const val SUGGESTION_DEBOUNCE_MS = 450L
        const val SUGGESTION_MIN_CHARS = 2

        /** Suggestion pause after a rate limit without a `Retry-After` (a per-minute window). */
        const val SUGGESTION_PAUSE_MS = 60_000L
    }
}

/** The sort and period shown for a draft (what the query would use). */
fun SearchUiState.effectiveSort(): SortKey? = capabilities?.let { draft.effectiveSort(it) }

fun SearchUiState.effectiveTimeRange(): TimeRange? = capabilities?.let { draft.effectiveTimeRange(it) }
