package io.github.bruno0416.app.core.providers

import io.github.bruno0416.app.core.model.ProviderId

/** Display names of the providers, so every library item can show where it comes from. */
fun interface ProviderNameSource {
    suspend fun names(): Map<ProviderId, String>
}
