package io.github.bruno0416.app.features.search

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.SavedSearch
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.TagSuggestion
import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.FileType
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.PaginationKind
import io.github.bruno0416.app.core.model.ProviderDescriptor
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.RatingCapability
import io.github.bruno0416.app.core.model.ScreenSpec
import io.github.bruno0416.app.core.model.SearchHistoryEntry
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TimeRange
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.features.search.domain.SearchContext
import io.github.bruno0416.app.features.search.domain.SearchHistoryRepository
import io.github.bruno0416.app.features.search.domain.SearchRepository

val Blue = 0x0099CC
val Red = 0xCC0000
val Palette = listOf(Red, 0xFF9900, 0xFFFF00, 0x77CC33, Blue, 0x333399)

/** A Wallhaven-like provider: everything on. */
fun fullCaps() = Capabilities(
    textSearch = true,
    tagFilters = true,
    uploaderFilter = false,
    tagIdFilter = false,
    similar = false,
    fileTypes = listOf(FileType.Png, FileType.Jpeg),
    categories = WallpaperCategory.entries,
    defaultCategories = listOf(WallpaperCategory.General),
    ratings = listOf(
        RatingCapability(ContentRating.Safe, false),
        RatingCapability(ContentRating.Sketchy, false),
        RatingCapability(ContentRating.Restricted, true),
    ),
    sorts = listOf(SortKey.Relevance, SortKey.DateAdded, SortKey.Views, SortKey.Favorites, SortKey.Toplist, SortKey.Random),
    defaultSort = SortKey.DateAdded,
    sortOrder = true,
    timeRanges = listOf(TimeRange.Day, TimeRange.Week, TimeRange.Month),
    defaultTimeRange = TimeRange.Month,
    seededRandom = true,
    minResolution = true,
    exactResolutions = true,
    ratios = true,
    orientation = FilterSupport.Native,
    colorPalette = Palette,
    fitScreen = FilterSupport.Native,
    pagination = PaginationKind.Page,
    pageSize = 24,
)

/** A minimal provider: text and one sort only. */
fun bareCaps() = fullCaps().copy(
    tagFilters = false,
    fileTypes = emptyList(),
    categories = listOf(WallpaperCategory.General),
    ratings = listOf(RatingCapability(ContentRating.Safe, false)),
    sorts = listOf(SortKey.DateAdded),
    timeRanges = emptyList(),
    defaultTimeRange = null,
    minResolution = false,
    exactResolutions = false,
    ratios = false,
    orientation = FilterSupport.Unsupported,
    colorPalette = emptyList(),
    fitScreen = FilterSupport.Unsupported,
)

/** Alpha Coders-like: any colour and palettes, both refined on the loaded results. */
fun refinementCaps() = bareCaps().copy(
    colorFilter = FilterSupport.LocalRefinement,
    paletteSearch = FilterSupport.LocalRefinement,
)

/** Wallhaven with v0.3.0 palette search: native single colour, palettes refined on loaded pages. */
fun paletteRefinementCaps() = fullCaps().copy(
    colorFilter = FilterSupport.Native,
    paletteSearch = FilterSupport.LocalRefinement,
)

fun provider(
    caps: Capabilities = fullCaps(),
    hasCredential: Boolean = false,
    auth: AuthMode = AuthMode.OptionalApiKey,
    id: String = "wallhaven",
) = ProviderInfo(
    descriptor = ProviderDescriptor(id, id.replaceFirstChar { it.uppercase() }, "https://wallhaven.cc", auth, caps),
    hasCredential = hasCredential,
)

val Screen = ScreenSpec(1080, 2400)

class FakeSearchRepository(
    var caps: Capabilities = fullCaps(),
    var historyEnabled: Boolean = true,
    var hasCredential: Boolean = false,
) : SearchRepository {
    val nearestCalls = mutableListOf<Int>()

    /** Colours the fake engine maps to a palette colour; anything else maps to [Blue]. */
    val matches = mutableMapOf<Int, Int>()

    var auth: AuthMode = AuthMode.OptionalApiKey
    var providerId: String = "wallhaven"

    override suspend fun context() = SearchContext(provider(caps, hasCredential, auth, providerId), null, historyEnabled, defaultOrientation)

    override suspend fun nearestColour(palette: List<Int>, rgb: Int): Int? {
        nearestCalls += rgb
        return if (palette.isEmpty()) null else matches[rgb] ?: if (rgb in palette) rgb else Blue
    }

    override fun screenSpec() = Screen

    var defaultOrientation: DefaultOrientation = DefaultOrientation.Portrait
    var suggestions: List<TagSuggestion> = emptyList()
    val suggestionCalls = mutableListOf<String>()
    val saved = mutableListOf<SavedSearch>()
    private var nextSavedId = 1L

    override suspend fun tagSuggestions(providerId: String, term: String, catalog: Catalog?): List<TagSuggestion> {
        suggestionCalls += term
        return suggestions
    }

    override suspend fun savedSearches(providerId: String): List<SavedSearch> = saved.toList()

    override suspend fun saveSearch(providerId: String, name: String, query: SearchQuery): SavedSearch {
        if (saved.any { it.name == name }) throw BridgeException(ErrorKind.AlreadyExists)
        return SavedSearch(nextSavedId++, providerId, name, query, 0L).also { saved += it }
    }

    override suspend fun deleteSavedSearch(id: Long) {
        saved.removeAll { it.id == id }
    }
}

class FakeHistory(initial: List<String> = emptyList()) : SearchHistoryRepository {
    val entries = initial.mapIndexed { i, t -> SearchHistoryEntry(i + 1L, "wallhaven", t, i.toLong()) }.toMutableList()
    val added = mutableListOf<String>()
    var cleared = false

    override suspend fun recent(providerId: String, limit: Int) = entries.take(limit)

    override suspend fun add(providerId: String, text: String) {
        added += text
    }

    override suspend fun delete(id: Long) {
        entries.removeAll { it.id == id }
    }

    override suspend fun clear() {
        cleared = true
        entries.clear()
    }
}
