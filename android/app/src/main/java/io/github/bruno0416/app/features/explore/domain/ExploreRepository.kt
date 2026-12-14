package io.github.bruno0416.app.features.explore.domain

import io.github.bruno0416.app.core.query.QueryDefaults
import io.github.bruno0416.app.core.model.FeedHandle
import io.github.bruno0416.app.core.model.FeedPage
import io.github.bruno0416.app.core.model.GridDensity
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.ProviderSession
import io.github.bruno0416.app.core.model.WallpaperSummary
import kotlinx.coroutines.flow.Flow

/**
 * What Explore needs from the engine. Pagination state lives in the engine (per provider and
 * per query); this contract only opens, advances and closes a feed. Every function throws
 * `BridgeException` on an engine error.
 */
interface ExploreRepository {
    /**
     * The active provider now and again on every switch (the drawer selection). Never completes;
     * a failure to read the first provider throws `BridgeException`.
     */
    fun activeProviders(): Flow<ProviderInfo>

    /** The active provider, with its current credential state. */
    suspend fun activeProvider(): ProviderInfo

    /** A registered provider by id (for screens bound to a fixed provider). */
    suspend fun provider(providerId: ProviderId): ProviderInfo

    suspend fun density(): GridDensity

    /** The orientation preference and device screen a fresh query starts from. */
    suspend fun queryDefaults(): QueryDefaults

    /** The Explore state saved when [providerId] was last left, or null. */
    suspend fun session(providerId: ProviderId): ProviderSession?

    suspend fun saveSession(session: ProviderSession)

    /** Nearest provider palette colour to [rgb] (local engine call, no network). */
    suspend fun nearestColour(palette: List<Int>, rgb: Int): Int?

    /**
     * Opens, or replaces, the feed of [providerId] for [query] in [context] (one feed per provider
     * and context, so a Results screen never replaces the Explore feed).
     */
    suspend fun openFeed(providerId: ProviderId, query: SearchQuery, context: String = EXPLORE_FEED_CONTEXT): FeedHandle

    suspend fun nextPage(handle: FeedHandle): FeedPage

    suspend fun closeFeed(feedId: Long)

    suspend fun favouriteKeys(): Set<WallpaperKey>

    /** Returns the favourite state stored by the engine. */
    suspend fun setFavourite(summary: WallpaperSummary, favourite: Boolean): Boolean
}

/** Feed context name of the Explore tab (one feed per provider and context). */
const val EXPLORE_FEED_CONTEXT = "explore"
