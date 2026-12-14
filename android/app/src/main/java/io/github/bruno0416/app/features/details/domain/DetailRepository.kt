package io.github.bruno0416.app.features.details.domain

import io.github.bruno0416.app.core.model.DuplicateHint
import io.github.bruno0416.app.core.model.FitResult
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.WallpaperDetail
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary

/** What the detail screen needs from the engine. Every function throws `BridgeException` on failure. */
interface DetailRepository {
    /** Tags and uploader of one wallpaper. */
    suspend fun detail(key: WallpaperKey): WallpaperDetail

    /** Crop/upscale evaluation for the device screen; null when the sizes are degenerate. */
    suspend fun fit(summary: WallpaperSummary): FitResult?

    suspend fun isFavourite(key: WallpaperKey): Boolean

    /** Sets the favourite state and returns the resulting state. */
    suspend fun setFavourite(summary: WallpaperSummary, favourite: Boolean): Boolean

    /**
     * Path of the cached full-resolution original (downloaded through the engine on first use).
     * The file may be far larger than the screen: decode it with region/sub-sampled decoding only.
     */
    suspend fun originalFile(summary: WallpaperSummary): String

    /** Dominant colours (`0xRRGGBB`): the provider's palette when it has one, else extracted by the engine. */
    suspend fun palette(summary: WallpaperSummary): List<Int>

    /** Library entries with a byte-identical file. Hints only; nothing is merged or hidden. */
    suspend fun duplicates(summary: WallpaperSummary): List<DuplicateHint>

    /** Descriptor of [providerId] (display name, capabilities), or null when unknown. */
    suspend fun provider(providerId: ProviderId): ProviderInfo?

    /**
     * Display name of [providerId], active or retired (a library item keeps its origin after its
     * provider left the app); null when the engine does not know it.
     */
    suspend fun providerName(providerId: ProviderId): String?
}
