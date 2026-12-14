package io.github.bruno0416.app.features.settings.domain

import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.OAuthStatus
import io.github.bruno0416.app.core.model.ProviderId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Result of a redirect delivered by the browser. */
sealed interface CallbackOutcome {
    val providerId: ProviderId

    data class Completed(override val providerId: ProviderId, val status: OAuthStatus) : CallbackOutcome

    /** [kind] is [ErrorKind.Cancelled] when the user denied access. */
    data class Failed(override val providerId: ProviderId, val kind: ErrorKind) : CallbackOutcome
}

/**
 * The provider whose redirect URI [uri] is: same URI up to the query, nothing else. Null for any
 * other URI (it is ignored). The full validation (state, code, error, issuer) happens in the
 * engine. A private-use redirect registered as `scheme:/path` comes back from DeviantArt as
 * `scheme://path` (verified 2026-12-12); both spellings are the same URI.
 */
fun callbackProvider(uri: String, redirects: Map<ProviderId, String>): ProviderId? {
    val base = uri.substringBefore('?')
    if (base.contains('#')) return null
    return redirects.entries.firstOrNull { (_, redirect) ->
        redirect.isNotEmpty() && (redirect == base || doubleSlashSpelling(redirect) == base)
    }?.key
}

/** `scheme://path` for a redirect registered as `scheme:/path`; null for any other form. */
private fun doubleSlashSpelling(redirect: String): String? {
    val i = redirect.indexOf(":/")
    if (i <= 0 || redirect.startsWith(":/", i + 1)) return null
    return redirect.substring(0, i) + "://" + redirect.substring(i + 2)
}

/**
 * Hands redirects from the redirect activity to the engine, off the activity's lifecycle, and
 * publishes the outcome. [busy] is true from [deliver] until the outcome is published, so a screen
 * resuming meanwhile does not take the returning user for one who closed the browser.
 */
class AuthorizationCallbacks(
    private val scope: CoroutineScope,
    private val repository: ProviderAccountRepository,
    private val redirects: Map<ProviderId, String>,
) {
    private val inFlight = MutableStateFlow(0)

    /** A delivered redirect is still being completed. */
    val busy: Boolean get() = inFlight.value > 0

    private val outcomesFlow = MutableSharedFlow<CallbackOutcome>(extraBufferCapacity = 8)
    val outcomes: SharedFlow<CallbackOutcome> = outcomesFlow.asSharedFlow()

    /** Called on the main thread by the redirect activity. False when [uri] is not a redirect. */
    fun deliver(uri: String): Boolean {
        val providerId = callbackProvider(uri, redirects) ?: return false
        inFlight.update { it + 1 }
        scope.launch {
            try {
                outcomesFlow.emit(repository.complete(providerId, uri))
            } finally {
                inFlight.update { it - 1 }
            }
        }
        return true
    }
}
