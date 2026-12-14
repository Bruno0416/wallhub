package io.github.bruno0416.app.features.settings.data

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.bridge.BridgeJson
import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.OAuthPendingFlow
import io.github.bruno0416.app.core.model.OAuthStart
import io.github.bruno0416.app.core.model.OAuthState
import io.github.bruno0416.app.core.model.OAuthStatus
import io.github.bruno0416.app.core.model.OAuthTokens
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.platform.PlatformException
import io.github.bruno0416.app.core.platform.SecretStore
import io.github.bruno0416.app.features.settings.domain.CallbackOutcome
import io.github.bruno0416.app.features.settings.domain.ProviderAccountRepository
import io.github.bruno0416.app.features.settings.domain.RedirectReceiver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException

/**
 * [ProviderAccountRepository] over the engine's OAuth methods. The grant is copied to [secrets]
 * (Keystore-backed, ADR-0009/ADR-0027) under [secretId], and a pending browser flow under
 * [pendingId] while the browser is in front; neither reaches SQLite or logs. A grant is written
 * again only when the engine's token revision moved since the last write. [receiver] is on only
 * while a flow is pending.
 */
class EngineProviderAccountRepository(
    private val engine: suspend () -> EngineApi,
    private val secrets: SecretStore,
    private val receiver: RedirectReceiver = RedirectReceiver { },
) : ProviderAccountRepository {
    private val lock = Mutex()

    /** Token revision last written to [secrets], by provider. */
    private val stored = HashMap<ProviderId, Long>()

    /** [restoreAll] ran. A redirect can arrive in a fresh process before it does. */
    private var restored = false

    override suspend fun status(providerId: ProviderId): OAuthStatus = engine().oauthStatus(providerId)

    override suspend fun start(providerId: ProviderId): OAuthStart = lock.withLock {
        val api = engine()
        val start = api.oauthStart(providerId)
        try {
            val flow = api.oauthPending(providerId)
                ?: throw PlatformException(ErrorKind.Unexpected, "pending flow missing after start")
            secrets.set(pendingId(providerId), encode(OAuthPendingFlow.serializer(), flow))
        } catch (e: CancellationException) {
            api.oauthCancel(providerId)
            throw e
        } catch (e: PlatformException) {
            // Without a stored copy a process death would lose the flow: do not open the browser.
            api.oauthCancel(providerId)
            throw PlatformException(ErrorKind.StorageFailure, "pending flow not stored", e)
        }
        receiver.setEnabled(true)
        start
    }

    override suspend fun complete(providerId: ProviderId, callbackUri: String): CallbackOutcome = lock.withLock {
        val api = try {
            engine()
        } catch (e: BridgeException) {
            return@withLock CallbackOutcome.Failed(providerId, e.kind)
        }
        // After process death the redirect activity is the first component to run: bring the
        // stored grant and pending flow back before completing, or the flow would look unknown.
        if (!restored) {
            try {
                restoreLocked(api)
            } catch (e: BridgeException) {
                return@withLock CallbackOutcome.Failed(providerId, e.kind)
            } catch (e: PlatformException) {
                return@withLock CallbackOutcome.Failed(providerId, ErrorKind.StorageFailure)
            }
        }
        val outcome = try {
            val status = api.oauthComplete(providerId, callbackUri)
            try {
                write(api, providerId, status)
                CallbackOutcome.Completed(providerId, status)
            } catch (e: PlatformException) {
                // Connected in memory but not storable securely: revoke rather than keep a grant
                // the app could lose or would have to keep elsewhere.
                stored.remove(providerId)
                runCatching { api.oauthDisconnect(providerId) }
                runCatching { secrets.remove(secretId(providerId)) }
                CallbackOutcome.Failed(providerId, ErrorKind.StorageFailure)
            }
        } catch (e: BridgeException) {
            CallbackOutcome.Failed(providerId, e.kind)
        }
        settlePending(api, providerId)
        outcome
    }

    override suspend fun cancel(providerId: ProviderId): OAuthStatus = lock.withLock {
        val api = engine()
        val status = api.oauthCancel(providerId)
        settlePending(api, providerId)
        status
    }

    override suspend fun disconnect(providerId: ProviderId): OAuthStatus = lock.withLock {
        val api = engine()
        val status = api.oauthDisconnect(providerId)
        write(api, providerId, status)
        settlePending(api, providerId)
        status
    }

    override suspend fun restoreAll() = lock.withLock {
        if (!restored) restoreLocked(engine())
    }

    private suspend fun restoreLocked(api: EngineApi) {
        var anyPending = false
        for (info in api.listAccountProviders()) {
            val id = info.descriptor.id
            val raw = secrets.get(secretId(id))
            val tokens = raw?.let { decode(OAuthTokens.serializer(), it) }
            val status = when {
                raw == null -> api.oauthStatus(id)
                tokens == null -> forget(api, id)
                else -> try {
                    api.oauthRestore(id, tokens)
                } catch (e: BridgeException) {
                    if (e.kind != ErrorKind.InvalidInput) throw e
                    forget(api, id)
                }
            }
            stored[id] = status.tokenRevision
            anyPending = restorePending(api, id) || anyPending
        }
        receiver.setEnabled(anyPending)
        restored = true
    }

    override suspend fun persistChanged() = lock.withLock {
        // Before a successful restore the engine holds no grant yet: comparing revisions now
        // would erase the stored grant. A failed start-up restore is retried by the next redirect.
        if (!restored) return@withLock
        val api = engine()
        for (info in api.listAccountProviders()) {
            val id = info.descriptor.id
            val status = api.oauthStatus(id)
            if (stored[id] != status.tokenRevision) write(api, id, status)
        }
    }

    /** Reloads a flow left pending by a dead process; drops it when the engine refuses it. */
    private suspend fun restorePending(api: EngineApi, providerId: ProviderId): Boolean {
        val raw = secrets.get(pendingId(providerId)) ?: return false
        val flow = decode(OAuthPendingFlow.serializer(), raw)
        val restored = flow != null && api.oauthRestorePending(providerId, flow)
        if (!restored) secrets.remove(pendingId(providerId))
        return restored
    }

    /**
     * After a flow may have ended: drop its stored copy unless the engine still waits for it (a
     * forged callback with a wrong state leaves the real flow pending), and switch the receiver
     * off when nothing is pending. Storage errors here are not the user's concern: the engine
     * refuses an ended flow even if its copy survived.
     */
    private suspend fun settlePending(api: EngineApi, providerId: ProviderId) {
        val stillPending = runCatching { api.oauthStatus(providerId).state == OAuthState.Pending }.getOrDefault(false)
        if (!stillPending) {
            try {
                secrets.remove(pendingId(providerId))
            } catch (e: PlatformException) {
                android.util.Log.w(TAG, "pending flow copy not removed: ${e.kind}")
            }
        }
        receiver.setEnabled(stillPending)
    }

    /** An unreadable or rejected stored grant: drop it; the user connects again. */
    private suspend fun forget(api: EngineApi, providerId: ProviderId): OAuthStatus {
        secrets.remove(secretId(providerId))
        return api.oauthStatus(providerId)
    }

    /** Writes the engine's current grant of [providerId] (or removes it). Caller holds [lock]. */
    private suspend fun write(api: EngineApi, providerId: ProviderId, status: OAuthStatus) {
        val tokens = api.oauthTokens(providerId)
        if (tokens == null) {
            secrets.remove(secretId(providerId))
        } else {
            secrets.set(secretId(providerId), encode(OAuthTokens.serializer(), tokens))
        }
        stored[providerId] = status.tokenRevision
    }

    private fun <T> encode(serializer: KSerializer<T>, value: T): String = BridgeJson.encodeToString(serializer, value)

    private fun <T> decode(serializer: KSerializer<T>, raw: String): T? = try {
        BridgeJson.decodeFromString(serializer, raw)
    } catch (e: SerializationException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    companion object {
        private const val TAG = "ProviderAccounts"

        /** Stable secure-storage id of a provider's grant (never the product name). */
        fun secretId(providerId: ProviderId): String = "oauth.$providerId"

        /** Stable secure-storage id of a provider's pending browser flow. */
        fun pendingId(providerId: ProviderId): String = "oauth.pending.$providerId"
    }
}
