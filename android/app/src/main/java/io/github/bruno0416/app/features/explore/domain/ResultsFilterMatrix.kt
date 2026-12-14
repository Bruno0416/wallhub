package io.github.bruno0416.app.features.explore.domain

import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.PaletteMatch
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.query.colourSupport

/**
 * The capability matrix of a feed: which filters a query of a given [ResultsMode] can carry on a
 * provider. It is derived only from the provider's declared [Capabilities] plus the query-form rules
 * every provider shares (no provider id appears here):
 *
 * - An exact tag id is a query of its own: it cannot be combined with words, other tags, an
 *   uploader, a file type or "similar to" (Wallhaven `id:N`; Alpha Coders `/tags/{id}`). URL
 *   parameters (categories, ratings, resolution, ratios, orientation, colour, sort) still combine.
 * - "Similar to" (Wallhaven `like:`) cannot be combined with words or an exact tag.
 * - A random sort that is served as one unpaged batch (`randomSingleBatch`, Alpha Coders
 *   `/random`) cannot be combined with words or an exact tag.
 * - Hidden tags excluded natively are not applied to an exact tag search (the engine reports
 *   `NotApplicable`); excluded locally they apply to every mode.
 *
 * The screens render only the controls allowed here and [SearchQuery.compatibleWith] drops whatever
 * the mode cannot carry, so an incompatible combination is never sent.
 */

/** What a feed is searching for; decides which filters can combine with it. */
enum class ResultsMode {
    /** The provider's catalogue with filters only (no words, tag, colour or similar). */
    Browse,

    /** Free words (and, where declared, required/excluded tags). */
    Text,

    /** One exact provider tag id. */
    TagId,

    /** One colour. */
    Colour,

    /** Several colours searched together. */
    Palette,

    /** Wallpapers similar to one wallpaper. */
    Similar,
}

/** The mode of a query: similar, then exact tag, then words, then palette, then colour. */
fun SearchQuery.resultsMode(): ResultsMode = when {
    similarTo != null -> ResultsMode.Similar
    tagId != null -> ResultsMode.TagId
    text.isNotBlank() || requiredTags.isNotEmpty() || excludedTags.isNotEmpty() || uploader != null -> ResultsMode.Text
    palette.isNotEmpty() -> ResultsMode.Palette
    color != null -> ResultsMode.Colour
    else -> ResultsMode.Browse
}

/** How the user's hidden tags apply to a feed of a mode (the engine's per-page report refines it). */
enum class HiddenTagsApplicability { Native, LocalRefinement, NotApplicable }

/** The filters a mode allows on a provider; a false/empty entry means "do not offer the control". */
data class ResultsFilters(
    val sorts: List<SortKey>,
    /** The top list period (only meaningful while the sort is the top list). */
    val timeRange: Boolean,
    val orientation: Boolean,
    val fit: Boolean,
    val minResolution: Boolean,
    val ratios: Boolean,
    val categories: Boolean,
    val ratings: Boolean,
    val colour: FilterSupport,
    val palette: FilterSupport,
    val catalog: Boolean,
    /** Free words can be added. */
    val text: Boolean,
    /** Required/excluded tags can be added. */
    val tags: Boolean,
    val fileType: Boolean,
    val hiddenTags: HiddenTagsApplicability,
) {
    /** Sort chip: only with a choice to make. */
    val sortChoice: Boolean get() = sorts.size > 1
}

/** The matrix entry of [mode] on a provider with [caps]. Pure; see the file comment for the rules. */
fun resultsFilters(caps: Capabilities, mode: ResultsMode): ResultsFilters {
    val exclusive = mode == ResultsMode.TagId || mode == ResultsMode.Similar
    val withTerms = exclusive || mode == ResultsMode.Text
    val sorts = if (caps.randomSingleBatch && withTerms) caps.sorts - SortKey.Random else caps.sorts
    return ResultsFilters(
        sorts = sorts,
        timeRange = SortKey.Toplist in sorts && caps.timeRanges.isNotEmpty(),
        orientation = caps.orientation != FilterSupport.Unsupported,
        fit = caps.fitScreen != FilterSupport.Unsupported,
        minResolution = caps.minResolution,
        ratios = caps.ratios,
        categories = caps.categories.size > 1,
        ratings = caps.ratings.size > 1,
        colour = caps.colourSupport(),
        palette = caps.paletteSearch,
        catalog = caps.catalogs.size > 1,
        text = caps.textSearch && !exclusive,
        tags = caps.tagFilters && mode != ResultsMode.TagId,
        fileType = caps.fileTypes.isNotEmpty() && mode != ResultsMode.TagId,
        hiddenTags = when (caps.tagExclusion) {
            FilterSupport.Native -> if (mode == ResultsMode.TagId) HiddenTagsApplicability.NotApplicable else HiddenTagsApplicability.Native
            FilterSupport.LocalRefinement -> HiddenTagsApplicability.LocalRefinement
            FilterSupport.Unsupported -> HiddenTagsApplicability.NotApplicable
        },
    )
}

/** The matrix entry of this query's own mode. */
fun SearchQuery.allowedFilters(caps: Capabilities): ResultsFilters = resultsFilters(caps, resultsMode())

/**
 * This query without anything its mode cannot carry on [caps]: an exact tag drops words, other
 * tags, uploader, file type and "similar to"; "similar to" drops words and an exact tag; a sort the
 * mode does not allow falls back to the provider default (or the first allowed one). The criterion
 * itself (tag id, similar, colour, palette) is never dropped.
 */
fun SearchQuery.compatibleWith(caps: Capabilities): SearchQuery {
    var q = this
    when (resultsMode()) {
        ResultsMode.Similar -> q = q.copy(text = "", tagId = null)
        ResultsMode.TagId -> q = q.copy(
            text = "",
            requiredTags = emptyList(),
            excludedTags = emptyList(),
            uploader = null,
            fileType = null,
        )
        else -> Unit
    }
    val filters = q.allowedFilters(caps)
    if (q.sort !in filters.sorts) {
        // No allowed alternative (a provider with that single sort): the engine decides.
        val fallback = caps.defaultSort.takeIf { it in filters.sorts } ?: filters.sorts.firstOrNull()
        if (fallback != null) q = q.withSort(fallback, caps)
    }
    if (q.palette.isEmpty() && q.paletteMatch != PaletteMatch.Any) q = q.copy(paletteMatch = PaletteMatch.Any)
    return q
}

/** The search criterion of a query (what a Results screen is "of"); filters are not part of it. */
data class ResultsCriterion(val tagId: String?, val similarTo: String?, val colour: Int?, val palette: List<Int>)

val SearchQuery.criterion: ResultsCriterion get() = ResultsCriterion(tagId, similarTo, color, palette)

/** Removes the exact tag or "similar to" criterion, keeping every filter (back to browsing). */
fun SearchQuery.withoutCriterion(caps: Capabilities): SearchQuery =
    copy(tagId = null, similarTo = null).compatibleWith(caps)
