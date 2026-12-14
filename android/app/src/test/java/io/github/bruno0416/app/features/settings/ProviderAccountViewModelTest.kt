package io.github.bruno0416.app.features.settings

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.OAuthStart
import io.github.bruno0416.app.core.model.OAuthState
import io.github.bruno0416.app.core.model.OAuthStatus
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.features.settings.domain.AuthorizationCallbacks
import io.github.bruno0416.app.features.settings.domain.CallbackOutcome
import io.github.bruno0416.app.features.settings.domain.ProviderAccountRepository
import io.github.bruno0416.app.features.settings.presentation.state.AccountFailure
import io.github.bruno0416.app.features.settings.presentation.state.ProviderAccountViewModel
import io.github.bruno0416.app.features.library.LibraryMainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

const val REDIRECT = "io.github.bruno0416.wallhub:/oauth/deviantart"

/** In-memory engine account: Disconnected -> Pending -> Connected, like the Rust session. */
class FakeAccountRepository : ProviderAccountRepository {
    var state = OAuthState.Disconnected
    var username: String? = null
    var revision = 0L
    var completeError: ErrorKind? = null
    var startError: ErrorKind? = null

    /** A refused redirect that was not ours leaves the real flow pending in the engine. */
    var completeKeepsPending = false

    /** When set, [complete] waits for it (a redirect still being completed). */
    var completeGate: CompletableDeferred<Unit>? = null
    val calls = mutableListOf<String>()
    var persisted = 0

    private fun status() = OAuthStatus("deviantart", state, revision, username)

    override suspend fun status(providerId: ProviderId) = status().also { calls += "status" }

    override suspend fun start(providerId: ProviderId): OAuthStart {
        calls += "start"
        startError?.let { throw BridgeException(it) }
        state = OAuthState.Pending
        return OAuthStart("https://www.deviantart.com/oauth2/authorize?state=x", 1L)
    }

    override suspend fun complete(providerId: ProviderId, callbackUri: String): CallbackOutcome {
        calls += "complete"
        completeGate?.await()
        completeError?.let {
            if (!completeKeepsPending) state = OAuthState.Disconnected
            return CallbackOutcome.Failed(providerId, it)
        }
        state = OAuthState.Connected
        username = "someone"
        revision++
        persisted++
        return CallbackOutcome.Completed(providerId, status())
    }

    override suspend fun cancel(providerId: ProviderId): OAuthStatus {
        calls += "cancel"
        if (state == OAuthState.Pending) state = OAuthState.Disconnected
        return status()
    }

    override suspend fun disconnect(providerId: ProviderId): OAuthStatus {
        calls += "disconnect"
        state = OAuthState.Disconnected
        username = null
        revision++
        return status()
    }

    override suspend fun restoreAll() {
        calls += "restore"
    }

    override suspend fun persistChanged() {
        persisted++
    }
}

class ProviderAccountViewModelTest {
    @get:Rule val dispatcher = LibraryMainDispatcherRule()

    private val repo = FakeAccountRepository()
    private val opened = mutableListOf<String>()
    private var browserWorks = true
    private val callbacks = AuthorizationCallbacks(
        CoroutineScope(Dispatchers.Main),
        repo,
        mapOf("deviantart" to REDIRECT),
    )
    private var changes = 0

    private fun viewModel() = ProviderAccountViewModel(
        providerId = "deviantart",
        repository = repo,
        callbacks = callbacks,
        browser = { url -> opened += url; browserWorks },
        onAccountChanged = { changes++ },
    )

    @Test
    fun startsDisconnected() = runTest {
        val state = viewModel().state.value
        assertFalse(state.loading)
        assertEquals(OAuthState.Disconnected, state.state)
        assertNull(state.username)
    }

    @Test
    fun connectOpensTheBrowserAndTheRedirectConnects() = runTest {
        val vm = viewModel()
        vm.connect()
        assertEquals(listOf("https://www.deviantart.com/oauth2/authorize?state=x"), opened)
        assertEquals(OAuthState.Pending, vm.state.value.state)

        assertTrue(callbacks.deliver("$REDIRECT?code=c&state=x"))
        vm.onResume() // returning from the browser while the redirect is handled
        assertEquals(OAuthState.Connected, vm.state.value.state)
        assertEquals("someone", vm.state.value.username)
        assertEquals(1, changes)
        assertEquals(1, repo.persisted)
        assertFalse("not cancelled", "cancel" in repo.calls)
    }

    @Test
    fun resumingWhileTheRedirectIsStillCompletingDoesNotCancel() = runTest {
        val vm = viewModel()
        vm.connect()
        repo.completeGate = CompletableDeferred()
        callbacks.deliver("$REDIRECT?code=c&state=x")
        assertTrue(callbacks.busy)
        vm.onResume()
        assertFalse("cancel" in repo.calls)
        repo.completeGate!!.complete(Unit)
        assertEquals(OAuthState.Connected, vm.state.value.state)
        assertFalse(callbacks.busy)
    }

    @Test
    fun closingTheBrowserWithoutFinishingCancelsThePendingFlow() = runTest {
        val vm = viewModel()
        vm.connect()
        vm.onResume()
        assertTrue("cancel" in repo.calls)
        assertEquals(OAuthState.Disconnected, vm.state.value.state)
        assertNull(vm.state.value.failure)
    }

    @Test
    fun aResumeBeforeAnyConnectDoesNothing() = runTest {
        val vm = viewModel()
        vm.onResume()
        assertFalse("cancel" in repo.calls)
    }

    @Test
    fun theCancelButtonAbandonsTheFlow() = runTest {
        val vm = viewModel()
        vm.connect()
        vm.cancel()
        assertEquals(OAuthState.Disconnected, vm.state.value.state)
        vm.onResume()
        assertEquals(1, repo.calls.count { it == "cancel" })
    }

    @Test
    fun denyingAccessInTheBrowserIsNotAnError() = runTest {
        val vm = viewModel()
        vm.connect()
        repo.completeError = ErrorKind.Cancelled
        callbacks.deliver("$REDIRECT?error=access_denied&state=x")
        assertEquals(OAuthState.Disconnected, vm.state.value.state)
        assertNull(vm.state.value.failure)
        assertEquals(0, changes)
    }

    @Test
    fun aForeignRedirectIsIgnoredQuietly() = runTest {
        val vm = viewModel()
        vm.connect()
        repo.completeError = ErrorKind.InvalidInput
        repo.completeKeepsPending = true
        callbacks.deliver("$REDIRECT?error=access_denied&state=forged")
        assertNull(vm.state.value.failure)
        assertEquals("the real authorization keeps waiting", OAuthState.Pending, vm.state.value.state)
        assertEquals(0, changes)
    }

    @Test
    fun aRefusedRedirectThatEndedTheFlowIsShown() = runTest {
        val vm = viewModel()
        vm.connect()
        repo.completeError = ErrorKind.InvalidInput
        callbacks.deliver("$REDIRECT?code=c&state=x&iss=https%3A%2F%2Fother.example")
        assertEquals(AccountFailure.Refused, vm.state.value.failure)
        assertEquals(OAuthState.Disconnected, vm.state.value.state)
    }

    @Test
    fun aStorageFailureIsReportedAsSuch() = runTest {
        val vm = viewModel()
        vm.connect()
        repo.completeError = ErrorKind.StorageFailure
        callbacks.deliver("$REDIRECT?code=c&state=x")
        assertEquals(AccountFailure.Storage, vm.state.value.failure)
        assertEquals(0, changes)
    }

    @Test
    fun aRefusedAuthorizationIsShown() = runTest {
        val vm = viewModel()
        vm.connect()
        repo.completeError = ErrorKind.AuthenticationRequired
        callbacks.deliver("$REDIRECT?code=bad&state=x")
        assertEquals(AccountFailure.Refused, vm.state.value.failure)
        assertEquals(OAuthState.Disconnected, vm.state.value.state)
    }

    @Test
    fun withoutABrowserThePendingFlowIsCancelled() = runTest {
        browserWorks = false
        val vm = viewModel()
        vm.connect()
        assertEquals(AccountFailure.NoBrowser, vm.state.value.failure)
        assertEquals(OAuthState.Disconnected, vm.state.value.state)
    }

    @Test
    fun aStartFailureIsShownWithoutOpeningTheBrowser() = runTest {
        repo.startError = ErrorKind.Offline
        val vm = viewModel()
        vm.connect()
        assertTrue(opened.isEmpty())
        assertEquals(AccountFailure.Connection, vm.state.value.failure)
    }

    @Test
    fun disconnectAsksFirstThenForgetsTheAccount() = runTest {
        repo.state = OAuthState.Connected
        repo.username = "someone"
        val vm = viewModel()
        vm.askDisconnect()
        assertTrue(vm.state.value.confirmDisconnect)
        vm.dismissDisconnect()
        assertFalse("disconnect" in repo.calls)
        vm.askDisconnect()
        vm.disconnect()
        assertFalse(vm.state.value.confirmDisconnect)
        assertEquals(OAuthState.Disconnected, vm.state.value.state)
        assertNull(vm.state.value.username)
        assertEquals(1, changes)
    }

    @Test
    fun anotherProvidersRedirectIsIgnored() = runTest {
        val vm = viewModel()
        vm.connect()
        assertFalse(callbacks.deliver("io.github.bruno0416.wallhub:/oauth/other?code=c&state=x"))
        assertEquals(OAuthState.Pending, vm.state.value.state)
        assertFalse("complete" in repo.calls)
    }
}
