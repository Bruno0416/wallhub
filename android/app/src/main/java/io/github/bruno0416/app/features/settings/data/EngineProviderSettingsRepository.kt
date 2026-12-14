package io.github.bruno0416.app.features.settings.data

import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.ProviderSettings
import io.github.bruno0416.app.core.model.QuotaStatus
import io.github.bruno0416.app.core.platform.SecretStore
import io.github.bruno0416.app.features.settings.domain.ProviderSettingsRepository

class EngineProviderSettingsRepository(
    private val engine: suspend () -> EngineApi,
    private val secrets: SecretStore,
) : ProviderSettingsRepository {
    override suspend fun providers(): List<ProviderInfo> = engine().listProviders()

    override suspend fun accountOnlyProviders(): List<io.github.bruno0416.app.core.model.ProviderDescriptor> =
        engine().listAccountProviders().filterNot { it.contentEnabled }.map { it.descriptor }

    override suspend fun settings(providerId: ProviderId): ProviderSettings = engine().getProviderSettings(providerId)

    override suspend fun saveSettings(settings: ProviderSettings) = engine().setProviderSettings(settings)

    override suspend fun validateKey(providerId: ProviderId, secret: String): Boolean =
        engine().validateCredential(providerId, secret)

    override suspend fun quota(providerId: ProviderId): QuotaStatus? = engine().providerQuota(providerId)

    override suspend fun refreshQuota(providerId: ProviderId): QuotaStatus? = engine().providerQuotaRefresh(providerId)

    override suspend fun saveKey(providerId: ProviderId, secret: String) {
        secrets.set(providerId, secret)
        engine().setCredential(providerId, secret)
    }

    override suspend fun removeKey(providerId: ProviderId) {
        secrets.remove(providerId)
        engine().setCredential(providerId, null)
    }

    override suspend fun restoreCredentials() {
        val api = engine()
        for (info in api.listProviders()) {
            if (info.descriptor.auth == AuthMode.None || info.descriptor.auth == AuthMode.OAuthAccount) continue
            val secret = secrets.get(info.descriptor.id) ?: continue
            api.setCredential(info.descriptor.id, secret)
        }
    }
}
