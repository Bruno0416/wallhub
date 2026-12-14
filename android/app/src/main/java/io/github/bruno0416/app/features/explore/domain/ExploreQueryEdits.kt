package io.github.bruno0416.app.features.explore.domain

import io.github.bruno0416.app.core.query.QueryDefaults
import io.github.bruno0416.app.core.query.withOrientationChoice
import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.core.model.PaletteMatch
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TimeRange
import io.github.bruno0416.app.core.model.WallpaperCategory

/**
 * Pure edits of the Explore quick filters. They only produce a [SearchQuery]; the engine builds
 * and validates the provider request, and every option offered comes from [Capabilities].
 */

/**
 * The query a fresh Explore feed starts with: the provider's default categories and sort, and the
 * orientation preference (portrait unless the user chose otherwise) where the provider honours it.
 */
fun defaultExploreQuery(capabilities: Capabilities, defaults: QueryDefaults = QueryDefaults()): SearchQuery =
    SearchQuery(
        categories = capabilities.defaultCategories,
        sort = capabilities.defaultSort,
        timeRange = if (capabilities.defaultSort == SortKey.Toplist) capabilities.defaultTimeRange else null,
    ).withOrientationChoice(defaults.orientation, capabilities, defaults.screen)

/** Applies a sort. The top list needs a time range; other sorts do not use one. */
fun SearchQuery.withSort(sort: SortKey, capabilities: Capabilities): SearchQuery = copy(
    sort = sort,
    timeRange = if (sort == SortKey.Toplist) timeRange ?: capabilities.defaultTimeRange else null,
    seed = null,
)

/** Toggles a category; the last selected one cannot be deselected. */
fun SearchQuery.withCategoryToggled(category: WallpaperCategory): SearchQuery {
    val selected = category in categories
    if (selected && categories.size == 1) return this
    return copy(categories = if (selected) categories - category else categories + category)
}

/** Picks the top list period; ignored unless the sort is the top list and the provider declares it. */
fun SearchQuery.withTimeRange(range: TimeRange, capabilities: Capabilities): SearchQuery =
    if (sort == SortKey.Toplist && range in capabilities.timeRanges) copy(timeRange = range) else this

/**
 * What the Explore search bar shows for the feed query: the typed terms, a palette colour and
 * whether other advanced filters are active. Quick filters (sort, period, categories) are not
 * search terms.
 */
data class SearchSummary(val text: String, val colour: Int?, val hasOtherFilters: Boolean) {
    /** True when the feed shows search results rather than the plain browse feed. */
    val isActive: Boolean get() = text.isNotEmpty() || colour != null || hasOtherFilters
}

/** [tagLabel]: display name of the exact tag ([SearchQuery.tagId]); it is the search text then. */
fun SearchQuery.searchSummary(tagLabel: String? = null): SearchSummary {
    val terms = buildList {
        if (tagId != null) tagLabel?.trim()?.let(::add)
        add(text.trim())
        addAll(requiredTags.map { it.trim() })
        addAll(excludedTags.map { "-${it.trim()}" })
        uploader?.takeIf { it.isNotBlank() }?.let { add("@${it.trim()}") }
    }.filter { it.isNotEmpty() }
    // Orientation, minimum size and fit are quick filters of the home chip row, not search terms.
    val other = tagId != null || similarTo != null || fileType != null || exactResolutions.isNotEmpty() || ratios.isNotEmpty() ||
        palette.isNotEmpty()
    return SearchSummary(text = terms.joinToString(" "), colour = color, hasOtherFilters = other)
}

/**
 * The query without its search criteria (typed terms, exact tag, uploader, similar, colour, palette,
 * file type, exact sizes and ratios): the home feed with the same quick filters. A sort only a
 * search can use is corrected by `compatibleWith` when the query is applied.
 */
fun SearchQuery.withoutSearchTerms(): SearchQuery = copy(
    text = "",
    requiredTags = emptyList(),
    excludedTags = emptyList(),
    uploader = null,
    tagId = null,
    similarTo = null,
    fileType = null,
    exactResolutions = emptyList(),
    ratios = emptyList(),
    color = null,
    palette = emptyList(),
    paletteMatch = PaletteMatch.Any,
)

/** Whether a quick filter differs from the provider defaults (drives the "active" chip style). */
fun SearchQuery.isSortCustom(capabilities: Capabilities): Boolean = sort != capabilities.defaultSort

/**
 * True when an empty feed should first be widened to every orientation (keeping the search text and
 * the other filters) instead of being reset: the orientation or fit narrows it and nothing but the
 * text differs from the defaults ("reset filters" would then drop the search or reopen the same
 * empty feed).
 * Once the orientation is Any, the next empty state offers the full reset.
 */
fun emptyNeedsWiderOrientation(query: SearchQuery, capabilities: Capabilities, defaults: QueryDefaults): Boolean {
    val narrowed = query.orientation != OrientationFilter.Any || query.fit != null
    if (!narrowed) return false
    return query.copy(seed = null, text = "") == defaultExploreQuery(capabilities, defaults)
}
