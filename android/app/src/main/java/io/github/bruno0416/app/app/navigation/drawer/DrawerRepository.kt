package io.github.bruno0416.app.app.navigation.drawer

import io.github.bruno0416.app.core.bridge.EngineApi

/** Library figures shown next to the drawer shortcuts. */
data class LibraryCounts(val favourites: Int, val collections: Int, val downloads: Int)

/**
 * Library figures of the navigation drawer. Cheap, refreshed whenever the drawer opens. The provider
 * list and the selection come from `ActiveProviderStore`, not from here.
 */
interface DrawerRepository {
    suspend fun counts(): LibraryCounts
}

class EngineDrawerRepository(private val engine: suspend () -> EngineApi) : DrawerRepository {
    override suspend fun counts(): LibraryCounts {
        val api = engine()
        return LibraryCounts(
            favourites = api.favoriteKeys().size,
            collections = api.foldersList().size,
            downloads = api.downloadsList().size,
        )
    }
}
