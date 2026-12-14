package io.github.bruno0416.app.features.settings.domain

import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.ProviderInfo

/**
 * Whether a provider can be browsed as it is, derived only from its declared [AuthMode] and
 * whether a key is stored. Shown wherever a provider is
 * summarised (settings rows, provider screen, drawer).
 *
 * There is no "temporarily unavailable" state: the app keeps no last-known error per provider.
 */
enum class ProviderReadiness {
    /** No key needed, or the user's key is stored, or the account is connected. */
    Ready,

    /** Works fully without a key; a key is optional. */
    KeyOptional,

    /** Not browsable until the user adds their personal key or connects an account. */
    SetupNeeded,
}

/** Pure mapping, unit tested for every [AuthMode] x credential combination. */
fun ProviderInfo.readiness(): ProviderReadiness {
    if (hasCredential) return ProviderReadiness.Ready
    return when (descriptor.auth) {
        AuthMode.None -> ProviderReadiness.Ready
        AuthMode.OptionalApiKey -> ProviderReadiness.KeyOptional
        AuthMode.RequiredApiKey, AuthMode.OAuthAccount -> ProviderReadiness.SetupNeeded
    }
}
