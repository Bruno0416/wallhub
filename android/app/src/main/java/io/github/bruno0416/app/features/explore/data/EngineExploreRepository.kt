package io.github.bruno0416.app.features.explore.data

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.FeedHandle
import io.github.bruno0416.app.core.model.FeedPage
import io.github.bruno0416.app.core.model.GridDensity
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.ProviderSession
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.core.platform.ScreenSpecProvider
import io.github.bruno0416.app.core.preferences.PreferencesRepository
import io.github.bruno0416.app.core.providers.ActiveProviderStore
import io.github.bruno0416.app.features.explore.domain.EXPLORE_FEED_CONTEXT
import io.github.bruno0416.app.features.explore.domain.ExploreRepository
import io.github.bruno0416.app.core.query.QueryDefaults
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow

/**
 * [ExploreRepository] over the engine bridge. [engine] opens the engine on first use; the active
 * provider comes from the shared [ActiveProviderStore] (the drawer writes it).
 */
class EngineExploreRepository(
    private val engine: suspend () -> EngineApi,
    private val activeProviderStore: ActiveProviderStore,
    private val preferences: PreferencesRepository,
    private val screen: ScreenSpecProvider,
) : ExploreRepository {
    override fun activeProviders(): Flow<ProviderInfo> = flow {
        val first = activeProviderStore.active()
        var last = first.descriptor.id
        emit(first)
        activeProviderStore.activeId.filterNotNull().collect { id ->
            if (id != last) {
                last = id
                emit(provider(id))
            }
        }
    }

    override suspend fun activeProvider(): ProviderInfo = activeProviderStore.active()

    override suspend fun provider(providerId: ProviderId): ProviderInfo =
        activeProviderStore.providers().firstOrNull { it.descriptor.id == providerId }
            ?: throw BridgeException(ErrorKind.NotFound)

    override suspend fun density(): GridDensity = engine().getPreferences().density

    override suspend fun queryDefaults(): QueryDefaults {
        if (!preferences.loaded.value) preferences.load()
        return QueryDefaults(preferences.preferences.value.defaultOrientation, screen.screenSpec())
    }

    override suspend fun session(providerId: ProviderId): ProviderSession? = engine().providerSessionGet(providerId)

    override suspend fun saveSession(session: ProviderSession) = engine().providerSessionSet(session)

    override suspend fun nearestColour(palette: List<Int>, rgb: Int): Int? = engine().colorNearest(palette, rgb)?.matched

    override suspend fun openFeed(providerId: ProviderId, query: SearchQuery, context: String): FeedHandle =
        engine().feedOpen(providerId, context, query)

    override suspend fun nextPage(handle: FeedHandle): FeedPage =
        engine().feedNextPage(handle.feedId, handle.generation)

    override suspend fun closeFeed(feedId: Long) = engine().feedClose(feedId)

    override suspend fun favouriteKeys(): Set<WallpaperKey> = engine().favoriteKeys().toSet()

    override suspend fun setFavourite(summary: WallpaperSummary, favourite: Boolean): Boolean =
        engine().favoriteSet(summary, favourite)
}
