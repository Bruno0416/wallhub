package io.github.bruno0416.app.features.settings.presentation.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.OAuthState
import io.github.bruno0416.app.core.model.OAuthStatus
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.platform.PlatformException
import io.github.bruno0416.app.features.settings.domain.AuthorizationBrowser
import io.github.bruno0416.app.features.settings.domain.AuthorizationCallbacks
import io.github.bruno0416.app.features.settings.domain.CallbackOutcome
import io.github.bruno0416.app.features.settings.domain.ProviderAccountRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why the last account action failed, for the section's message. */
enum class AccountFailure {
    /** No browser could open the authorization page. */
    NoBrowser,

    /** The provider refused the authorization or the grant (connect again). */
    Refused,

    /** Network, rate limit or provider outage: trying again later may work. */
    Connection,

    /** The device's secure storage failed: nothing was kept, connecting again may work. */
    Storage,

    /** Anything else (unexpected). */
    Other,
}

data class ProviderAccountUiState(
    val loading: Boolean = true,
    val status: OAuthStatus? = null,
    /** A start, completion or disconnect is running. */
    val working: Boolean = false,
    val failure: AccountFailure? = null,
    /** Asking to confirm the disconnection. */
    val confirmDisconnect: Boolean = false,
) {
    val state: OAuthState get() = status?.state ?: OAuthState.Disconnected
    val username: String? get() = status?.username?.takeIf { it.isNotBlank() }
}

/**
 * The "account" section of a provider that needs one: connect (browser authorization with PKCE),
 * show who is connected, disconnect. A user who closes the browser without finishing is noticed
 * when the screen resumes, and the pending authorization is cancelled.
 */
class ProviderAccountViewModel(
    private val providerId: ProviderId,
    private val repository: ProviderAccountRepository,
    private val callbacks: AuthorizationCallbacks,
    private val browser: AuthorizationBrowser,
    /** Called after the account changed, so other screens re-read the provider. */
    private val onAccountChanged: () -> Unit = {},
) : ViewModel() {
    private val mutable = MutableStateFlow(ProviderAccountUiState())
    val state: StateFlow<ProviderAccountUiState> = mutable.asStateFlow()

    /** The browser was opened for the current pending authorization. */
    private var browserOpened = false

    init {
        viewModelScope.launch {
            callbacks.outcomes.collect { outcome -> if (outcome.providerId == providerId) onOutcome(outcome) }
        }
        load()
    }

    fun load() {
        viewModelScope.launch {
            val status = attempt { repository.status(providerId) }
            mutable.update { it.copy(loading = false, status = status ?: it.status) }
        }
    }

    fun connect() {
        if (mutable.value.working) return
        mutable.update { it.copy(working = true, failure = null) }
        viewModelScope.launch {
            try {
                val start = repository.start(providerId)
                if (browser.open(start.authorizeUrl)) {
                    browserOpened = true
                    mutable.update { it.copy(working = false, status = repository.status(providerId)) }
                } else {
                    val status = repository.cancel(providerId)
                    mutable.update { it.copy(working = false, status = status, failure = AccountFailure.NoBrowser) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeException) {
                mutable.update { it.copy(working = false, failure = e.kind.toFailure()) }
            } catch (e: PlatformException) {
                mutable.update {
                    it.copy(working = false, status = attemptQuiet() ?: it.status, failure = e.kind.toFailure())
                }
            }
        }
    }

    private suspend fun attemptQuiet(): OAuthStatus? = try {
        repository.status(providerId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /**
     * The screen is visible again. If the browser was opened and no redirect is being completed,
     * the user came back without finishing: the pending authorization is cancelled.
     */
    fun onResume() {
        if (!browserOpened || callbacks.busy) return
        if (mutable.value.state != OAuthState.Pending) return
        browserOpened = false
        cancel()
    }

    /** Abandons the pending authorization. */
    fun cancel() {
        browserOpened = false
        viewModelScope.launch {
            val status = attempt { repository.cancel(providerId) }
            mutable.update { it.copy(status = status ?: it.status, working = false) }
        }
    }

    fun askDisconnect() = mutable.update { it.copy(confirmDisconnect = true) }

    fun dismissDisconnect() = mutable.update { it.copy(confirmDisconnect = false) }

    fun disconnect() {
        mutable.update { it.copy(confirmDisconnect = false, working = true, failure = null) }
        viewModelScope.launch {
            val status = attempt { repository.disconnect(providerId) }
            mutable.update { it.copy(status = status ?: it.status, working = false) }
            if (status != null) onAccountChanged()
        }
    }

    fun dismissFailure() = mutable.update { it.copy(failure = null) }

    private fun onOutcome(outcome: CallbackOutcome) {
        browserOpened = false
        when (outcome) {
            is CallbackOutcome.Completed -> {
                mutable.update { it.copy(status = outcome.status, working = false, failure = null) }
                onAccountChanged()
            }
            is CallbackOutcome.Failed -> {
                if (outcome.kind == ErrorKind.InvalidInput) {
                    onRefusedRedirect()
                    return
                }
                // Denied in the browser: back to "not connected" without an error message.
                val failure = if (outcome.kind == ErrorKind.Cancelled) null else outcome.kind.toFailure()
                mutable.update { it.copy(working = false, failure = failure) }
                load()
            }
        }
    }

    /**
     * The engine refused the redirect as not matching (state, redirect or issuer). When the real
     * authorization is still pending the redirect was not ours: stay quiet. Otherwise the flow
     * ended on it, so the user must see that the sign-in failed.
     */
    private fun onRefusedRedirect() {
        viewModelScope.launch {
            val status = attempt { repository.status(providerId) }
            val stillPending = status?.state == OAuthState.Pending
            mutable.update {
                it.copy(
                    loading = false,
                    working = false,
                    status = status ?: it.status,
                    failure = if (stillPending || status == null) it.failure else AccountFailure.Refused,
                )
            }
        }
    }

    /** Runs a repository call; a failure is shown (null result), never thrown. */
    private suspend fun attempt(call: suspend () -> OAuthStatus): OAuthStatus? = try {
        call()
    } catch (e: CancellationException) {
        throw e
    } catch (e: BridgeException) {
        mutable.update { it.copy(failure = e.kind.toFailure()) }
        null
    } catch (e: PlatformException) {
        mutable.update { it.copy(failure = e.kind.toFailure()) }
        null
    }
}

internal fun ErrorKind.toFailure(): AccountFailure = when (this) {
    ErrorKind.AuthenticationRequired, ErrorKind.InvalidApiKey, ErrorKind.InvalidInput,
    ErrorKind.InvalidResponse, ErrorKind.ContentRestricted,
    -> AccountFailure.Refused
    ErrorKind.Offline, ErrorKind.Timeout, ErrorKind.ConnectionFailure, ErrorKind.RateLimited,
    ErrorKind.QuotaExhausted,
    -> AccountFailure.Connection
    ErrorKind.StorageFailure -> AccountFailure.Storage
    else -> AccountFailure.Other
}
