package io.github.bruno0416.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Stable provider identifier (lowercase kebab, never changes), for example `wallhaven`. */
typealias ProviderId = String

/** Identity of a remote wallpaper: provider plus the provider's own id. */
@Serializable
data class WallpaperKey(
    @SerialName("provider_id") val providerId: ProviderId,
    @SerialName("external_id") val externalId: String,
)

/** Wallpaper category as declared by the provider. */
@Serializable
enum class WallpaperCategory { General, Anime, People }

/** Content rating. [Restricted] is the provider's adult tier (Wallhaven "nsfw"). */
@Serializable
enum class ContentRating { Safe, Sketchy, Restricted }

/**
 * Grid-level metadata of a wallpaper, taken from listing responses (no per-item detail call).
 *
 * [thumbUrl] preserves the image aspect ratio (ADR-0025), so a grid cell can reserve
 * `width / height` before the image loads.
 */
@Serializable
data class WallpaperSummary(
    val key: WallpaperKey,
    val width: Int,
    val height: Int,
    @SerialName("file_size") val fileSize: Long? = null,
    /** MIME type of the original, e.g. `image/jpeg`. */
    val mime: String? = null,
    val category: WallpaperCategory? = null,
    val rating: ContentRating,
    /** Grid thumbnail URL (opaque, provider CDN), ratio-preserving. */
    @SerialName("thumb_url") val thumbUrl: String,
    /** Larger preview URL used before the original loads. */
    @SerialName("preview_url") val previewUrl: String,
    /** Original file URL. */
    @SerialName("original_url") val originalUrl: String,
    /** Public page of the wallpaper on the provider site. */
    @SerialName("page_url") val pageUrl: String,
    /** Original source declared by the uploader, when present. */
    @SerialName("source_url") val sourceUrl: String? = null,
    /** Provider palette, `0xRRGGBB`. */
    val colors: List<Int> = emptyList(),
    val favorites: Long? = null,
    val views: Long? = null,
    /** Upload time, epoch milliseconds UTC. */
    @SerialName("created_at") val createdAt: Long? = null,
    /** MD5 of the original declared by the provider (lowercase hex), when known. */
    val md5: String? = null,
    /** Title, author, credit and licence, for providers that publish them per item. */
    val attribution: Attribution? = null,
    /** Visual classes of the image, when known. */
    val tones: List<ToneClass> = emptyList(),
    /** Per-item download state of a [DownloadAuthorization.PerItem] provider; null when unknown. */
    @SerialName("download_availability") val downloadAvailability: DownloadAvailability? = null,
    /** Tags carried by the listing (Alpha Coders); empty when the listing has none. */
    val tags: List<TagRef> = emptyList(),
)

/** A tag as a listing carries it: provider id when known, display name. */
@Serializable
data class TagRef(
    val id: String? = null,
    val name: String,
)

/** A provider tag attached to a wallpaper. */
@Serializable
data class Tag(
    val id: String,
    val name: String,
    val category: String? = null,
    val rating: ContentRating,
)

/** Full wallpaper detail: summary plus tags and uploader. */
@Serializable
data class WallpaperDetail(
    val summary: WallpaperSummary,
    val tags: List<Tag> = emptyList(),
    /** Account that uploaded the file to the provider. Not the artist. */
    val uploader: String? = null,
)

/** Image variant fetched through the engine's disk cache. */
@Serializable
enum class ImageKind {
    Thumbnail,
    Preview,

    /** Full-resolution original for the detail viewer (separate cache bucket, not a download). */
    Original,
}

/** Licence family derived from the declared licence string. `Unknown` is flagged, never assumed free. */
@Serializable
enum class LicenseKind {
    PublicDomain,
    CcBy,
    CcBySa,
    Gfdl,
    FreeArt,
    Unknown,

    /** Governed by the provider's own terms; no reuse right beyond viewing in the app. */
    ProviderTerms,
}

@Serializable
data class LicenseInfo(
    val kind: LicenseKind,
    /** Licence exactly as the source declares it; empty when undeclared. */
    val name: String,
    val url: String? = null,
)

/** Per-item provenance. Absent values stay null: nothing is invented. */
@Serializable
data class Attribution(
    val title: String? = null,
    val description: String? = null,
    val author: String? = null,
    /** Full credit line as published (may name several people and institutions). */
    val credit: String? = null,
    val license: LicenseInfo,
    /** Changes made by the catalogue publisher. */
    val modifications: String? = null,
    /** Link the source requires next to the credit, when distinct from the wallpaper page. */
    @SerialName("credit_url") val creditUrl: String? = null,
)
