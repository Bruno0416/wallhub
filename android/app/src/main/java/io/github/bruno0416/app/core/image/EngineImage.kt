package io.github.bruno0416.app.core.image

import io.github.bruno0416.app.core.model.ImageKind
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.WallpaperSummary

/**
 * Coil model for an image that is fetched through the engine: [url] is an opaque provider CDN URL,
 * [providerId] lets the engine pick the right client (credentials never reach the CDN) and [kind]
 * selects the cache variant. Use [thumbnailOf] / [previewOf] for a [WallpaperSummary].
 */
data class EngineImage(
    val providerId: ProviderId,
    val url: String,
    val kind: ImageKind,
) {
    /** Stable memory-cache key. */
    val cacheKey: String get() = "engine:$providerId:${kind.name}:$url"

    companion object {
        fun thumbnailOf(summary: WallpaperSummary) =
            EngineImage(summary.key.providerId, summary.thumbUrl, ImageKind.Thumbnail)

        fun previewOf(summary: WallpaperSummary) =
            EngineImage(summary.key.providerId, summary.previewUrl, ImageKind.Preview)
    }
}
