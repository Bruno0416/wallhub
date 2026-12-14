package io.github.bruno0416.app.features.downloads.domain

import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary

/**
 * The favourite state the Downloads list needs for the wallpaper context menu. Every function
 * throws `BridgeException` on an engine error.
 */
interface DownloadFavourites {
    suspend fun keys(): Set<WallpaperKey>

    /** Stores the favourite state and returns what the engine now holds. */
    suspend fun set(summary: WallpaperSummary, favourite: Boolean): Boolean
}
