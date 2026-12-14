package io.github.bruno0416.app.features.explore

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.FeedHandle
import io.github.bruno0416.app.core.model.FeedPage
import io.github.bruno0416.app.core.model.FileType
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.GridDensity
import io.github.bruno0416.app.core.model.PaginationKind
import io.github.bruno0416.app.core.model.ProviderDescriptor
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.RatingCapability
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TimeRange
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.core.model.ProviderSession
import io.github.bruno0416.app.features.explore.domain.ExploreRepository
import io.github.bruno0416.app.core.query.QueryDefaults
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

fun testCapabilities() = Capabilities(
    // A Wallhaven-like provider: its terms authorise downloads (the model default fails closed).
    download = io.github.bruno0416.app.core.model.DownloadAuthorization.Authorized,
    textSearch = true,
    tagFilters = true,
    uploaderFilter = false,
    tagIdFilter = false,
    similar = false,
    fileTypes = listOf(FileType.Png, FileType.Jpeg),
    categories = WallpaperCategory.entries,
    defaultCategories = listOf(WallpaperCategory.General, WallpaperCategory.Anime),
    ratings = listOf(RatingCapability(ContentRating.Safe, requiresAuth = false)),
    sorts = listOf(SortKey.DateAdded, SortKey.Relevance, SortKey.Toplist),
    defaultSort = SortKey.DateAdded,
    sortOrder = true,
    timeRanges = listOf(TimeRange.Week, TimeRange.Month),
    defaultTimeRange = TimeRange.Month,
    seededRandom = false,
    minResolution = true,
    exactResolutions = true,
    ratios = true,
    orientation = FilterSupport.Native,
    colorPalette = emptyList(),
    fitScreen = FilterSupport.LocalRefinement,
    pagination = PaginationKind.Page,
    pageSize = 24,
)

fun testProvider(
    id: ProviderId = "wallhaven",
    caps: Capabilities = testCapabilities(),
    auth: AuthMode = AuthMode.OptionalApiKey,
    hasCredential: Boolean = false,
) = ProviderInfo(
    descriptor = ProviderDescriptor(id, id.replaceFirstChar { it.uppercase() }, "https://$id.example", auth, caps),
    hasCredential = hasCredential,
)

fun testSummary(id: String, width: Int = 1080, height: Int = 1920) = WallpaperSummary(
    key = WallpaperKey("wallhaven", id),
    width = width,
    height = height,
    category = WallpaperCategory.General,
    rating = ContentRating.Safe,
    thumbUrl = "https://example.test/$id-thumb.jpg",
    previewUrl = "https://example.test/$id-preview.jpg",
    originalUrl = "https://example.test/$id.jpg",
    pageUrl = "https://example.test/w/$id",
)

fun testPage(
    generation: Long,
    ids: List<String>,
    endReached: Boolean = false,
    page: Int = 1,
    pageCapReached: Boolean = false,
) = FeedPage(
    generation = generation,
    items = ids.map { testSummary(it) },
    page = page,
    endReached = endReached,
    pageCapReached = pageCapReached,
)

/** Scriptable [ExploreRepository]; every open gets the next generation. */
class FakeExploreRepository : ExploreRepository {
    var provider: ProviderInfo = testProvider()
    var density: GridDensity = GridDensity.Comfortable
    var favourites: Set<WallpaperKey> = emptySet()
    var providerError: BridgeException? = null

    /** Computes the answer of each `nextPage`; the default returns an empty finished page. */
    var onNextPage: suspend (FeedHandle) -> FeedPage = { testPage(it.generation, emptyList(), endReached = true) }
    var onSetFavourite: suspend (WallpaperSummary, Boolean) -> Boolean = { _, favourite -> favourite }

    val opened = mutableListOf<SearchQuery>()
    val closed = mutableListOf<Long>()
    private var nextFeedId = 1L
    private var nextGeneration = 1L

    var defaults: QueryDefaults = QueryDefaults()
    val sessions = mutableMapOf<ProviderId, ProviderSession>()
    val savedSessions = mutableListOf<ProviderSession>()
    val openedFor = mutableListOf<ProviderId>()
    val contexts = mutableListOf<String>()
    var nearest: (Int) -> Int? = { it }
    private val switches = MutableSharedFlow<ProviderInfo>(extraBufferCapacity = 8)

    /** The drawer picked another provider. */
    suspend fun switchTo(next: ProviderInfo) {
        provider = next
        switches.emit(next)
    }

    override fun activeProviders(): Flow<ProviderInfo> = flow {
        emit(activeProvider())
        emitAll(switches)
    }

    override suspend fun activeProvider(): ProviderInfo = providerError?.let { throw it } ?: provider

    override suspend fun provider(providerId: ProviderId): ProviderInfo = provider

    override suspend fun density(): GridDensity = density

    override suspend fun queryDefaults(): QueryDefaults = defaults

    /** Computes the answer of each `session` read (a test can make it suspend). */
    var onSession: suspend (ProviderId) -> ProviderSession? = { sessions[it] }

    override suspend fun session(providerId: ProviderId): ProviderSession? = onSession(providerId)

    override suspend fun saveSession(session: ProviderSession) {
        savedSessions += session
        sessions[session.providerId] = session
    }

    override suspend fun nearestColour(palette: List<Int>, rgb: Int): Int? = nearest(rgb)

    override suspend fun openFeed(providerId: ProviderId, query: SearchQuery, context: String): FeedHandle {
        opened += query
        openedFor += providerId
        contexts += context
        return FeedHandle(feedId = nextFeedId++, generation = nextGeneration++)
    }

    override suspend fun nextPage(handle: FeedHandle): FeedPage = onNextPage(handle)

    override suspend fun closeFeed(feedId: Long) {
        closed += feedId
    }

    override suspend fun favouriteKeys(): Set<WallpaperKey> = favourites

    override suspend fun setFavourite(summary: WallpaperSummary, favourite: Boolean): Boolean =
        onSetFavourite(summary, favourite)
}

fun bridgeError(kind: ErrorKind, retryAfterMs: Long? = null) = BridgeException(kind, retryAfterMs)
