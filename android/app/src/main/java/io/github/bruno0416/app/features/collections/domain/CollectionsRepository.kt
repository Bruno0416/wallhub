package io.github.bruno0416.app.features.collections.domain

import io.github.bruno0416.app.core.model.Folder
import io.github.bruno0416.app.core.model.LibraryItem
import io.github.bruno0416.app.core.model.LibrarySort
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary

/** Collections (engine "folders") of the shared local library. Errors are `BridgeException`s. */
interface CollectionsRepository {
    suspend fun collections(): List<Folder>

    /** Errors: `InvalidInput` (empty or too long), `AlreadyExists`. */
    suspend fun create(name: String): Folder

    /** Errors: `InvalidInput`, `AlreadyExists`, `NotFound`. */
    suspend fun rename(id: Long, name: String): Folder

    /** Removes the collection only; its wallpapers stay in Favourites and Downloads. */
    suspend fun delete(id: Long)

    suspend fun items(id: Long, sort: LibrarySort, offset: Int, limit: Int): List<LibraryItem>

    suspend fun add(id: Long, summary: WallpaperSummary)

    suspend fun remove(id: Long, key: WallpaperKey)

    /** Ids of the collections that contain [key]. */
    suspend fun containing(key: WallpaperKey): List<Long>

    /** Favourite toggle used by the collection grid. */
    suspend fun setFavorite(summary: WallpaperSummary, favorite: Boolean): Boolean
}
