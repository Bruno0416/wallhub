package io.github.bruno0416.app.features.search.presentation.state

import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.SavedSearch
import io.github.bruno0416.app.core.model.TagSuggestion
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.Resolution
import io.github.bruno0416.app.core.model.SearchHistoryEntry
import io.github.bruno0416.app.features.search.domain.AdvancedControls
import io.github.bruno0416.app.features.search.domain.ColourControls
import io.github.bruno0416.app.features.search.domain.RatingAvailability
import io.github.bruno0416.app.features.search.domain.SaveSearchError
import io.github.bruno0416.app.features.search.domain.SearchDraft
import io.github.bruno0416.app.features.search.domain.advancedCount
import io.github.bruno0416.app.features.search.domain.availableRatings
import io.github.bruno0416.app.features.search.domain.canSubmit

/** Whether the provider context (capabilities) has been read. */
sealed interface SearchLoad {
    data object Loading : SearchLoad
    data class Failed(val kind: ErrorKind) : SearchLoad
    data object Ready : SearchLoad
}

/**
 * Everything the Search screen shows. The [draft] is available from the first frame (so typing
 * never waits for the engine); controls appear once [load] is [SearchLoad.Ready].
 */
data class SearchUiState(
    val load: SearchLoad = SearchLoad.Loading,
    val provider: ProviderInfo? = null,
    val draft: SearchDraft = SearchDraft(),
    val ratingAvailability: Map<ContentRating, RatingAvailability> = emptyMap(),
    /**
     * Quick swatches: fixed hues, resolved to the provider palette for a `Native` colour filter and
     * used as they are when any colour is accepted. Empty without a colour filter.
     */
    val quickColours: List<Int> = emptyList(),
    val recents: List<SearchHistoryEntry> = emptyList(),
    val resolutionPresets: List<Resolution> = emptyList(),
    /** Orientation preference the form's "default" filters are measured against. */
    val defaultOrientation: DefaultOrientation = DefaultOrientation.Portrait,
    /** Tag autocomplete entries for the typed text; empty unless the provider offers them. */
    val suggestions: List<TagSuggestion> = emptyList(),
    /**
     * Set when the provider rate-limited the suggestions: how long (ms, from that moment) no new
     * suggestion is requested. Typing and searching keep working.
     */
    val suggestionsPausedMs: Long? = null,
    /** Searches saved for the active provider. */
    val savedSearches: List<SavedSearch> = emptyList(),
    /** The "save this search" dialog; null while closed. */
    val saveDialog: SaveSearchDialog? = null,
) {
    val capabilities: Capabilities? get() = provider?.descriptor?.capabilities
    val controls: AdvancedControls? get() = capabilities?.let(AdvancedControls::of)
    val availableRatings: Set<ContentRating> get() = ratingAvailability.availableRatings()
    val colourControls: ColourControls? get() = capabilities?.let(ColourControls::of)

    /** The provider honours one colour or a palette: the colour section is shown. */
    val hasColourFilter: Boolean get() = colourControls?.any == true

    val advancedCount: Int
        get() = capabilities?.let { draft.advancedCount(it, availableRatings, defaultOrientation) } ?: 0

    /**
     * The provider needs the user's own key (or connected account) and none is stored: the form
     * cannot be used yet.
     */
    val needsApiKey: Boolean
        get() = provider?.let { it.descriptor.auth.requiresCredential && !it.hasCredential } == true

    /** The credential the provider needs is an account, not a key: picks the setup copy. */
    val needsAccount: Boolean get() = provider?.descriptor?.auth == AuthMode.OAuthAccount

    val canSubmit: Boolean
        get() = load == SearchLoad.Ready && !needsApiKey &&
            capabilities?.let { draft.canSubmit(it, availableRatings, defaultOrientation) } == true
}

/** State of the save-search dialog: an inline [error] under the name field, and a request in flight. */
data class SaveSearchDialog(val error: SaveSearchError? = null, val saving: Boolean = false)
