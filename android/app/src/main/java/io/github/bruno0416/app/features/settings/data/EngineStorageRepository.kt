package io.github.bruno0416.app.features.settings.data

import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.model.CacheStats
import io.github.bruno0416.app.features.settings.domain.StorageRepository

class EngineStorageRepository(
    private val engine: suspend () -> EngineApi,
) : StorageRepository {
    override suspend fun cacheStats(): CacheStats = engine().cacheStats()

    override suspend fun clearCache() = engine().cacheClear()

    override suspend fun historyCount(): Int {
        val api = engine()
        return api.listProviders().sumOf { api.historyList(it.descriptor.id, HISTORY_LIMIT).size }
    }

    override suspend fun clearHistory() = engine().historyClear()

    private companion object {
        const val HISTORY_LIMIT = 500
    }
}
