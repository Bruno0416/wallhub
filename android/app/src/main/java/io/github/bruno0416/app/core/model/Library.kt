package io.github.bruno0416.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A favourite or folder member with its list-specific timestamp. */
@Serializable
data class LibraryItem(
    val summary: WallpaperSummary,
    @SerialName("is_favorite") val isFavorite: Boolean,
    /** When it was added to the list being shown (favourites or folder), epoch ms. */
    @SerialName("added_at") val addedAt: Long,
)

@Serializable
enum class LibrarySort { NewestFirst, OldestFirst }

/** A thumbnail used to compose a folder cover. */
@Serializable
data class CoverThumb(
    @SerialName("provider_id") val providerId: ProviderId,
    val url: String,
)

/** A user folder (collection). */
@Serializable
data class Folder(
    val id: Long,
    val name: String,
    @SerialName("item_count") val itemCount: Int,
    /** Up to four thumbnails of the most recently added members (real content only). */
    @SerialName("cover_thumbs") val coverThumbs: List<CoverThumb> = emptyList(),
    @SerialName("created_at") val createdAt: Long,
    @SerialName("updated_at") val updatedAt: Long,
)

/** A remembered search text of one provider. */
@Serializable
data class SearchHistoryEntry(
    val id: Long,
    @SerialName("provider_id") val providerId: ProviderId,
    val text: String,
    @SerialName("used_at") val usedAt: Long,
)

@Serializable
enum class ThemePreference { System, Light, Dark }

@Serializable
enum class GridDensity { Compact, Comfortable, Large }

@Serializable
enum class DuplicatePolicy {
    /** Reuse the existing completed download of the same wallpaper. */
    Skip,

    /** Save another copy with a unique file name. */
    KeepBoth,
}

/** App-wide preferences stored by the engine. */
@Serializable
data class Preferences(
    val theme: ThemePreference = ThemePreference.System,
    /** BCP 47 tag, null follows the system. */
    val locale: String? = null,
    val density: GridDensity = GridDensity.Comfortable,
    @SerialName("search_history_enabled") val searchHistoryEnabled: Boolean = true,
    @SerialName("duplicate_policy") val duplicatePolicy: DuplicatePolicy = DuplicatePolicy.Skip,
    /** Material You (device colours) opt-in. Android 12+ only. */
    @SerialName("dynamic_color") val dynamicColor: Boolean = false,
    /** Pure black main background while the effective theme is dark; no effect in light theme. */
    val amoled: Boolean = false,
    /** Orientation used by Explore and Search until the user changes it. */
    @SerialName("default_orientation") val defaultOrientation: DefaultOrientation = DefaultOrientation.Portrait,
    /** The first-download explanation was shown and accepted. */
    @SerialName("download_explained") val downloadExplained: Boolean = false,
    /** Provider explored last; null means the first registered provider. */
    @SerialName("active_provider") val activeProvider: ProviderId? = null,
    /** Master switch of the hidden-tag list. */
    @SerialName("hidden_tags_enabled") val hiddenTagsEnabled: Boolean = true,
)

/**
 * A tag the user does not want to see. [providerId] null applies to every provider;
 * [normalized] is the matching form (trimmed, single spaces, lowercase).
 */
@Serializable
data class HiddenTag(
    val id: Long,
    val name: String,
    val normalized: String,
    @SerialName("provider_id") val providerId: ProviderId? = null,
    /** Provider tag id, kept only for provider-scoped entries. */
    @SerialName("tag_id") val tagId: String? = null,
    val enabled: Boolean,
    @SerialName("created_at") val createdAt: Long,
)

/** Input of a hidden-tag add or edit. */
@Serializable
data class HiddenTagDraft(
    val name: String,
    @SerialName("provider_id") val providerId: ProviderId? = null,
    @SerialName("tag_id") val tagId: String? = null,
    val enabled: Boolean = true,
)

/** A named search bound to its provider (never replayed on another provider). */
@Serializable
data class SavedSearch(
    val id: Long,
    @SerialName("provider_id") val providerId: ProviderId,
    val name: String,
    val query: SearchQuery,
    @SerialName("created_at") val createdAt: Long,
)

/** Explore state of one provider, restored after a provider switch or process death. */
@Serializable
data class ProviderSession(
    @SerialName("provider_id") val providerId: ProviderId,
    val query: SearchQuery,
    /** External id of the first visible item, when known. */
    @SerialName("anchor_external_id") val anchorExternalId: String? = null,
    @SerialName("updated_at") val updatedAt: Long,
)

@Serializable
enum class DuplicateSource { Favorite, Folder, Download }

/** Another library entry with a byte-identical file (same checksum). A hint; never merged. */
@Serializable
data class DuplicateHint(
    val summary: WallpaperSummary,
    val source: DuplicateSource,
)
