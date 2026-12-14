package io.github.bruno0416.app.features.collections.data

import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.model.Folder
import io.github.bruno0416.app.core.model.LibraryItem
import io.github.bruno0416.app.core.model.LibrarySort
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.collections.domain.CollectionsRepository

class EngineCollectionsRepository(
    private val engine: suspend () -> EngineApi,
) : CollectionsRepository {
    override suspend fun collections(): List<Folder> = engine().foldersList()

    override suspend fun create(name: String): Folder = engine().folderCreate(name)

    override suspend fun rename(id: Long, name: String): Folder = engine().folderRename(id, name)

    override suspend fun delete(id: Long) = engine().folderDelete(id)

    override suspend fun items(id: Long, sort: LibrarySort, offset: Int, limit: Int): List<LibraryItem> =
        engine().folderItems(id, sort, offset, limit)

    override suspend fun add(id: Long, summary: WallpaperSummary) = engine().folderAdd(id, summary)

    override suspend fun remove(id: Long, key: WallpaperKey) = engine().folderRemove(id, key)

    override suspend fun containing(key: WallpaperKey): List<Long> = engine().foldersContaining(key)

    override suspend fun setFavorite(summary: WallpaperSummary, favorite: Boolean): Boolean =
        engine().favoriteSet(summary, favorite)
}
