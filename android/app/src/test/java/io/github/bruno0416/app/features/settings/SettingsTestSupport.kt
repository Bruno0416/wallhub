package io.github.bruno0416.app.features.settings

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.CacheStats
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.PaginationKind
import io.github.bruno0416.app.core.model.ProviderDescriptor
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.ProviderSettings
import io.github.bruno0416.app.core.model.QuotaPolicy
import io.github.bruno0416.app.core.model.QuotaStatus
import io.github.bruno0416.app.core.model.RatingCapability
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.features.settings.domain.ProviderSettingsRepository
import io.github.bruno0416.app.features.settings.domain.StorageRepository

fun testCapabilities() = Capabilities(
    textSearch = true, tagFilters = true, uploaderFilter = false, tagIdFilter = false, similar = false,
    fileTypes = emptyList(), categories = emptyList(), defaultCategories = emptyList(),
    ratings = listOf(
        RatingCapability(ContentRating.Safe, false),
        RatingCapability(ContentRating.Sketchy, false),
        RatingCapability(ContentRating.Restricted, true),
    ),
    sorts = listOf(SortKey.Relevance), defaultSort = SortKey.Relevance, sortOrder = false, timeRanges = emptyList(),
    seededRandom = false, minResolution = false, exactResolutions = false, ratios = false,
    orientation = FilterSupport.Unsupported, colorPalette = emptyList(), fitScreen = FilterSupport.Unsupported,
    pagination = PaginationKind.Page, pageSize = 24,
)

fun testProvider(
    hasCredential: Boolean = false,
    id: ProviderId = "wallhaven",
    auth: AuthMode = AuthMode.OptionalApiKey,
    quota: QuotaPolicy? = null,
) = ProviderInfo(
    descriptor = ProviderDescriptor(
        id, "Wallhaven", "https://wallhaven.cc/", auth, testCapabilities(), quota,
        keyHelpUrl = "https://example.test/key", contentNotice = "Credit the artists.",
    ),
    hasCredential = hasCredential,
)

/** Scriptable provider repository; remembers the key like the real one, without exposing it. */
class FakeProviderSettingsRepository(
    hasKey: Boolean = false,
    private val auth: AuthMode = AuthMode.OptionalApiKey,
    private val policy: QuotaPolicy? = null,
) : ProviderSettingsRepository {
    var knownQuota: QuotaStatus? = null
    var refreshedQuota: QuotaStatus? = null
    var refreshFailure: ErrorKind? = null
    var refreshCalls = 0
    var stored: String? = if (hasKey) "stored-secret" else null
    var settings = ProviderSettings("wallhaven", listOf(ContentRating.Safe))
    var validation: () -> Boolean = { true }
    var failure: ErrorKind? = null
    val validated = mutableListOf<String>()
    var saveCalls = 0
    var restoreCalls = 0

    /** Providers the engine exposes for a sign-in test only (empty unless a build enables one). */
    var accountOnly: List<ProviderDescriptor> = emptyList()

    override suspend fun providers(): List<ProviderInfo> = listOf(testProvider(stored != null, auth = auth, quota = policy))

    override suspend fun accountOnlyProviders(): List<ProviderDescriptor> = accountOnly

    override suspend fun settings(providerId: ProviderId): ProviderSettings = settings

    override suspend fun saveSettings(settings: ProviderSettings) {
        this.settings = settings
    }

    override suspend fun validateKey(providerId: ProviderId, secret: String): Boolean {
        validated += secret
        failure?.let { throw BridgeException(it) }
        return validation()
    }

    override suspend fun quota(providerId: ProviderId): QuotaStatus? = knownQuota

    override suspend fun refreshQuota(providerId: ProviderId): QuotaStatus? {
        refreshCalls++
        refreshFailure?.let { throw BridgeException(it) }
        return refreshedQuota
    }

    override suspend fun saveKey(providerId: ProviderId, secret: String) {
        saveCalls++
        stored = secret
    }

    override suspend fun removeKey(providerId: ProviderId) {
        stored = null
    }

    override suspend fun restoreCredentials() {
        restoreCalls++
    }
}

class FakeStorageRepository(var bytes: Long = 1_000, var history: Int = 3) : StorageRepository {
    var cleared = 0
    var historyCleared = 0
    override suspend fun cacheStats() = CacheStats(bytes, 4, 10_000)
    override suspend fun clearCache() {
        cleared++; bytes = 0
    }

    override suspend fun historyCount() = history
    override suspend fun clearHistory() {
        historyCleared++; history = 0
    }
}
