package io.github.bruno0416.app.features.search.domain

import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.MAX_PALETTE_COLORS
import io.github.bruno0416.app.core.model.PaletteMatch
import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.ProviderSettings
import io.github.bruno0416.app.core.model.ScreenSpec
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.query.fitFilterFor

/** Why a content rating can or cannot be chosen. */
enum class RatingAvailability { Available, NeedsKey, DisabledInSettings }

fun ratingAvailability(
    requiresAuth: Boolean,
    rating: ContentRating,
    hasCredential: Boolean,
    settings: ProviderSettings?,
): RatingAvailability = when {
    requiresAuth && !hasCredential -> RatingAvailability.NeedsKey
    rating != ContentRating.Safe && settings != null && rating !in settings.enabledRatings ->
        RatingAvailability.DisabledInSettings
    else -> RatingAvailability.Available
}

/** Availability of every rating the provider offers. */
fun ratingAvailabilities(
    provider: ProviderInfo,
    settings: ProviderSettings?,
): Map<ContentRating, RatingAvailability> =
    provider.descriptor.capabilities.ratings.associate {
        it.rating to ratingAvailability(it.requiresAuth, it.rating, provider.hasCredential, settings)
    }

/** The ratings the user may pick. */
fun Map<ContentRating, RatingAvailability>.availableRatings(): Set<ContentRating> =
    filterValues { it == RatingAvailability.Available }.keys

/**
 * Maps the user's choices to a provider-independent [SearchQuery]. Only choices the provider
 * declares in [caps] are carried; the engine remains the authority that validates the query.
 *
 * One colour goes to `SearchQuery.color`: with a `Native` colour filter the query uses
 * [SearchDraft.providerColor] (a provider palette colour), never the requested colour; with
 * `LocalRefinement` any colour is accepted, so the requested colour is used as is. Two or more
 * colours go to `SearchQuery.palette` (and `color` stays null) only when the provider declares
 * palette search.
 */
fun SearchDraft.toQuery(
    caps: Capabilities,
    availableRatings: Set<ContentRating>,
    screen: ScreenSpec?,
): SearchQuery {
    val controls = AdvancedControls.of(caps)
    val sort = effectiveSort(caps)
    // An exact tag id is a query of its own: no words, no other tags, no file type (never an
    // incompatible combination such as Wallhaven `id:N` with other terms).
    val exactTag = activeTag?.id?.takeIf { usesActiveTag(caps) }
    val (required, excluded) = if (controls.tags && exactTag == null) parseTags(tags) else emptyList<String>() to emptyList()
    val resolution = if (controls.resolution) resolution() else null
    val colours = ColourControls.of(caps)
    val multi = palette.distinct().take(MAX_PALETTE_COLORS)
        .takeIf { colours.multiColour && it.size >= SearchDraft.MIN_PALETTE_COLORS }
        .orEmpty()
    val single = if (multi.isNotEmpty()) null else singleColour(caps, colours.colour)
    return SearchQuery(
        text = if (caps.textSearch && exactTag == null) text.trim() else "",
        requiredTags = required,
        excludedTags = excluded,
        tagId = exactTag,
        fileType = fileType?.takeIf { it in controls.fileTypes && exactTag == null },
        categories = categories.filter { it in caps.categories },
        ratings = effectiveRatings(caps, availableRatings),
        sort = sort,
        timeRange = effectiveTimeRange(caps),
        minResolution = resolution.takeIf { resolutionMode == ResolutionMode.AtLeast && caps.minResolution },
        exactResolutions = listOfNotNull(resolution.takeIf { resolutionMode == ResolutionMode.Exactly && caps.exactResolutions }),
        ratios = listOfNotNull(ratio.takeIf { caps.ratios }),
        orientation = if (controls.orientation) orientation else OrientationFilter.Any,
        color = single,
        fit = if (fitMyScreen && controls.fit && screen != null) fitFilterFor(screen) else null,
        catalog = catalog?.takeIf { it in caps.catalogs },
        palette = multi,
        paletteMatch = if (multi.isNotEmpty()) paletteMatch else PaletteMatch.Any,
    )
}

/** The single colour of the query, as the provider's colour filter accepts it; null when none fits. */
private fun SearchDraft.singleColour(caps: Capabilities, support: FilterSupport): Int? = when (support) {
    FilterSupport.Native -> providerColor?.takeIf { it in caps.colorPalette }
    FilterSupport.LocalRefinement -> requestedColor
    FilterSupport.Unsupported -> null
}

/** True when the query carries words, a colour, a palette or any filter beyond categories and sort. */
fun SearchQuery.hasSearchTerms(): Boolean =
    text.isNotBlank() || requiredTags.isNotEmpty() || excludedTags.isNotEmpty() || tagId != null || color != null ||
        palette.isNotEmpty() ||
        fileType != null || minResolution != null || exactResolutions.isNotEmpty() || ratios.isNotEmpty() ||
        orientation != OrientationFilter.Any || fit != null ||
        (ratings.isNotEmpty() && ratings != listOf(ContentRating.Safe))

/**
 * Restores a draft from a query handed in by the caller (for example the current Explore query).
 * The colour in a query is already a provider colour, so it is both requested and applied. An exact
 * tag id becomes the active tag, named [tagName] when the caller knows it (empty otherwise).
 */
fun SearchDraft.Companion.fromQuery(
    query: SearchQuery,
    caps: Capabilities,
    defaultOrientation: DefaultOrientation = DefaultOrientation.Portrait,
    tagName: String? = null,
): SearchDraft {
    if (!query.hasSearchTerms()) {
        // A plain browse query (Explore's default or a quick sort/category change): keep the
        // categories and sort, start every other control at the form defaults.
        return SearchDraft.initial(caps, defaultOrientation).copy(
            categories = query.categories.ifEmpty { caps.defaultCategories },
            sort = query.sort.takeIf { it != caps.defaultSort && it in caps.sorts },
            timeRange = query.timeRange,
            catalog = query.catalog,
        )
    }
    val exact = query.exactResolutions.firstOrNull()
    val resolution = query.minResolution ?: exact
    return SearchDraft(
        text = query.text,
        categories = query.categories.ifEmpty { caps.defaultCategories },
        requestedColor = query.color,
        providerColor = query.color,
        sort = query.sort.takeIf { it in caps.sorts },
        timeRange = query.timeRange,
        orientation = query.orientation,
        fitMyScreen = query.fit != null,
        resolutionMode = when {
            query.minResolution != null -> ResolutionMode.AtLeast
            exact != null -> ResolutionMode.Exactly
            else -> ResolutionMode.Any
        },
        resolutionWidth = resolution?.width?.toString().orEmpty(),
        resolutionHeight = resolution?.height?.toString().orEmpty(),
        ratio = query.ratios.firstOrNull(),
        fileType = query.fileType,
        ratings = query.ratings.ifEmpty { listOf(ContentRating.Safe) },
        tags = (query.requiredTags + query.excludedTags.map { "-$it" }).joinToString(", "),
        catalog = query.catalog,
        palette = query.palette,
        paletteMatch = query.paletteMatch,
        activeTag = query.tagId?.let { ActiveTag(it, tagName.orEmpty()) },
    )
}
