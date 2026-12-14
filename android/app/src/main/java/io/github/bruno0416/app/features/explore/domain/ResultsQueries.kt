package io.github.bruno0416.app.features.explore.domain

import io.github.bruno0416.app.core.query.QueryDefaults
import io.github.bruno0416.app.core.query.colourSupport
import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.MAX_PALETTE_COLORS
import io.github.bruno0416.app.core.model.PaletteMatch
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey

/**
 * Pure builders of the queries behind "see more like this" taps (a tag, a colour, a similar
 * wallpaper). Each starts from the provider's default query and sets only what the provider
 * declares it can honour; a null result means the provider cannot answer that kind of request, so
 * the caller must not offer the tap.
 */

/** Wallpapers with [tagName]: by tag id when the provider filters on it, else by tag, else by text. */
fun tagResultsQuery(
    caps: Capabilities,
    defaults: QueryDefaults,
    tagId: String?,
    tagName: String,
): SearchQuery? {
    val name = tagName.trim()
    if (name.isEmpty()) return null
    val base = defaultExploreQuery(caps, defaults)
    return when {
        caps.tagIdFilter && !tagId.isNullOrBlank() -> base.copy(tagId = tagId)
        caps.tagFilters -> base.copy(requiredTags = listOf(name))
        caps.textSearch -> base.copy(
            text = name,
            sort = if (SortKey.Relevance in caps.sorts) SortKey.Relevance else base.sort,
            timeRange = if (SortKey.Relevance in caps.sorts) null else base.timeRange,
        )
        else -> null
    }
}

/**
 * Wallpapers with the colour [rgb]. A native colour filter accepts only palette colours, so any
 * other colour yields null (snap it first, see [resolveResultsQuery]); a provider that refines
 * loaded results (see [colourIsRefinement]) accepts any colour.
 */
fun colourResultsQuery(caps: Capabilities, defaults: QueryDefaults, rgb: Int): SearchQuery? =
    when (caps.colourSupport()) {
        FilterSupport.Native -> defaultExploreQuery(caps, defaults).takeIf { rgb in caps.colorPalette }?.copy(color = rgb)
        FilterSupport.LocalRefinement -> defaultExploreQuery(caps, defaults).copy(color = rgb)
        FilterSupport.Unsupported -> null
    }

/** True when the colour filter only refines the loaded results (the UI must say so). */
fun colourIsRefinement(caps: Capabilities): Boolean = caps.colourSupport() == FilterSupport.LocalRefinement

/**
 * Wallpapers close to every colour of [colours] (2 to [MAX_PALETTE_COLORS], duplicates dropped),
 * when the provider declares a multi-colour search; ranked by relevance where the provider sorts
 * by it. Null when the provider cannot answer it or the palette has the wrong size.
 */
fun paletteResultsQuery(caps: Capabilities, defaults: QueryDefaults, colours: List<Int>): SearchQuery? {
    val palette = colours.map { it and 0xFFFFFF }.distinct()
    if (caps.paletteSearch == FilterSupport.Unsupported || palette.size !in 2..MAX_PALETTE_COLORS) return null
    val base = defaultExploreQuery(caps, defaults)
    val byRelevance = SortKey.Relevance in caps.sorts
    return base.copy(
        color = null,
        palette = palette,
        paletteMatch = PaletteMatch.All,
        sort = if (byRelevance) SortKey.Relevance else base.sort,
        timeRange = if (byRelevance) null else base.timeRange,
        seed = if (byRelevance) null else base.seed,
    )
}

/** True when a multi-colour search only refines the loaded results (the UI must say so). */
fun paletteIsRefinement(caps: Capabilities): Boolean = caps.paletteSearch == FilterSupport.LocalRefinement

/** Wallpapers similar to [externalId], when the provider supports it. */
fun similarResultsQuery(caps: Capabilities, defaults: QueryDefaults, externalId: String): SearchQuery? =
    if (caps.similar && externalId.isNotBlank()) {
        defaultExploreQuery(caps, defaults).copy(similarTo = externalId)
    } else {
        null
    }

/** A "see more like this" request from another screen (the viewer's tags, colours, similar). */
sealed interface ResultsRequest {
    data class Tag(val name: String, val id: String? = null) : ResultsRequest
    data class Colour(val rgb: Int) : ResultsRequest
    data class Similar(val externalId: String) : ResultsRequest

    /** Several colours searched together ("find similar colours" with 2 to 5 swatches). */
    data class Palette(val colours: List<Int>) : ResultsRequest
}

/** The query answering [request] on a provider with [caps], or null when it cannot answer it. */
fun resultsQueryFor(caps: Capabilities, defaults: QueryDefaults, request: ResultsRequest): SearchQuery? =
    when (request) {
        is ResultsRequest.Tag -> tagResultsQuery(caps, defaults, request.id, request.name)
        is ResultsRequest.Colour -> colourResultsQuery(caps, defaults, request.rgb)
        is ResultsRequest.Similar -> similarResultsQuery(caps, defaults, request.externalId)
        is ResultsRequest.Palette -> paletteResultsQuery(caps, defaults, request.colours)
    }

/**
 * Like [resultsQueryFor], but a single colour for a provider whose colour filter is native (a
 * fixed palette, e.g. Wallhaven) is first snapped to the nearest palette colour with [nearest]
 * (the engine's OKLab match), so a wallpaper colour always finds the provider's closest one.
 */
suspend fun resolveResultsQuery(
    caps: Capabilities,
    defaults: QueryDefaults,
    request: ResultsRequest,
    nearest: suspend (palette: List<Int>, rgb: Int) -> Int?,
): SearchQuery? {
    val resolved = if (
        request is ResultsRequest.Colour &&
        caps.colourSupport() == FilterSupport.Native &&
        request.rgb !in caps.colorPalette
    ) {
        nearest(caps.colorPalette, request.rgb)?.let { ResultsRequest.Colour(it) } ?: return null
    } else {
        request
    }
    return resultsQueryFor(caps, defaults, resolved)
}
