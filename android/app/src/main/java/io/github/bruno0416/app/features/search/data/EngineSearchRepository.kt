package io.github.bruno0416.app.features.search.data

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.SavedSearch
import io.github.bruno0416.app.core.model.ScreenSpec
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.TagSuggestion
import io.github.bruno0416.app.core.providers.ActiveProviderStore
import io.github.bruno0416.app.core.platform.ScreenSpecProvider
import io.github.bruno0416.app.features.search.domain.SearchContext
import io.github.bruno0416.app.features.search.domain.SearchRepository

/** [SearchRepository] over the engine bridge. [engine] opens the engine on first use. */
class EngineSearchRepository(
    private val engine: suspend () -> EngineApi,
    private val screen: ScreenSpecProvider,
    private val activeProviderStore: ActiveProviderStore,
) : SearchRepository {
    override suspend fun context(): SearchContext {
        val api = engine()
        val provider = activeProviderStore.active()
        val settings = try {
            api.getProviderSettings(provider.descriptor.id)
        } catch (e: BridgeException) {
            if (e.kind == ErrorKind.Cancelled) throw e
            null // ratings fall back to what the key allows
        }
        val preferences = api.getPreferences()
        return SearchContext(provider, settings, preferences.searchHistoryEnabled, preferences.defaultOrientation)
    }

    override suspend fun nearestColour(palette: List<Int>, rgb: Int): Int? =
        engine().colorNearest(palette, rgb)?.matched

    override fun screenSpec(): ScreenSpec = screen.screenSpec()

    override suspend fun tagSuggestions(providerId: ProviderId, term: String, catalog: Catalog?): List<TagSuggestion> =
        engine().tagSuggestions(providerId, term, catalog)

    override suspend fun savedSearches(providerId: ProviderId): List<SavedSearch> =
        engine().savedSearchesList(providerId)

    override suspend fun saveSearch(providerId: ProviderId, name: String, query: SearchQuery): SavedSearch =
        engine().savedSearchSave(providerId, name, query)

    override suspend fun deleteSavedSearch(id: Long) = engine().savedSearchDelete(id)
}
