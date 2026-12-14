package io.github.bruno0416.app.features.settings.domain

import io.github.bruno0416.app.core.model.OAuthStart
import io.github.bruno0416.app.core.model.OAuthStatus
import io.github.bruno0416.app.core.model.ProviderId

/**
 * Accounts of providers that need one (OAuth with PKCE, ADR-0027). The engine holds the grant in
 * memory; implementations keep a copy in Keystore-backed storage so it survives the process.
 * Every function throws `BridgeException` on an engine error.
 */
interface ProviderAccountRepository {
    suspend fun status(providerId: ProviderId): OAuthStatus

    /**
     * Starts an authorization; the returned URL is opened in the browser. The pending flow is
     * kept in secure storage first: a `PlatformException` (StorageFailure) means it could not be,
     * and no flow was left pending.
     */
    suspend fun start(providerId: ProviderId): OAuthStart

    /**
     * Completes the pending authorization with the redirect URI the browser delivered and stores
     * the new grant. Never throws for an engine or storage failure: it is the returned outcome.
     * When the grant cannot be stored securely it is revoked and the outcome is a
     * `StorageFailure` (never reported as connected, never kept elsewhere).
     */
    suspend fun complete(providerId: ProviderId, callbackUri: String): CallbackOutcome

    suspend fun cancel(providerId: ProviderId): OAuthStatus

    /** Revokes and forgets the grant, in the engine and in secure storage. */
    suspend fun disconnect(providerId: ProviderId): OAuthStatus

    /**
     * Hands every stored grant, and any authorization left pending by a process that died while
     * the browser was in front, to the engine. Call once at start-up.
     */
    suspend fun restoreAll()

    /** Stores the grants that changed since they were last stored (refreshes included). */
    suspend fun persistChanged()
}

/**
 * The app's receiver of OAuth redirects. It is switched on only while an authorization is
 * pending, so when several builds of the app are installed (they share the redirect scheme) only
 * the one waiting for a redirect can receive it.
 */
fun interface RedirectReceiver {
    fun setEnabled(enabled: Boolean)
}

/** Opens an authorization URL in a browser the user trusts (not a WebView). */
fun interface AuthorizationBrowser {
    /** False when no browser can open it. */
    fun open(url: String): Boolean
}
