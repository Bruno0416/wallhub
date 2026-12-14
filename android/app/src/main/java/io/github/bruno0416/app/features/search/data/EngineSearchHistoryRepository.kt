package io.github.bruno0416.app.features.search.data

import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.SearchHistoryEntry
import io.github.bruno0416.app.features.search.domain.SearchHistoryRepository

/** [SearchHistoryRepository] over the engine bridge. */
class EngineSearchHistoryRepository(private val engine: suspend () -> EngineApi) : SearchHistoryRepository {
    override suspend fun recent(providerId: ProviderId, limit: Int): List<SearchHistoryEntry> =
        engine().historyList(providerId, limit)

    override suspend fun add(providerId: ProviderId, text: String) = engine().historyAdd(providerId, text)

    override suspend fun delete(id: Long) = engine().historyDelete(id)

    override suspend fun clear() = engine().historyClear()
}
