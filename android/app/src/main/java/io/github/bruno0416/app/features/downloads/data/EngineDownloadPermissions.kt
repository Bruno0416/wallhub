package io.github.bruno0416.app.features.downloads.data

import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.model.DownloadAuthorization
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.features.downloads.domain.DownloadPermissions

/** [DownloadPermissions] from the active providers' declared download authorisation. */
class EngineDownloadPermissions(private val engine: suspend () -> EngineApi) : DownloadPermissions {
    override suspend fun savableProviders(): Set<ProviderId> =
        engine().listProviders()
            .filter {
                val download = it.descriptor.capabilities.download
                // A per-item provider is savable; the engine refuses items it does not offer.
                download == DownloadAuthorization.Authorized || download == DownloadAuthorization.PerItem
            }
            .mapTo(HashSet()) { it.descriptor.id }
}
