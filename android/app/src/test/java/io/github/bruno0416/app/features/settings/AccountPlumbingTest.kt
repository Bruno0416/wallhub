package io.github.bruno0416.app.features.settings

import io.github.bruno0416.app.core.bridge.BridgeJson
import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.bridge.FakeEngineClient
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.DownloadAuthorization
import io.github.bruno0416.app.core.model.DownloadAvailability
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.features.settings.domain.CallbackOutcome
import io.github.bruno0416.app.core.model.OAuthClientConfig
import io.github.bruno0416.app.core.model.OAuthState
import io.github.bruno0416.app.core.model.OAuthStatus
import io.github.bruno0416.app.core.model.OAuthTokens
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.platform.PlatformException
import io.github.bruno0416.app.core.platform.SecretStore
import io.github.bruno0416.app.core.model.AccountProviderInfo
import io.github.bruno0416.app.core.model.OAuthPendingFlow
import io.github.bruno0416.app.core.model.OAuthStart
import io.github.bruno0416.app.features.settings.data.EngineProviderAccountRepository
import io.github.bruno0416.app.features.settings.domain.callbackProvider
import io.github.bruno0416.app.features.details.domain.DownloadAccess
import io.github.bruno0416.app.features.settings.domain.ProviderReadiness
import io.github.bruno0416.app.features.settings.domain.readiness
import io.github.bruno0416.app.features.settings.testCapabilities
import io.github.bruno0416.app.features.settings.testProvider
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class AccountSecrets : SecretStore {
    val map = mutableMapOf<String, String>()

    /** Ids whose write fails like a broken Keystore. */
    val failingWrites = mutableSetOf<String>()

    /** Ids whose read fails like a broken Keystore. */
    val failingReads = mutableSetOf<String>()
    override suspend fun get(id: String): String? {
        if (id in failingReads) throw PlatformException(ErrorKind.StorageFailure, "keystore unavailable")
        return map[id]
    }
    override suspend fun set(id: String, secret: String) {
        if (id in failingWrites) throw PlatformException(ErrorKind.StorageFailure, "keystore unavailable")
        map[id] = secret
    }

    override suspend fun remove(id: String) {
        map.remove(id)
    }
}

class AccountPlumbingTest {
    private val redirects = mapOf("deviantart" to REDIRECT)

    @Test
    fun onlyTheExactRedirectUriIsAccepted() {
        assertEquals("deviantart", callbackProvider("$REDIRECT?code=a&state=b", redirects))
        assertEquals("deviantart", callbackProvider("$REDIRECT?error=access_denied", redirects))
        assertEquals("deviantart", callbackProvider(REDIRECT, redirects))
        // As DeviantArt really sends it.
        assertEquals(
            "deviantart",
            callbackProvider("io.github.bruno0416.wallhub://oauth/deviantart?code=a&state=b&iss=https%3A%2F%2Fwww.deviantart.com", redirects),
        )
        for (other in listOf(
            "io.github.bruno0416.wallhub:///oauth/deviantart?code=a",
            "io.github.bruno0416.wallhub://evil/oauth/deviantart?code=a",
            "io.github.bruno0416.wallhub.dev://oauth/deviantart?code=a",
            "$REDIRECT/extra?code=a",
            "${REDIRECT}x?code=a",
            "io.github.bruno0416.wallhub.dev:/oauth/deviantart?code=a",
            "https://www.deviantart.com/oauth/deviantart?code=a",
            "$REDIRECT#code=a",
            "",
        )) {
            assertNull(other, callbackProvider(other, redirects))
        }
        assertNull(callbackProvider(REDIRECT, emptyMap()))
        assertNull(callbackProvider("?code=a", mapOf("deviantart" to "")))
    }

    @Test
    fun theGateNeedsAClientIdAndAnOpenLicenceGate() {
        assertFalse(OAuthClientConfig().isEnabled)
        assertFalse(OAuthClientConfig(clientId = "0", licenceGateOpen = false, redirectUri = REDIRECT).isEnabled)
        assertFalse(OAuthClientConfig(clientId = "  ", licenceGateOpen = true, redirectUri = REDIRECT).isEnabled)
        assertTrue(OAuthClientConfig(clientId = "0", licenceGateOpen = true, redirectUri = REDIRECT).isEnabled)
    }

    @Test
    fun accountTestingEnablesTheSignInButNotTheContent() {
        val testing = OAuthClientConfig(clientId = "86723", redirectUri = REDIRECT, accountTesting = true)
        assertTrue(testing.accountEnabled)
        assertFalse(testing.isEnabled)
        assertFalse(testing.copy(clientId = "").accountEnabled)
        assertFalse(OAuthClientConfig(clientId = "86723", redirectUri = REDIRECT).accountEnabled)
        assertTrue(OAuthClientConfig(clientId = "86723", licenceGateOpen = true, redirectUri = REDIRECT).accountEnabled)
    }

    @Test
    fun pendingFlowsNeverAppearInToString() {
        val flow = OAuthPendingFlow("test-state-000", "test-verifier-000", 1L)
        assertFalse(flow.toString().contains("test-state-000"))
        assertFalse(flow.toString().contains("test-verifier-000"))
    }

    @Test
    fun tokensNeverAppearInToString() {
        val tokens = OAuthTokens("test-access-000", 1L, "test-refresh-000", "browse", "someone")
        assertFalse(tokens.toString().contains("test-access-000"))
        assertFalse(tokens.toString().contains("test-refresh-000"))
    }

    @Test
    fun anAccountProviderIsReadyOnlyWhenConnected() {
        assertEquals(ProviderReadiness.SetupNeeded, testProvider(auth = AuthMode.OAuthAccount).readiness())
        assertEquals(ProviderReadiness.Ready, testProvider(hasCredential = true, auth = AuthMode.OAuthAccount).readiness())
        assertTrue(AuthMode.OAuthAccount.requiresCredential)
        assertFalse(AuthMode.OptionalApiKey.requiresCredential)
    }

    @Test
    fun perItemDownloadsFollowTheItemsAvailability() {
        val perItem = ProviderInfo(
            testProvider().descriptor.copy(capabilities = testCapabilities().copy(download = DownloadAuthorization.PerItem)),
            hasCredential = true,
        )
        assertEquals(DownloadAccess.Allowed, DownloadAccess.of(true, perItem, DownloadAvailability.Available))
        assertEquals(DownloadAccess.Allowed, DownloadAccess.of(true, perItem, null))
        for (refused in DownloadAvailability.entries - DownloadAvailability.Available) {
            val access = DownloadAccess.of(true, perItem, refused)
            assertEquals(refused.name, DownloadAccess.ItemNotOffered, access)
            assertTrue(access.blocked)
        }
        assertEquals(DownloadAccess.Resolving, DownloadAccess.of(false, perItem, DownloadAvailability.Available))
    }

    // Repository: Keystore-backed copy of the engine grant ----------------------------------------

    private val client = FakeEngineClient()
    private val secrets = AccountSecrets()
    private val receiverStates = mutableListOf<Boolean>()
    private val repo = EngineProviderAccountRepository({ EngineApi(client) }, secrets) { receiverStates += it }
    private val flow = OAuthPendingFlow("test-state-000", "test-verifier-0000000000000000000000000000000", 99L)
    private var engineState = OAuthState.Disconnected
    private val tokens = OAuthTokens("test-access-000", 1L, "test-refresh-000", "basic browse", "someone")
    private var revision = 0L

    private fun status(state: OAuthState) =
        BridgeJson.encodeToJsonElement(OAuthStatus.serializer(), OAuthStatus("deviantart", state, revision, "someone"))

    init {
        client.respond(
            "list_providers",
            BridgeJson.encodeToJsonElement(
                ListSerializer(ProviderInfo.serializer()),
                listOf(testProvider(id = "deviantart", auth = AuthMode.OAuthAccount), testProvider()),
            ),
        )
        client.respond(
            "list_account_providers",
            BridgeJson.encodeToJsonElement(
                ListSerializer(AccountProviderInfo.serializer()),
                listOf(AccountProviderInfo(testProvider(id = "deviantart", auth = AuthMode.OAuthAccount).descriptor, true)),
            ),
        )
        client.respond("oauth_pending", JsonNull)
        client.respondWith("oauth_status") { status(OAuthState.Connected) }
        client.respondWith("oauth_restore") { revision++; status(OAuthState.Connected) }
        client.respondWith("oauth_tokens") { BridgeJson.encodeToJsonElement(OAuthTokens.serializer(), tokens) }
        client.respondWith("oauth_disconnect") { revision++; status(OAuthState.Disconnected) }
    }

    @Test
    fun startUpRestoresTheStoredGrantOfAccountProvidersOnly() = runTest {
        secrets.map[EngineProviderAccountRepository.secretId("deviantart")] =
            BridgeJson.encodeToString(OAuthTokens.serializer(), tokens)
        repo.restoreAll()
        val restored = client.payloadsOf("oauth_restore").single()
        assertEquals("deviantart", restored["provider_id"]!!.jsonPrimitive.content)
        assertEquals(
            tokens,
            BridgeJson.decodeFromJsonElement(OAuthTokens.serializer(), restored["tokens"]!!),
        )
        // Same revision as restored: nothing to write back.
        repo.persistChanged()
        assertTrue(client.payloadsOf("oauth_tokens").isEmpty())
    }

    @Test
    fun aFailedStartUpRestoreNeverErasesTheStoredGrant() = runTest {
        val key = EngineProviderAccountRepository.secretId("deviantart")
        secrets.map[key] = BridgeJson.encodeToString(OAuthTokens.serializer(), tokens)
        secrets.failingReads += key
        val failed = runCatching { repo.restoreAll() }.exceptionOrNull()
        assertTrue(failed is PlatformException)
        // The engine holds no grant (revision differs from nothing stored): onStop or an
        // account event must not take that as "disconnected" and delete the stored copy.
        client.respond("oauth_tokens", JsonNull)
        repo.persistChanged()
        assertTrue(key in secrets.map)
    }

    @Test
    fun anUnreadableStoredGrantIsDropped() = runTest {
        secrets.map[EngineProviderAccountRepository.secretId("deviantart")] = "not json"
        repo.restoreAll()
        assertTrue(client.payloadsOf("oauth_restore").isEmpty())
        assertTrue(secrets.map.isEmpty())
    }

    @Test
    fun aChangedGrantIsStoredAndADisconnectRemovesIt() = runTest {
        repo.restoreAll()
        revision = 5 // e.g. a refresh while browsing
        repo.persistChanged()
        val stored = secrets.map.getValue(EngineProviderAccountRepository.secretId("deviantart"))
        assertEquals(tokens, BridgeJson.decodeFromString(OAuthTokens.serializer(), stored))
        assertFalse("the secret id never carries the token", secrets.map.keys.any { it.contains("test-") })

        client.respond("oauth_tokens", JsonNull)
        repo.disconnect("deviantart")
        assertTrue(secrets.map.isEmpty())
    }

    @Test
    fun completingStoresTheGrantAndFailuresBecomeOutcomes() = runTest {
        repo.restoreAll()
        client.respondWith("oauth_complete") { revision++; status(OAuthState.Connected) }
        val ok = repo.complete("deviantart", "$REDIRECT?code=c&state=s")
        assertTrue(ok is CallbackOutcome.Completed)
        assertEquals("$REDIRECT?code=c&state=s", client.payloadsOf("oauth_complete").single()["callback_uri"]!!.jsonPrimitive.content)
        assertTrue(secrets.map.containsKey(EngineProviderAccountRepository.secretId("deviantart")))

        client.fail("oauth_complete", ErrorKind.Cancelled)
        assertEquals(CallbackOutcome.Failed("deviantart", ErrorKind.Cancelled), repo.complete("deviantart", REDIRECT))
    }

    // OAuth-01: process death while the browser is in front -----------------------------------

    private fun pendingEngine() {
        client.respondWith("oauth_status") { status(engineState) }
        client.respondWith("oauth_start") {
            engineState = OAuthState.Pending
            BridgeJson.encodeToJsonElement(OAuthStart.serializer(), OAuthStart("https://www.deviantart.com/oauth2/authorize?x", 99L))
        }
        client.respondWith("oauth_pending") {
            if (engineState == OAuthState.Pending) BridgeJson.encodeToJsonElement(OAuthPendingFlow.serializer(), flow) else JsonNull
        }
        client.respondWith("oauth_cancel") { engineState = OAuthState.Disconnected; status(engineState) }
        client.respondWith("oauth_restore_pending") { engineState = OAuthState.Pending; kotlinx.serialization.json.JsonPrimitive(true) }
        client.respondWith("oauth_complete") { revision++; engineState = OAuthState.Connected; status(engineState) }
    }

    @Test
    fun startingStoresThePendingFlowAndEnablesTheReceiver() = runTest {
        pendingEngine()
        repo.restoreAll()
        repo.start("deviantart")
        val stored = secrets.map.getValue(EngineProviderAccountRepository.pendingId("deviantart"))
        assertEquals(flow, BridgeJson.decodeFromString(OAuthPendingFlow.serializer(), stored))
        assertEquals(true, receiverStates.last())
        repo.cancel("deviantart")
        assertFalse(secrets.map.containsKey(EngineProviderAccountRepository.pendingId("deviantart")))
        assertEquals(false, receiverStates.last())
    }

    @Test
    fun aRedirectInAFreshProcessRestoresThePendingFlowBeforeCompleting() = runTest {
        pendingEngine()
        // Left by the process that died while the browser was in front.
        secrets.map[EngineProviderAccountRepository.pendingId("deviantart")] =
            BridgeJson.encodeToString(OAuthPendingFlow.serializer(), flow)
        // The redirect activity runs first: no restoreAll() yet.
        val outcome = repo.complete("deviantart", "$REDIRECT?code=c&state=test-state-000")
        assertTrue(outcome is CallbackOutcome.Completed)
        val calls = client.calls.map { it.method }
        assertTrue(calls.indexOf("oauth_restore_pending") in 0 until calls.indexOf("oauth_complete"))
        assertFalse("single use", secrets.map.containsKey(EngineProviderAccountRepository.pendingId("deviantart")))
        assertTrue(secrets.map.containsKey(EngineProviderAccountRepository.secretId("deviantart")))
        assertEquals(false, receiverStates.last())
        // A later start-up restore does not run twice.
        repo.restoreAll()
        assertEquals(1, client.payloadsOf("oauth_restore_pending").size)
    }

    @Test
    fun aRefusedStoredFlowIsDroppedAndTheReceiverStaysOff() = runTest {
        pendingEngine()
        client.respond("oauth_restore_pending", kotlinx.serialization.json.JsonPrimitive(false))
        secrets.map[EngineProviderAccountRepository.pendingId("deviantart")] =
            BridgeJson.encodeToString(OAuthPendingFlow.serializer(), flow)
        repo.restoreAll()
        assertFalse(secrets.map.containsKey(EngineProviderAccountRepository.pendingId("deviantart")))
        assertEquals(listOf(false), receiverStates)
    }

    // OAuth-05: secure storage failure ---------------------------------------------------------

    @Test
    fun aFlowThatCannotBeStoredIsNotStarted() = runTest {
        pendingEngine()
        repo.restoreAll()
        secrets.failingWrites += EngineProviderAccountRepository.pendingId("deviantart")
        val e = runCatching { repo.start("deviantart") }.exceptionOrNull()
        assertTrue(e is PlatformException && e.kind == ErrorKind.StorageFailure)
        assertEquals(1, client.payloadsOf("oauth_cancel").size)
        assertFalse("receiver never enabled", receiverStates.contains(true))
    }

    @Test
    fun aGrantThatCannotBeStoredIsRevokedAndNeverConnected() = runTest {
        pendingEngine()
        repo.restoreAll()
        repo.start("deviantart")
        secrets.failingWrites += EngineProviderAccountRepository.secretId("deviantart")
        client.respondWith("oauth_disconnect") { revision++; engineState = OAuthState.Disconnected; status(engineState) }
        val outcome = repo.complete("deviantart", "$REDIRECT?code=c&state=test-state-000")
        assertEquals(CallbackOutcome.Failed("deviantart", ErrorKind.StorageFailure), outcome)
        assertEquals(1, client.payloadsOf("oauth_disconnect").size)
        assertFalse(secrets.map.containsKey(EngineProviderAccountRepository.secretId("deviantart")))
        assertFalse(secrets.map.containsKey(EngineProviderAccountRepository.pendingId("deviantart")))
        assertEquals(false, receiverStates.last())
    }
}
