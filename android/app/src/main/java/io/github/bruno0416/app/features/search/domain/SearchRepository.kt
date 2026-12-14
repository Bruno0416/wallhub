package io.github.bruno0416.app.features.search.domain

import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.ProviderSettings
import io.github.bruno0416.app.core.model.SavedSearch
import io.github.bruno0416.app.core.model.ScreenSpec
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.TagSuggestion

/** What the Search form needs to know before it can show controls. */
data class SearchContext(
    /** The single active provider; its capabilities decide which controls exist. */
    val provider: ProviderInfo,
    val settings: ProviderSettings?,
    val historyEnabled: Boolean,
    /** Orientation a fresh form starts with (Settings). */
    val defaultOrientation: DefaultOrientation = DefaultOrientation.Portrait,
)

/**
 * Engine-backed facts for the Search form. Every function throws `BridgeException` on an engine
 * error. Query building stays in the engine; this contract only reads context.
 */
interface SearchRepository {
    suspend fun context(): SearchContext

    /** Nearest palette colour (local engine call, no network); null for an empty palette. */
    suspend fun nearestColour(palette: List<Int>, rgb: Int): Int?

    /** The device screen in pixels, for "Fit my screen". */
    fun screenSpec(): ScreenSpec

    /** Tag autocomplete of a provider with `Capabilities.tagSuggestions` (a network call). */
    suspend fun tagSuggestions(providerId: ProviderId, term: String, catalog: Catalog?): List<TagSuggestion>

    /** The saved searches of [providerId], newest first as the engine orders them. */
    suspend fun savedSearches(providerId: ProviderId): List<SavedSearch>

    /** Saves [query] under [name]; `AlreadyExists` when the provider already has that name. */
    suspend fun saveSearch(providerId: ProviderId, name: String, query: SearchQuery): SavedSearch

    suspend fun deleteSavedSearch(id: Long)
}
