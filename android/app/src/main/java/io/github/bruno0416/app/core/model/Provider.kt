package io.github.bruno0416.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class AuthMode {
    None,
    OptionalApiKey,

    /** Every request needs the user's personal key; without it the provider is not browsable. */
    RequiredApiKey,

    /** Every request needs a connected account (OAuth authorization code with PKCE). */
    OAuthAccount,
    ;

    /** Nothing is browsable until the user adds a key or connects an account. */
    val requiresCredential: Boolean get() = this == RequiredApiKey || this == OAuthAccount
}

/** How a filter is honoured by a provider. */
@Serializable
enum class FilterSupport {
    /** The remote API filters the whole catalogue. */
    Native,

    /** Applied by the engine on loaded results only (bounded look-ahead). The UI must say so. */
    LocalRefinement,

    Unsupported,
}

@Serializable
enum class PaginationKind { Page, Offset, Cursor, Single }

/** A rating the provider offers and whether it needs an account key. */
@Serializable
data class RatingCapability(
    val rating: ContentRating,
    @SerialName("requires_auth") val requiresAuth: Boolean,
)

/** What a provider can honour. The UI only shows controls declared here. */
@Serializable
data class Capabilities(
    @SerialName("text_search") val textSearch: Boolean,
    @SerialName("tag_filters") val tagFilters: Boolean,
    @SerialName("uploader_filter") val uploaderFilter: Boolean,
    @SerialName("tag_id_filter") val tagIdFilter: Boolean,
    val similar: Boolean,
    @SerialName("file_types") val fileTypes: List<FileType>,
    val categories: List<WallpaperCategory>,
    @SerialName("default_categories") val defaultCategories: List<WallpaperCategory>,
    val ratings: List<RatingCapability>,
    val sorts: List<SortKey>,
    @SerialName("default_sort") val defaultSort: SortKey,
    @SerialName("sort_order") val sortOrder: Boolean,
    /** Time ranges accepted with [SortKey.Toplist]. */
    @SerialName("time_ranges") val timeRanges: List<TimeRange>,
    @SerialName("default_time_range") val defaultTimeRange: TimeRange? = null,
    @SerialName("seeded_random") val seededRandom: Boolean,
    @SerialName("min_resolution") val minResolution: Boolean,
    @SerialName("exact_resolutions") val exactResolutions: Boolean,
    val ratios: Boolean,
    val orientation: FilterSupport,
    /** Colours accepted by the colour filter, `0xRRGGBB`. Empty when unsupported. */
    @SerialName("color_palette") val colorPalette: List<Int>,
    @SerialName("fit_screen") val fitScreen: FilterSupport,
    val pagination: PaginationKind,
    @SerialName("page_size") val pageSize: Int,
    /** How the colour filter is honoured (`Native`: [colorPalette] only). */
    @SerialName("color_filter") val colorFilter: FilterSupport = FilterSupport.Unsupported,
    /** Catalogues the provider offers. Empty: no catalogue choice. */
    val catalogs: List<Catalog> = emptyList(),
    @SerialName("default_catalog") val defaultCatalog: Catalog? = null,
    /** [SortKey.Random] returns one unpaged batch (reshuffle instead of "load more"). */
    @SerialName("random_single_batch") val randomSingleBatch: Boolean = false,
    /** Tag autocomplete is available. */
    @SerialName("tag_suggestions") val tagSuggestions: Boolean = false,
    /** Deepest page served for the current plan: a cap, not the catalogue end. */
    @SerialName("max_page") val maxPage: Int? = null,
    /** How a multi-colour search ([SearchQuery.palette]) is honoured. */
    @SerialName("palette_search") val paletteSearch: FilterSupport = FilterSupport.Unsupported,
    /** Whether the provider's terms authorise saving originals on the device. */
    val download: DownloadAuthorization = DownloadAuthorization.PendingPermission,
    /** How hidden tags are honoured (`Native`: excluded remotely; `LocalRefinement`: from listing tags). */
    @SerialName("tag_exclusion") val tagExclusion: FilterSupport = FilterSupport.Unsupported,
)

/**
 * What the provider's terms allow for the original file. [Authorized] offers a download;
 * [PerItem] offers it only for items whose [WallpaperSummary.downloadAvailability] is
 * [DownloadAvailability.Available] (an unknown value is decided by the provider).
 */
@Serializable
enum class DownloadAuthorization { Authorized, PendingPermission, DisplayOnly, PerItem }

/** Per-item download state of a [DownloadAuthorization.PerItem] provider. */
@Serializable
enum class DownloadAvailability {
    Available,

    /** The artist did not enable downloads; only the preview can be shown. */
    DisabledByArtist,

    /** Premium or subscription content the account cannot access. */
    Premium,

    /** The file is hosted outside the provider. */
    ExternalSource,

    /** Not a still image (literature, video, Flash). */
    UnsupportedFile,

    /** Mature or otherwise restricted content. */
    Restricted,
}

/** Request budget declared by a provider. */
@Serializable
data class QuotaPolicy(
    @SerialName("per_minute") val perMinute: Int,
    @SerialName("per_day") val perDay: Int? = null,
)

/** Last known request budget of a provider. */
@Serializable
data class QuotaStatus(
    @SerialName("provider_id") val providerId: ProviderId,
    @SerialName("minute_limit") val minuteLimit: Int? = null,
    @SerialName("minute_remaining") val minuteRemaining: Int? = null,
    @SerialName("day_limit") val dayLimit: Int? = null,
    @SerialName("day_remaining") val dayRemaining: Int? = null,
    @SerialName("max_page") val maxPage: Int? = null,
    /** Plan name reported by the provider, e.g. `personal`. */
    val tier: String? = null,
    @SerialName("observed_at") val observedAt: Long,
)

/** Tag autocomplete entry. */
@Serializable
data class TagSuggestion(
    val id: String,
    val name: String,
    val count: Long? = null,
)

/** Static description of a provider. */
@Serializable
data class ProviderDescriptor(
    val id: ProviderId,
    @SerialName("display_name") val displayName: String,
    @SerialName("website_url") val websiteUrl: String,
    val auth: AuthMode,
    val capabilities: Capabilities,
    val quota: QuotaPolicy? = null,
    /** Page where the user creates a personal key. */
    @SerialName("key_help_url") val keyHelpUrl: String? = null,
    /** Attribution or licence note shown with the provider's content. */
    @SerialName("content_notice") val contentNotice: String? = null,
)

/** Descriptor plus runtime state for the UI (drawer, settings). */
@Serializable
data class ProviderInfo(
    val descriptor: ProviderDescriptor,
    @SerialName("has_credential") val hasCredential: Boolean,
)

/** Non-secret per-provider settings. */
@Serializable
data class ProviderSettings(
    @SerialName("provider_id") val providerId: ProviderId,
    /** Ratings enabled by the user. Always contains [ContentRating.Safe]. */
    @SerialName("enabled_ratings") val enabledRatings: List<ContentRating>,
)
