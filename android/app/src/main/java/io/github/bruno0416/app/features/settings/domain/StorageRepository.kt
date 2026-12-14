package io.github.bruno0416.app.features.settings.domain

import io.github.bruno0416.app.core.model.CacheStats

/** Cache and search-history maintenance. Never touches the library or downloads. */
interface StorageRepository {
    suspend fun cacheStats(): CacheStats

    /** Clears cached images only. */
    suspend fun clearCache()

    /** Number of remembered searches across providers. */
    suspend fun historyCount(): Int

    suspend fun clearHistory()
}
