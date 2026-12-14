package io.github.bruno0416.app.features.search.domain

import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.TagSuggestion

/**
 * Bounded in-memory LRU of tag suggestions, [perProvider] terms for each provider, so a term typed
 * again (also after reopening Search) is never requested twice. Suggestions count against the
 * provider's request quota (Alpha Coders: 30 requests a minute with a personal key), so this cache
 * is quota protection, not only speed. Terms are compared trimmed and case-insensitively, per
 * catalogue. Process-lifetime, owned by the composition root; never persisted.
 */
class TagSuggestionCache(private val perProvider: Int = DEFAULT_TERMS_PER_PROVIDER) {
    init {
        require(perProvider > 0) { "perProvider must be positive" }
    }

    private val byProvider = mutableMapOf<ProviderId, LinkedHashMap<String, List<TagSuggestion>>>()

    /** The cached answer for [term] (refreshing its recency), or null when it was never answered. */
    @Synchronized
    fun get(providerId: ProviderId, term: String, catalog: Catalog?): List<TagSuggestion>? =
        byProvider[providerId]?.get(key(term, catalog))

    /** Stores the answer for [term]; the least recently used term of that provider is evicted beyond the bound. */
    @Synchronized
    fun put(providerId: ProviderId, term: String, catalog: Catalog?, suggestions: List<TagSuggestion>) {
        val terms = byProvider.getOrPut(providerId) {
            object : LinkedHashMap<String, List<TagSuggestion>>(perProvider + 1, LOAD_FACTOR, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<TagSuggestion>>?): Boolean =
                    size > perProvider
            }
        }
        terms[key(term, catalog)] = suggestions
    }

    /** Number of cached terms of [providerId]. */
    @Synchronized
    fun size(providerId: ProviderId): Int = byProvider[providerId]?.size ?: 0

    companion object {
        const val DEFAULT_TERMS_PER_PROVIDER: Int = 32
        private const val LOAD_FACTOR = 0.75f

        /** The identity of a request: the normalised term within its catalogue. */
        fun key(term: String, catalog: Catalog?): String = "${catalog?.name.orEmpty()}|${term.trim().lowercase()}"
    }
}
