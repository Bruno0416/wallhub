package io.github.bruno0416.app.features.library.data

import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.model.LibraryItem
import io.github.bruno0416.app.core.model.LibrarySort
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.library.domain.FavoritesRepository
import io.github.bruno0416.app.core.providers.ProviderNameSource

class EngineFavoritesRepository(
    private val engine: suspend () -> EngineApi,
) : FavoritesRepository {
    override suspend fun favorites(sort: LibrarySort, offset: Int, limit: Int): List<LibraryItem> =
        engine().favoritesList(sort, offset, limit)

    override suspend fun setFavorite(summary: WallpaperSummary, favorite: Boolean): Boolean =
        engine().favoriteSet(summary, favorite)
}

/**
 * Display names of every provider the library may hold items from: the active ones and the retired
 * ones (a retired provider's favourites, collections and downloads keep showing their origin).
 */
class EngineProviderNames(private val engine: suspend () -> EngineApi) : ProviderNameSource {
    override suspend fun names(): Map<ProviderId, String> = engine().providerNames()
}
