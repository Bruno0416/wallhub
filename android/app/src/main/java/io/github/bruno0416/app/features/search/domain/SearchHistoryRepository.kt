package io.github.bruno0416.app.features.search.domain

import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.SearchHistoryEntry

/** Recent searches stored by the engine. Throws `BridgeException` on an engine error. */
interface SearchHistoryRepository {
    suspend fun recent(providerId: ProviderId, limit: Int): List<SearchHistoryEntry>

    suspend fun add(providerId: ProviderId, text: String)

    suspend fun delete(id: Long)

    /** Removes every recent search, of all providers. */
    suspend fun clear()
}

/** Number of recent searches the form shows. */
const val RECENT_SEARCH_LIMIT: Int = 8
