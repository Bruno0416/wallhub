package io.github.bruno0416.app.features.search.domain

import io.github.bruno0416.app.core.model.AspectRatioSpec
import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.FileType
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.core.model.PaletteMatch
import io.github.bruno0416.app.core.model.Resolution
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TimeRange
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.core.query.resolve
import kotlinx.serialization.Serializable

/**
 * An exact provider tag: its provider [id] (what the query sends) and its display [name] (what the
 * chip shows; may be empty when only the id is known, e.g. a restored query).
 */
@Serializable
data class ActiveTag(val id: String, val name: String)

/** How the resolution value is applied. */
@Serializable
enum class ResolutionMode { Any, AtLeast, Exactly }

/** Why the resolution inputs are not usable. */
enum class ResolutionError { Invalid }

/**
 * What the user has chosen in the Search form. It only holds choices (the engine validates and
 * normalises the resulting query); text fields keep the raw strings so half-typed input survives.
 *
 * It is `@Serializable` so the ViewModel can keep it in `SavedStateHandle` across process death.
 */
@Serializable
data class SearchDraft(
    val text: String = "",
    /** Chosen categories. Empty means the provider default. */
    val categories: List<WallpaperCategory> = emptyList(),
    /** The colour the user asked for (what the swatch shows), `0xRRGGBB`. */
    val requestedColor: Int? = null,
    /** The provider palette colour the query uses; the nearest match of [requestedColor]. */
    val providerColor: Int? = null,
    /** Null lets the form pick: relevance with words, the provider default without. */
    val sort: SortKey? = null,
    val timeRange: TimeRange? = null,
    val orientation: OrientationFilter = DEFAULT_ORIENTATION,
    val fitMyScreen: Boolean = false,
    val resolutionMode: ResolutionMode = ResolutionMode.Any,
    val resolutionWidth: String = "",
    val resolutionHeight: String = "",
    val ratio: AspectRatioSpec? = null,
    val fileType: FileType? = null,
    val ratings: List<ContentRating> = listOf(ContentRating.Safe),
    /** Comma separated; a leading `-` excludes the tag. */
    val tags: String = "",
    /** Catalogue to browse; null means the provider default. Only offered with several catalogues. */
    val catalog: Catalog? = null,
    /**
     * Several colours searched together (2 to `MAX_PALETTE_COLORS`, `0xRRGGBB`), or empty. When
     * non-empty, [requestedColor] and [providerColor] are null: one colour is never a palette.
     */
    val palette: List<Int> = emptyList(),
    /** How [palette] is matched; only meaningful with two or more colours. */
    val paletteMatch: PaletteMatch = PaletteMatch.Any,
    /**
     * An exact provider tag picked from the suggestions (providers with `tagIdFilter`). It is a
     * criterion of its own: while set, the query carries only the tag id (no words, no other tags),
     * and typing words replaces it (see [withText]).
     */
    val activeTag: ActiveTag? = null,
) {
    /**
     * [text] typed by the user. Words and an exact tag never combine, so non-blank words replace
     * the active tag (the chip disappears); clearing the field keeps it.
     */
    fun withText(text: String): SearchDraft =
        if (activeTag != null && text.isNotBlank()) copy(text = text, activeTag = null) else copy(text = text)

    /** Picks [tag] as the exact tag: it replaces the typed words. */
    fun withActiveTag(tag: ActiveTag?): SearchDraft = if (tag == null) copy(activeTag = null) else copy(activeTag = tag, text = "")

    /** The resolution typed by the user, or null when mode is Any or the input is unusable. */
    fun resolution(): Resolution? {
        if (resolutionMode == ResolutionMode.Any) return null
        val w = parseDimension(resolutionWidth) ?: return null
        val h = parseDimension(resolutionHeight) ?: return null
        return Resolution(w, h)
    }

    /** Non-null while a resolution mode is chosen but the inputs are not two valid sizes. */
    fun resolutionError(): ResolutionError? =
        if (resolutionMode != ResolutionMode.Any && resolution() == null) ResolutionError.Invalid else null

    val hasColour: Boolean get() = requestedColor != null || palette.size >= MIN_PALETTE_COLORS

    /** The colours the user picked, in order: the palette, or the single colour. */
    val selectedColours: List<Int> get() = palette.ifEmpty { listOfNotNull(requestedColor) }

    companion object {
        /** Figma default: Portrait (this is a phone app). */
        val DEFAULT_ORIENTATION: OrientationFilter = OrientationFilter.Portrait

        const val MAX_DIMENSION_DIGITS: Int = 5

        /** Fewest colours of a palette search; one colour is a plain colour search. */
        const val MIN_PALETTE_COLORS: Int = 2

        /** Largest accepted width or height in pixels (16K is 15360). */
        const val MAX_DIMENSION: Int = 20_000

        fun parseDimension(text: String): Int? {
            val t = text.trim()
            if (t.isEmpty() || t.length > MAX_DIMENSION_DIGITS || !t.all { it in '0'..'9' }) return null
            return t.toInt().takeIf { it in 1..MAX_DIMENSION }
        }

        /**
         * A fresh draft with the provider's default categories and the orientation preference
         * (portrait unless the user chose otherwise; fit-my-screen where the provider supports it).
         */
        fun initial(caps: Capabilities, defaultOrientation: DefaultOrientation = DefaultOrientation.Portrait): SearchDraft {
            val settings = defaultOrientation.resolve(caps, hasScreen = true)
            return SearchDraft(
                categories = caps.defaultCategories,
                orientation = settings.orientation,
                fitMyScreen = settings.fit,
            )
        }
    }
}

/**
 * The orientation to use once [ratio] is chosen: an orientation that contradicts the ratio
 * (Portrait with 16:9, Landscape with 9:16) follows the ratio (a square ratio relaxes it to Any),
 * so the query never combines a ratio with an orientation that excludes it.
 */
fun OrientationFilter.reconciledWith(ratio: AspectRatioSpec?): OrientationFilter {
    if (ratio == null || this == OrientationFilter.Any) return this
    val ratioOrientation = when {
        ratio.width > ratio.height -> OrientationFilter.Landscape
        ratio.width < ratio.height -> OrientationFilter.Portrait
        else -> OrientationFilter.Any
    }
    return if (ratioOrientation == this) this else ratioOrientation
}

/** Splits the tag input into `(required, excluded)`; blanks and a bare `-` are dropped. */
fun parseTags(input: String): Pair<List<String>, List<String>> {
    val required = mutableListOf<String>()
    val excluded = mutableListOf<String>()
    for (raw in input.split(',')) {
        val token = raw.trim()
        when {
            token.isEmpty() || token == "-" -> Unit
            token.startsWith("-") -> excluded += token.substring(1).trim()
            else -> required += token
        }
    }
    return required.distinct() to excluded.distinct()
}

/**
 * Sort the query uses: the chosen one when supported, else relevance for words, else the default.
 * A random sort served as one unpaged batch cannot be combined with words or an exact tag, so it
 * falls back to the default then.
 */
fun SearchDraft.effectiveSort(caps: Capabilities): SortKey {
    sort?.takeIf { it in sortsAllowed(caps) }?.let { return it }
    return if (text.isNotBlank() && SortKey.Relevance in caps.sorts) SortKey.Relevance else caps.defaultSort
}

/** The sorts the draft can use: a single-batch random sort is dropped with words or an exact tag. */
fun SearchDraft.sortsAllowed(caps: Capabilities): List<SortKey> {
    val withTerms = text.isNotBlank() || usesActiveTag(caps)
    return if (caps.randomSingleBatch && withTerms) caps.sorts - SortKey.Random else caps.sorts
}

/** True when the query will search the exact [SearchDraft.activeTag] (the provider filters by tag id). */
fun SearchDraft.usesActiveTag(caps: Capabilities): Boolean = activeTag != null && caps.tagIdFilter

/** The toplist period the query uses, or null when the sort is not Toplist or has no periods. */
fun SearchDraft.effectiveTimeRange(caps: Capabilities): TimeRange? {
    if (effectiveSort(caps) != SortKey.Toplist || caps.timeRanges.isEmpty()) return null
    return timeRange?.takeIf { it in caps.timeRanges } ?: caps.defaultTimeRange ?: caps.timeRanges.first()
}

/** Which advanced controls the provider offers, derived only from [Capabilities]. */
data class AdvancedControls(
    val orientation: Boolean,
    val orientationIsLocal: Boolean,
    val fit: Boolean,
    val fitIsLocal: Boolean,
    val resolution: Boolean,
    val exactResolution: Boolean,
    val ratios: Boolean,
    val tags: Boolean,
    val fileTypes: List<FileType>,
    val ratings: Boolean,
) {
    val any: Boolean
        get() = orientation || fit || resolution || ratios || tags || fileTypes.isNotEmpty() || ratings

    companion object {
        fun of(caps: Capabilities): AdvancedControls = AdvancedControls(
            orientation = caps.orientation != FilterSupport.Unsupported,
            orientationIsLocal = caps.orientation == FilterSupport.LocalRefinement,
            fit = caps.fitScreen != FilterSupport.Unsupported,
            fitIsLocal = caps.fitScreen == FilterSupport.LocalRefinement,
            resolution = caps.minResolution || caps.exactResolutions,
            exactResolution = caps.exactResolutions,
            ratios = caps.ratios,
            tags = caps.tagFilters,
            fileTypes = caps.fileTypes,
            ratings = caps.ratings.size > 1,
        )
    }
}

/**
 * Number of advanced filters that differ from the defaults (the badge of "More filters").
 * Defaults (Portrait, Safe, any size) do not count; neither do categories and sort, which have
 * their own controls. Only controls the provider offers are counted.
 */
fun SearchDraft.advancedCount(
    caps: Capabilities,
    availableRatings: Set<ContentRating>,
    defaultOrientation: DefaultOrientation = DefaultOrientation.Portrait,
): Int {
    val c = AdvancedControls.of(caps)
    val default = defaultOrientation.resolve(caps, hasScreen = true)
    var count = 0
    if (c.orientation && orientation != default.orientation) count++
    if (c.fit && fitMyScreen != default.fit) count++
    if (c.resolution && resolutionMode != ResolutionMode.Any) count++
    if (c.ratios && ratio != null) count++
    // An exact tag carries no other tag and no file type (they are dropped from the query).
    val exactTag = usesActiveTag(caps)
    if (c.tags && !exactTag && parseTags(tags).let { it.first.isNotEmpty() || it.second.isNotEmpty() }) count++
    if (fileType != null && fileType in c.fileTypes && !exactTag) count++
    if (c.ratings && effectiveRatings(caps, availableRatings) != listOf(ContentRating.Safe)) count++
    return count
}

/** Ratings the query will carry: chosen, offered by the provider and available to the user. */
fun SearchDraft.effectiveRatings(caps: Capabilities, availableRatings: Set<ContentRating>): List<ContentRating> {
    val offered = caps.ratings.map { it.rating }.toSet()
    val chosen = ratings.filter { it in offered && it in availableRatings }
    return chosen.ifEmpty { if (ContentRating.Safe in offered) listOf(ContentRating.Safe) else emptyList() }
}

/**
 * Search is enabled when the user gave words, a colour (or palette) or any advanced filter, and no
 * input is invalid. Mirrors the Flutter rule "words, a colour or any filter".
 */
fun SearchDraft.canSubmit(
    caps: Capabilities,
    availableRatings: Set<ContentRating>,
    defaultOrientation: DefaultOrientation = DefaultOrientation.Portrait,
): Boolean {
    if (AdvancedControls.of(caps).resolution && resolutionError() != null) return false
    return text.isNotBlank() || usesActiveTag(caps) || hasColour || advancedCount(caps, availableRatings, defaultOrientation) > 0
}

/** [tags] with [name] added as a required tag; unchanged when it is already there. */
fun appendTag(tags: String, name: String): String {
    val clean = name.replace(',', ' ').trim()
    if (clean.isEmpty()) return tags
    val (required, _) = parseTags(tags)
    if (required.any { it.equals(clean, ignoreCase = true) }) return tags
    return if (tags.isBlank()) clean else "${tags.trimEnd().trimEnd(',')}, $clean"
}

/** Longest accepted name of a saved search. */
const val SAVED_SEARCH_NAME_MAX: Int = 80

/** Why a saved-search name cannot be saved. */
enum class SaveSearchError { Empty, TooLong, Duplicate, Failed }

/** Checks a saved-search name locally (1 to 80 characters once trimmed); null when it is fine. */
fun validateSavedSearchName(name: String): SaveSearchError? = when {
    name.trim().isEmpty() -> SaveSearchError.Empty
    name.trim().length > SAVED_SEARCH_NAME_MAX -> SaveSearchError.TooLong
    else -> null
}
