package io.github.bruno0416.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class SortKey { DateAdded, Relevance, Random, Views, Favorites, Toplist, HighestRated, Downloads, Oldest }

@Serializable
enum class SortOrder { Descending, Ascending }

/** Toplist time window. Only meaningful with [SortKey.Toplist]. */
@Serializable
enum class TimeRange { Day, ThreeDays, Week, Month, ThreeMonths, SixMonths, Year }

@Serializable
enum class FileType { Png, Jpeg }

@Serializable
enum class OrientationFilter { Any, Portrait, Landscape, Square }

/** Provider catalogue split by target device (Alpha Coders mobile / desktop wallpapers). */
@Serializable
enum class Catalog { Mobile, Desktop }

/** Orientation applied to Explore and Search until the user changes it (Settings). */
@Serializable
enum class DefaultOrientation { Portrait, Landscape, Square, Any, FitScreen }

@Serializable
data class Resolution(val width: Int, val height: Int)

/** Aspect ratio as integer terms, e.g. 16x9 or 9x20. */
@Serializable
data class AspectRatioSpec(val width: Int, val height: Int)

/** "Fit my screen" classes, ordered from strictest to loosest. */
@Serializable
enum class FitClass {
    /** Crop at most 3 %. */
    Perfect,

    /** Crop at most 10 %. */
    Excellent,

    /** Crop at most 25 %. */
    Compatible,

    /** Crop at most 40 %. */
    Flexible,

    /** No restriction. */
    Any,
}

/** Target screen in physical pixels (portrait or landscape as the device currently is). */
@Serializable
data class ScreenSpec(
    @SerialName("width_px") val widthPx: Int,
    @SerialName("height_px") val heightPx: Int,
)

/** Fit-my-screen filter: loosest accepted [maxClass] for a [screen]. */
@Serializable
data class FitFilter(
    val screen: ScreenSpec,
    @SerialName("max_class") val maxClass: FitClass,
    /** When false, images that would need upscaling are discarded. */
    @SerialName("allow_upscaling") val allowUpscaling: Boolean,
    /** With [allowUpscaling], the largest accepted upscale above 1:1 in percent; null: any. */
    @SerialName("max_upscale_percent") val maxUpscalePercent: Int? = null,
)

/** Result of the fit-my-screen computation for one image against one screen. */
@Serializable
data class FitResult(
    val scale: Double,
    @SerialName("crop_fraction") val cropFraction: Double,
    @SerialName("requires_upscaling") val requiresUpscaling: Boolean,
    @SerialName("class") val fitClass: FitClass,
)

/**
 * A provider-independent search request. Fields the active provider does not support (see
 * [Capabilities]) must be left empty; the engine rejects unsupported non-empty fields with
 * `UnsupportedCapability`.
 */
@Serializable
data class SearchQuery(
    /** Free text (fuzzy tag/keyword search). */
    val text: String = "",
    @SerialName("required_tags") val requiredTags: List<String> = emptyList(),
    @SerialName("excluded_tags") val excludedTags: List<String> = emptyList(),
    val uploader: String? = null,
    /** Exact tag by provider tag id. Cannot be combined with other text terms. */
    @SerialName("tag_id") val tagId: String? = null,
    /** Wallpapers similar to this provider wallpaper id. */
    @SerialName("similar_to") val similarTo: String? = null,
    @SerialName("file_type") val fileType: FileType? = null,
    /** Empty means the provider default. */
    val categories: List<WallpaperCategory> = emptyList(),
    /** Empty means `[Safe]`. */
    val ratings: List<ContentRating> = emptyList(),
    val sort: SortKey = SortKey.DateAdded,
    val order: SortOrder = SortOrder.Descending,
    @SerialName("time_range") val timeRange: TimeRange? = null,
    /** Random-sort seed; null lets the engine choose one. */
    val seed: String? = null,
    @SerialName("min_resolution") val minResolution: Resolution? = null,
    @SerialName("exact_resolutions") val exactResolutions: List<Resolution> = emptyList(),
    val ratios: List<AspectRatioSpec> = emptyList(),
    val orientation: OrientationFilter = OrientationFilter.Any,
    /**
     * Colour `0xRRGGBB`. With [Capabilities.colorFilter] `Native` it must be one of
     * [Capabilities.colorPalette]; with `LocalRefinement` any colour is accepted.
     */
    val color: Int? = null,
    val fit: FitFilter? = null,
    /** Catalogue to browse; null means [Capabilities.defaultCatalog]. */
    val catalog: Catalog? = null,
    /**
     * Several colours searched together (2 to [MAX_PALETTE_COLORS], `0xRRGGBB`). When non-empty,
     * [color] must be null. Honoured as [Capabilities.paletteSearch] says.
     */
    val palette: List<Int> = emptyList(),
    /** How [palette] is matched. */
    @SerialName("palette_match") val paletteMatch: PaletteMatch = PaletteMatch.Any,
)

/** Most colours in a palette search or a saved palette. */
const val MAX_PALETTE_COLORS: Int = 5

/** How a multi-colour search ranks wallpapers. */
@Serializable
enum class PaletteMatch {
    /** Close to at least one of the colours ("any colour"). */
    Any,

    /** Close to every colour of the palette ("full palette"). */
    All,
}

/** Visual class derived from the pixels of a wallpaper (heuristic, never provider data). */
@Serializable
enum class ToneClass { Amoled, Dark, Light, Vibrant, Pastel, Monochrome, Warm, Cool, HighContrast }

/** How close a requested colour is to the nearest palette colour. */
@Serializable
enum class ColorMatchQuality { Exact, Close, Approximate, Distant }

/** Nearest provider palette colour to a requested colour. */
@Serializable
data class ColorMatch(
    val requested: Int,
    val matched: Int,
    /** Euclidean distance in OKLab. */
    val distance: Double,
    val quality: ColorMatchQuality,
)
