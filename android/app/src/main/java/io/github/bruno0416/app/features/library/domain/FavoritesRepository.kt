package io.github.bruno0416.app.features.library.domain

import io.github.bruno0416.app.core.model.LibraryItem
import io.github.bruno0416.app.core.model.LibrarySort
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.WallpaperSummary

/** Favourites of the shared local library. */
interface FavoritesRepository {
    suspend fun favorites(sort: LibrarySort, offset: Int, limit: Int): List<LibraryItem>

    /** Adds or removes a favourite; returns the resulting state. */
    suspend fun setFavorite(summary: WallpaperSummary, favorite: Boolean): Boolean
}
