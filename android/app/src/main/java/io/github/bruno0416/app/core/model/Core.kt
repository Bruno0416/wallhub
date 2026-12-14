package io.github.bruno0416.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Arguments of `nativeInit`. Directories are the app's private files and cache dirs. */
@Serializable
data class EngineConfig(
    @SerialName("data_dir") val dataDir: String,
    @SerialName("cache_dir") val cacheDir: String,
    /** HTTP User-Agent, generic (no personal data). */
    @SerialName("user_agent") val userAgent: String,
    /** Provider id to fixture-server base URL. Honoured by debug engine builds only. */
    @SerialName("debug_base_urls") val debugBaseUrls: Map<String, String> = emptyMap(),
    /** DeviantArt OAuth client; the provider exists only when [OAuthClientConfig.isEnabled]. */
    val deviantart: OAuthClientConfig = OAuthClientConfig(),
)

/** Facts about the opened core. */
@Serializable
data class CoreInfo(
    @SerialName("schema_version") val schemaVersion: Int,
    /** Downloads found `Running` from a previous process and marked interrupted. */
    @SerialName("interrupted_downloads") val interruptedDownloads: Int,
)

/** Size of the engine's image cache. */
@Serializable
data class CacheStats(
    @SerialName("image_bytes") val imageBytes: Long,
    @SerialName("image_files") val imageFiles: Long,
    @SerialName("limit_bytes") val limitBytes: Long,
)

/** Stable error kinds. The UI maps them to localised messages; no internal text crosses. */
@Serializable
enum class ErrorKind {
    Offline,
    Timeout,
    ConnectionFailure,
    RateLimited,
    InvalidApiKey,
    AuthenticationRequired,
    ContentRestricted,
    NotFound,
    UnsupportedCapability,
    InvalidResponse,
    InvalidQuery,

    /** User input rejected (empty or too long name, malformed value). */
    InvalidInput,

    /** A unique item with the same identity already exists (e.g. folder name). */
    AlreadyExists,
    DatabaseFailure,
    StorageFailure,
    InsufficientSpace,
    DownloadInterrupted,
    IntegrityFailure,
    Cancelled,
    Unexpected,

    /** The provider's daily request budget is spent. */
    QuotaExhausted,

    /** The provider's terms do not authorise saving the file; its source page stays available. */
    DownloadNotAuthorized,
}
