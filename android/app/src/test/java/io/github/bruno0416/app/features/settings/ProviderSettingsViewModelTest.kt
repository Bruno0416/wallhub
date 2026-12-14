package io.github.bruno0416.app.features.settings

import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.QuotaPolicy
import io.github.bruno0416.app.core.model.QuotaStatus
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.features.library.LibraryMainDispatcherRule
import io.github.bruno0416.app.features.settings.presentation.state.ApiKeyStage
import io.github.bruno0416.app.features.settings.presentation.state.DraftKey
import io.github.bruno0416.app.features.settings.presentation.state.ProviderSettingsViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProviderSettingsViewModelTest {
    @get:Rule val dispatcher = LibraryMainDispatcherRule()

    private val secret = "super-secret-key-1234"

    private fun viewModel(repo: FakeProviderSettingsRepository) = ProviderSettingsViewModel("wallhaven", repo)

    private fun ProviderSettingsViewModel.enter(text: String) {
        startEditing()
        updateDraft(text)
    }

    private fun requiredRepo(hasKey: Boolean = false) =
        FakeProviderSettingsRepository(hasKey, AuthMode.RequiredApiKey, QuotaPolicy(perMinute = 30, perDay = 500))

    private fun quota(day: Int = 400, minute: Int = 25) = QuotaStatus(
        providerId = "wallhaven", minuteLimit = 30, minuteRemaining = minute, dayLimit = 500, dayRemaining = day,
        maxPage = 10, tier = "personal", observedAt = 1L,
    )

    @Test
    fun aRequiredKeyProviderIsCapabilityDrivenAndStartsWithoutAKey() = runTest {
        val state = viewModel(requiredRepo()).state.value
        assertTrue(state.keyRequired)
        assertTrue(state.acceptsKey)
        assertEquals(ApiKeyStage.NoKey, state.stage)
        assertEquals("https://example.test/key", state.provider!!.descriptor.keyHelpUrl)
        assertEquals("Credit the artists.", state.provider!!.descriptor.contentNotice)
    }

    @Test
    fun anOptionalKeyProviderIsNotRequired() = runTest {
        val state = viewModel(FakeProviderSettingsRepository()).state.value
        assertFalse(state.keyRequired)
        assertTrue(state.acceptsKey)
    }

    @Test
    fun aProviderWithoutAuthHasNoKeyPanel() = runTest {
        val state = viewModel(FakeProviderSettingsRepository(auth = AuthMode.None)).state.value
        assertFalse(state.acceptsKey)
        assertNull(state.quota)
    }

    @Test
    fun knownQuotaLoadsWithoutANetworkRefresh() = runTest {
        val repo = requiredRepo(hasKey = true).apply { knownQuota = quota() }
        val state = viewModel(repo).state.value
        assertEquals(400, state.quota!!.dayRemaining)
        assertEquals(0, repo.refreshCalls)
    }

    @Test
    fun checkUsageRefreshesTheQuotaOnceAndOnlyWithAKey() = runTest {
        val noKey = requiredRepo(hasKey = false)
        viewModel(noKey).refreshQuota()
        assertEquals(0, noKey.refreshCalls)

        val repo = requiredRepo(hasKey = true).apply { refreshedQuota = quota(day = 7) }
        val vm = viewModel(repo)
        vm.refreshQuota()
        assertEquals(1, repo.refreshCalls)
        assertEquals(7, vm.state.value.quota!!.dayRemaining)
        assertFalse(vm.state.value.quotaChecking)
    }

    @Test
    fun aRejectedKeyOnCheckUsageIsReportedAndKeepsTheLastQuota() = runTest {
        val repo = requiredRepo(hasKey = true).apply { knownQuota = quota(); refreshFailure = ErrorKind.InvalidApiKey }
        val vm = viewModel(repo)
        vm.refreshQuota()
        assertEquals(ErrorKind.InvalidApiKey, vm.state.value.quotaError)
        assertEquals(400, vm.state.value.quota!!.dayRemaining)
        assertFalse(vm.state.value.quotaChecking)
    }

    @Test
    fun savingARequiredKeyValidatesThenPicksUpTheObservedQuota() = runTest {
        val repo = requiredRepo().apply { knownQuota = quota() }
        val vm = viewModel(repo)
        vm.enter(secret)
        vm.submit()
        assertEquals(listOf(secret), repo.validated)
        assertEquals(ApiKeyStage.Valid, vm.state.value.stage)
        assertEquals(25, vm.state.value.quota!!.minuteRemaining)
        assertFalse(vm.state.value.toString().contains(secret))
    }

    @Test
    fun removingTheKeyClearsTheQuota() = runTest {
        val repo = requiredRepo(hasKey = true).apply { knownQuota = quota() }
        val vm = viewModel(repo)
        vm.askRemove()
        vm.confirmRemove()
        assertEquals(ApiKeyStage.NoKey, vm.state.value.stage)
        assertNull(vm.state.value.quota)
    }

    @Test
    fun withoutAKeyTheStateIsNoKeyAndMatureIsLocked() = runTest {
        val vm = viewModel(FakeProviderSettingsRepository(hasKey = false))
        val state = vm.state.value
        assertEquals(ApiKeyStage.NoKey, state.stage)
        assertFalse(state.ratingEnabled(ContentRating.Restricted))
        assertTrue(state.ratingEnabled(ContentRating.Sketchy))
        assertFalse("Safe is always on", state.ratingEnabled(ContentRating.Safe))
    }

    @Test
    fun aStoredKeyStartsAsValidAndUnlocksMature() = runTest {
        val vm = viewModel(FakeProviderSettingsRepository(hasKey = true))
        assertEquals(ApiKeyStage.Valid, vm.state.value.stage)
        assertTrue(vm.state.value.ratingEnabled(ContentRating.Restricted))
    }

    @Test
    fun aValidKeyIsCheckedThenSavedAndTheDraftIsCleared() = runTest {
        val repo = FakeProviderSettingsRepository()
        val vm = viewModel(repo)
        vm.enter("  $secret ")
        assertEquals(ApiKeyStage.Entering, vm.state.value.stage)
        vm.submit()
        assertEquals(ApiKeyStage.Valid, vm.state.value.stage)
        assertEquals(listOf(secret), repo.validated)
        assertEquals(secret, repo.stored)
        assertEquals("", vm.state.value.draft.value)
        assertTrue(vm.state.value.hasKey)
    }

    @Test
    fun anInvalidKeyIsNotStored() = runTest {
        val repo = FakeProviderSettingsRepository().apply { validation = { false } }
        val vm = viewModel(repo)
        vm.enter(secret); vm.submit()
        assertEquals(ApiKeyStage.Invalid, vm.state.value.stage)
        assertNull(repo.stored)
        assertEquals(0, repo.saveCalls)
        vm.updateDraft("another")
        assertEquals("typing leaves the error state", ApiKeyStage.Entering, vm.state.value.stage)
    }

    @Test
    fun aConnectionProblemIsDistinctFromAnInvalidKey() = runTest {
        val repo = FakeProviderSettingsRepository().apply { failure = ErrorKind.Offline }
        val vm = viewModel(repo)
        vm.enter(secret); vm.submit()
        assertEquals(ApiKeyStage.ConnectionError, vm.state.value.stage)
        assertEquals(ErrorKind.Offline, vm.state.value.failure)
        assertNull(repo.stored)

        repo.failure = null
        vm.submit()
        assertEquals(ApiKeyStage.Valid, vm.state.value.stage)
    }

    @Test
    fun theProviderRejectingTheKeyAsAnErrorIsInvalid() = runTest {
        val repo = FakeProviderSettingsRepository().apply { failure = ErrorKind.InvalidApiKey }
        val vm = viewModel(repo)
        vm.enter(secret); vm.submit()
        assertEquals(ApiKeyStage.Invalid, vm.state.value.stage)
    }

    @Test
    fun cancellingDuringValidationStopsItAndReturnsToTheFieldOrRest() = runTest {
        val gate = CompletableDeferred<Boolean>()
        val repo = object : io.github.bruno0416.app.features.settings.domain.ProviderSettingsRepository by FakeProviderSettingsRepository() {
            var saved = false
            override suspend fun validateKey(providerId: String, secret: String): Boolean = gate.await()
            override suspend fun saveKey(providerId: String, secret: String) {
                saved = true
            }
        }
        val vm = ProviderSettingsViewModel("wallhaven", repo)
        vm.enter(secret); vm.submit()
        assertEquals(ApiKeyStage.Validating, vm.state.value.stage)
        vm.cancelEditing()
        gate.complete(true)
        assertEquals(ApiKeyStage.NoKey, vm.state.value.stage)
        assertFalse("a cancelled check must not store the key", repo.saved)
    }

    @Test
    fun removingAskForConfirmationThenDeletesTheKeyAndSwitchesMatureOff() = runTest {
        val repo = FakeProviderSettingsRepository(hasKey = true)
        repo.settings = repo.settings.copy(enabledRatings = listOf(ContentRating.Safe, ContentRating.Restricted))
        val vm = viewModel(repo)
        vm.askRemove()
        assertEquals(ApiKeyStage.ConfirmRemove, vm.state.value.stage)
        assertEquals("nothing is removed before confirming", "stored-secret", repo.stored)
        vm.cancelRemove()
        assertEquals(ApiKeyStage.Valid, vm.state.value.stage)

        vm.askRemove(); vm.confirmRemove()
        assertEquals(ApiKeyStage.NoKey, vm.state.value.stage)
        assertNull(repo.stored)
        assertFalse(ContentRating.Restricted in repo.settings.enabledRatings)
        assertTrue(ContentRating.Safe in repo.settings.enabledRatings)
    }

    @Test
    fun ratingsToggleAndPersistButMatureNeedsAKey() = runTest {
        val repo = FakeProviderSettingsRepository(hasKey = false)
        val vm = viewModel(repo)
        vm.toggleRating(ContentRating.Sketchy)
        assertTrue(ContentRating.Sketchy in repo.settings.enabledRatings)
        vm.toggleRating(ContentRating.Restricted)
        assertFalse(ContentRating.Restricted in repo.settings.enabledRatings)
        vm.toggleRating(ContentRating.Safe)
        assertTrue(ContentRating.Safe in repo.settings.enabledRatings)
        vm.toggleRating(ContentRating.Sketchy)
        assertFalse(ContentRating.Sketchy in repo.settings.enabledRatings)
    }

    @Test
    fun theSecretNeverAppearsInStateOrDraftToString() = runTest {
        val repo = FakeProviderSettingsRepository()
        val vm = viewModel(repo)
        vm.enter(secret)
        assertFalse(vm.state.value.toString().contains(secret))
        assertFalse(DraftKey(secret).toString().contains(secret))
        vm.submit()
        assertFalse(vm.state.value.toString().contains(secret))
        vm.enter(secret)
        vm.cancelEditing()
        assertFalse(vm.state.value.toString().contains(secret))
        assertEquals("", vm.state.value.draft.value)
    }
}
