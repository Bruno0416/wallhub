package io.github.bruno0416.app.features.downloads.data

import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.downloads.domain.DownloadFavourites

/** [DownloadFavourites] over the engine bridge. */
class EngineDownloadFavourites(private val engine: suspend () -> EngineApi) : DownloadFavourites {
    override suspend fun keys(): Set<WallpaperKey> = engine().favoriteKeys().toSet()

    override suspend fun set(summary: WallpaperSummary, favourite: Boolean): Boolean =
        engine().favoriteSet(summary, favourite)
}
