package io.github.bruno0416.app.features.settings.domain

import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.ProviderSettings
import io.github.bruno0416.app.core.model.QuotaStatus

/**
 * Provider catalogue, per-provider settings and API keys. A key lives only in the secret store
 * and in engine memory; it never reaches SQLite, logs or UI state.
 */
interface ProviderSettingsRepository {
    suspend fun providers(): List<ProviderInfo>

    /**
     * Providers whose account sign-in exists but whose content is not offered (licence gate
     * closed, account testing on in a non-release build). Absent from [providers].
     */
    suspend fun accountOnlyProviders(): List<io.github.bruno0416.app.core.model.ProviderDescriptor> = emptyList()

    suspend fun settings(providerId: ProviderId): ProviderSettings

    suspend fun saveSettings(settings: ProviderSettings)

    /** Asks the provider whether [secret] works, without storing it. */
    suspend fun validateKey(providerId: ProviderId, secret: String): Boolean

    /** Stores [secret] securely, then hands it to the engine. */
    suspend fun saveKey(providerId: ProviderId, secret: String)

    /** Removes the stored key and clears it from the engine. */
    suspend fun removeKey(providerId: ProviderId)

    /** Last observed request budget (no network); null when the provider does not report one. */
    suspend fun quota(providerId: ProviderId): QuotaStatus?

    /** Asks the provider for its budget. Costs one request that also counts against the budget. */
    suspend fun refreshQuota(providerId: ProviderId): QuotaStatus?

    /** Pushes every stored key to the engine (start-up). A missing or unreadable key is skipped. */
    suspend fun restoreCredentials()
}
