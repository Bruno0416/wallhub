package io.github.bruno0416.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Public OAuth client of a provider that needs an account. No secret: public client with PKCE.
 * Content (browse, search, downloads) exists only when [isEnabled]; the account sign-in alone
 * when [accountEnabled] (licence gate open, or [accountTesting], set only by non-release builds).
 */
@Serializable
data class OAuthClientConfig(
    @SerialName("client_id") val clientId: String = "",
    @SerialName("licence_gate_open") val licenceGateOpen: Boolean = false,
    @SerialName("redirect_uri") val redirectUri: String = "",
    @SerialName("account_testing") val accountTesting: Boolean = false,
) {
    val isEnabled: Boolean get() = clientId.isNotBlank() && licenceGateOpen
    val accountEnabled: Boolean get() = clientId.isNotBlank() && (licenceGateOpen || accountTesting)
}

/** A provider with an account sign-in; [contentEnabled] is false while only the account exists. */
@Serializable
data class AccountProviderInfo(
    val descriptor: ProviderDescriptor,
    @SerialName("content_enabled") val contentEnabled: Boolean,
)

/**
 * A browser authorization in progress, kept in Keystore-backed storage while the browser is in
 * front so it survives process death. Secret: never log or persist elsewhere.
 */
@Serializable
data class OAuthPendingFlow(
    val state: String,
    @SerialName("code_verifier") val codeVerifier: String,
    @SerialName("expires_at_ms") val expiresAtMs: Long,
) {
    override fun toString(): String = "OAuthPendingFlow(<redacted>, expiresAtMs=$expiresAtMs)"
}

/** The engine changed a stored grant (refresh, revocation, connect, disconnect): store it now. */
@Serializable
data class AccountChanged(
    @SerialName("provider_id") val providerId: ProviderId,
    @SerialName("token_revision") val tokenRevision: Long,
)

/** Event-queue shape of [AccountChanged] (`{"account_changed": {...}}`). */
@Serializable
data class AccountEvent(@SerialName("account_changed") val accountChanged: AccountChanged)

@Serializable
enum class OAuthState { Disconnected, Pending, Connected, ReconnectRequired }

/** Account state of an OAuth provider. [tokenRevision] changes whenever the tokens change. */
@Serializable
data class OAuthStatus(
    @SerialName("provider_id") val providerId: ProviderId,
    val state: OAuthState,
    @SerialName("token_revision") val tokenRevision: Long,
    val username: String? = null,
)

/** Authorization request to open in the browser; the flow expires at [expiresAtMs]. */
@Serializable
data class OAuthStart(
    @SerialName("authorize_url") val authorizeUrl: String,
    @SerialName("expires_at_ms") val expiresAtMs: Long,
)

/** Grant exported for Keystore-backed storage. Secret: never log or persist elsewhere. */
@Serializable
data class OAuthTokens(
    @SerialName("access_token") val accessToken: String,
    @SerialName("expires_at_ms") val expiresAtMs: Long,
    @SerialName("refresh_token") val refreshToken: String? = null,
    val scope: String,
    val username: String? = null,
) {
    override fun toString(): String = "OAuthTokens(<redacted>, expiresAtMs=$expiresAtMs, scope=$scope)"
}
