package io.github.bruno0416.app.features.search

import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.Catalog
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

const val Blue = 0x0099CC
val Palette = listOf(0xCC0000, 0xFF9900, 0xFFFF00, 0x77CC33, Blue, 0x333399)

fun testCaps() = Capabilities(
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

class FakeSearchRepository(private val caps: Capabilities = testCaps()) : SearchRepository {
    override suspend fun context() = SearchContext(
        ProviderInfo(
            ProviderDescriptor("wallhaven", "Wallhaven", "https://wallhaven.cc", AuthMode.OptionalApiKey, caps),
            hasCredential = false,
        ),
        settings = null,
        historyEnabled = true,
    )

    override suspend fun nearestColour(palette: List<Int>, rgb: Int): Int? = if (rgb in palette) rgb else Blue

    override fun screenSpec() = ScreenSpec(1080, 2400)

    override suspend fun tagSuggestions(providerId: String, term: String, catalog: Catalog?): List<TagSuggestion> = emptyList()

    override suspend fun savedSearches(providerId: String): List<SavedSearch> = emptyList()

    override suspend fun saveSearch(providerId: String, name: String, query: SearchQuery): SavedSearch =
        SavedSearch(1L, providerId, name, query, 0L)

    override suspend fun deleteSavedSearch(id: Long) = Unit
}

class FakeHistory(initial: List<String> = emptyList()) : SearchHistoryRepository {
    val entries = initial.mapIndexed { i, t -> SearchHistoryEntry(i + 1L, "wallhaven", t, i.toLong()) }.toMutableList()
    val added = mutableListOf<String>()

    override suspend fun recent(providerId: String, limit: Int) = entries.toList()

    override suspend fun add(providerId: String, text: String) {
        added += text
    }

    override suspend fun delete(id: Long) {
        entries.removeAll { it.id == id }
    }

    override suspend fun clear() = entries.clear()
}
