package io.github.bruno0416.app.features.settings.presentation.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.ProviderSettings
import io.github.bruno0416.app.core.model.QuotaStatus
import io.github.bruno0416.app.core.platform.PlatformException
import io.github.bruno0416.app.features.settings.domain.ProviderReadiness
import io.github.bruno0416.app.features.settings.domain.ProviderSettingsRepository
import io.github.bruno0416.app.features.settings.domain.readiness
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A key being typed. Its text never appears in `toString`, logs or crash reports. */
class DraftKey(val value: String = "") {
    override fun toString(): String = "DraftKey(redacted)"
    override fun equals(other: Any?): Boolean = other is DraftKey && other.value == value
    override fun hashCode(): Int = value.hashCode()
}

/** The seven states of the API key panel. */
enum class ApiKeyStage { NoKey, Entering, Validating, Valid, Invalid, ConnectionError, ConfirmRemove }

data class ProviderSettingsUiState(
    val loading: Boolean = true,
    val provider: ProviderInfo? = null,
    val settings: ProviderSettings? = null,
    val hasKey: Boolean = false,
    val stage: ApiKeyStage = ApiKeyStage.NoKey,
    val draft: DraftKey = DraftKey(),
    /** Why the last check or save failed (only meaningful for [ApiKeyStage.ConnectionError]). */
    val failure: ErrorKind? = null,
    val loadError: ErrorKind? = null,
    /** A rating change could not be saved. */
    val ratingError: Boolean = false,
    /** Last known request budget; null when unknown or not tracked. */
    val quota: QuotaStatus? = null,
    val quotaChecking: Boolean = false,
    /** Why the last "Check usage" failed; [ErrorKind.InvalidApiKey] means the key is rejected. */
    val quotaError: ErrorKind? = null,
    /** Only the account sign-in exists (content not offered in this build). */
    val accountOnly: Boolean = false,
) {
    /** The provider cannot be browsed without the user's own key. */
    val keyRequired: Boolean get() = provider?.descriptor?.auth == AuthMode.RequiredApiKey

    /** Status of the provider with the key as it is now (follows saves and removals). */
    val readiness: ProviderReadiness? get() = provider?.copy(hasCredential = hasKey)?.readiness()

    /** The provider takes a key at all (optional or required); an account provider takes none. */
    val acceptsKey: Boolean
        get() = provider?.descriptor?.auth.let { it != null && it != AuthMode.None && it != AuthMode.OAuthAccount }

    /** The provider needs a connected account (the account section replaces the key panel). */
    val usesAccount: Boolean get() = provider?.descriptor?.auth == AuthMode.OAuthAccount

    /** Whether a rating can be switched on or off now. Safe is always on. */
    fun ratingEnabled(rating: ContentRating): Boolean {
        val capability = provider?.descriptor?.capabilities?.ratings?.firstOrNull { it.rating == rating } ?: return false
        if (rating == ContentRating.Safe) return false
        return !capability.requiresAuth || hasKey
    }
}

class ProviderSettingsViewModel(
    private val providerId: ProviderId,
    private val repository: ProviderSettingsRepository,
) : ViewModel() {
    private val mutable = MutableStateFlow(ProviderSettingsUiState())
    val state: StateFlow<ProviderSettingsUiState> = mutable.asStateFlow()

    private var validation: Job? = null

    init {
        load()
    }

    fun load() {
        mutable.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            try {
                val info = repository.providers().firstOrNull { it.descriptor.id == providerId }
                if (info == null) {
                    val account = repository.accountOnlyProviders().firstOrNull { it.id == providerId }
                        ?: throw BridgeException(ErrorKind.NotFound)
                    mutable.update {
                        it.copy(loading = false, provider = ProviderInfo(account, hasCredential = false), accountOnly = true)
                    }
                    return@launch
                }
                val settings = repository.settings(providerId)
                val quota = if (info.descriptor.auth == AuthMode.None || info.descriptor.auth == AuthMode.OAuthAccount) null else knownQuota()
                mutable.update {
                    it.copy(
                        loading = false,
                        provider = info,
                        settings = settings,
                        hasKey = info.hasCredential,
                        quota = quota,
                        stage = if (info.hasCredential) ApiKeyStage.Valid else ApiKeyStage.NoKey,
                    )
                }
            } catch (e: BridgeException) {
                mutable.update { it.copy(loading = false, loadError = e.kind) }
            }
        }
    }

    fun startEditing() = mutable.update { it.copy(stage = ApiKeyStage.Entering, draft = DraftKey(), failure = null) }

    fun updateDraft(text: String) = mutable.update {
        val stage = if (it.stage == ApiKeyStage.Invalid || it.stage == ApiKeyStage.ConnectionError) ApiKeyStage.Entering else it.stage
        it.copy(draft = DraftKey(text), stage = stage, failure = null)
    }

    /** Leaves the field (or cancels a running check) and returns to the stored state. */
    fun cancelEditing() {
        validation?.cancel()
        validation = null
        mutable.update { it.copy(stage = restingStage(it), draft = DraftKey(), failure = null) }
    }

    /** Checks the typed key with the provider and, when it works, stores it. */
    fun submit() {
        val secret = mutable.value.draft.value.trim()
        if (secret.isEmpty() || mutable.value.stage == ApiKeyStage.Validating) return
        mutable.update { it.copy(stage = ApiKeyStage.Validating, failure = null) }
        validation = viewModelScope.launch {
            try {
                if (repository.validateKey(providerId, secret)) {
                    repository.saveKey(providerId, secret)
                    val quota = knownQuota()
                    mutable.update {
                        it.copy(stage = ApiKeyStage.Valid, hasKey = true, draft = DraftKey(), quota = quota ?: it.quota, quotaError = null)
                    }
                } else {
                    mutable.update { it.copy(stage = ApiKeyStage.Invalid) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeException) {
                mutable.update { failed(it, e.kind) }
            } catch (e: PlatformException) {
                mutable.update { failed(it, e.kind) }
            }
        }
    }

    /** Asks the provider for the budget. Costs one request, so it only runs when the user taps. */
    fun refreshQuota() {
        val current = mutable.value
        if (!current.hasKey || current.quotaChecking) return
        mutable.update { it.copy(quotaChecking = true, quotaError = null) }
        viewModelScope.launch {
            try {
                val quota = repository.refreshQuota(providerId)
                mutable.update { it.copy(quotaChecking = false, quota = quota ?: it.quota) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeException) {
                mutable.update { it.copy(quotaChecking = false, quotaError = e.kind) }
            }
        }
    }

    private suspend fun knownQuota(): QuotaStatus? = try {
        repository.quota(providerId)
    } catch (e: BridgeException) {
        null
    }

    fun askRemove() = mutable.update { if (it.hasKey) it.copy(stage = ApiKeyStage.ConfirmRemove) else it }

    fun cancelRemove() = mutable.update { it.copy(stage = restingStage(it)) }

    /** Removes the key and, because Mature needs a key, switches that rating off. */
    fun confirmRemove() {
        viewModelScope.launch {
            try {
                repository.removeKey(providerId)
                mutable.update { it.copy(stage = ApiKeyStage.NoKey, hasKey = false, draft = DraftKey(), quota = null, quotaError = null) }
                val current = mutable.value.settings
                val restricted = ContentRating.Restricted
                if (current != null && restricted in current.enabledRatings) {
                    saveRatings(current.copy(enabledRatings = current.enabledRatings - restricted))
                }
            } catch (e: BridgeException) {
                mutable.update { failed(it.copy(stage = ApiKeyStage.Valid), e.kind) }
            } catch (e: PlatformException) {
                mutable.update { failed(it.copy(stage = ApiKeyStage.Valid), e.kind) }
            }
        }
    }

    fun toggleRating(rating: ContentRating) {
        val current = mutable.value
        val settings = current.settings ?: return
        if (!current.ratingEnabled(rating)) return
        val next = if (rating in settings.enabledRatings) settings.enabledRatings - rating else settings.enabledRatings + rating
        viewModelScope.launch { saveRatings(settings.copy(enabledRatings = next)) }
    }

    fun dismissRatingError() = mutable.update { it.copy(ratingError = false) }

    private suspend fun saveRatings(next: ProviderSettings) {
        val previous = mutable.value.settings
        mutable.update { it.copy(settings = next, ratingError = false) }
        try {
            repository.saveSettings(next)
        } catch (e: BridgeException) {
            mutable.update { it.copy(settings = previous, ratingError = true) }
        }
    }

    private fun restingStage(state: ProviderSettingsUiState) =
        if (state.hasKey) ApiKeyStage.Valid else ApiKeyStage.NoKey

    private fun failed(state: ProviderSettingsUiState, kind: ErrorKind): ProviderSettingsUiState = when (kind) {
        ErrorKind.InvalidApiKey -> state.copy(stage = ApiKeyStage.Invalid)
        ErrorKind.Cancelled -> state.copy(stage = ApiKeyStage.Entering)
        else -> state.copy(stage = ApiKeyStage.ConnectionError, failure = kind)
    }
}
