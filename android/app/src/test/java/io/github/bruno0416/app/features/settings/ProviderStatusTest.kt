package io.github.bruno0416.app.features.settings

import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.DownloadAuthorization
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.RatingCapability
import io.github.bruno0416.app.features.library.LibraryMainDispatcherRule
import io.github.bruno0416.app.features.settings.domain.ProviderReadiness
import io.github.bruno0416.app.features.settings.domain.readiness
import io.github.bruno0416.app.features.settings.presentation.state.ProviderSettingsViewModel
import io.github.bruno0416.app.features.settings.presentation.widgets.KeyPurpose
import io.github.bruno0416.app.features.settings.presentation.widgets.MaskedKey
import io.github.bruno0416.app.features.settings.presentation.widgets.displayHost
import io.github.bruno0416.app.features.settings.presentation.widgets.icon
import io.github.bruno0416.app.features.settings.presentation.widgets.keyPurpose
import io.github.bruno0416.app.features.settings.presentation.widgets.keySourceUrl
import io.github.bruno0416.app.features.settings.presentation.widgets.labelRes
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test

class ProviderStatusTest {
    @get:Rule val dispatcher = LibraryMainDispatcherRule()

    private fun provider(
        auth: AuthMode,
        hasCredential: Boolean,
        ratings: List<RatingCapability> = testCapabilities().ratings,
        download: DownloadAuthorization = DownloadAuthorization.Authorized,
        keyHelpUrl: String? = "https://www.example.test/api-docs",
    ): ProviderInfo {
        val base = testProvider(hasCredential = hasCredential, auth = auth)
        return base.copy(
            descriptor = base.descriptor.copy(
                capabilities = base.descriptor.capabilities.copy(ratings = ratings, download = download),
                keyHelpUrl = keyHelpUrl,
            ),
        )
    }

    @Test
    fun readinessCoversEveryAuthModeAndCredentialCombination() {
        val expected = mapOf(
            (AuthMode.None to false) to ProviderReadiness.Ready,
            (AuthMode.None to true) to ProviderReadiness.Ready,
            (AuthMode.OptionalApiKey to false) to ProviderReadiness.KeyOptional,
            (AuthMode.OptionalApiKey to true) to ProviderReadiness.Ready,
            (AuthMode.RequiredApiKey to false) to ProviderReadiness.SetupNeeded,
            (AuthMode.RequiredApiKey to true) to ProviderReadiness.Ready,
            (AuthMode.OAuthAccount to false) to ProviderReadiness.SetupNeeded,
            (AuthMode.OAuthAccount to true) to ProviderReadiness.Ready,
        )
        assertEquals(AuthMode.entries.size * 2, expected.size)
        expected.forEach { (case, readiness) ->
            val (auth, key) = case
            assertEquals("$case", readiness, provider(auth, key).readiness())
        }
    }

    @Test
    fun readinessLabelsMatchTheApprovedCopy() {
        assertEquals(R.string.provider_status_ready, ProviderReadiness.Ready.labelRes())
        assertEquals(R.string.provider_status_key_optional, ProviderReadiness.KeyOptional.labelRes())
        assertEquals(R.string.provider_status_setup_needed, ProviderReadiness.SetupNeeded.labelRes())
    }

    @Test
    fun keyPurposeFollowsAuthModeAndCapabilities() {
        assertNull(provider(AuthMode.None, false).descriptor.keyPurpose())
        assertEquals(KeyPurpose.Required, provider(AuthMode.RequiredApiKey, false).descriptor.keyPurpose())
        assertEquals(KeyPurpose.UnlocksRatings, provider(AuthMode.OptionalApiKey, false).descriptor.keyPurpose())
        val noLockedRatings = listOf(RatingCapability(ContentRating.Safe, false))
        assertEquals(KeyPurpose.Optional, provider(AuthMode.OptionalApiKey, false, ratings = noLockedRatings).descriptor.keyPurpose())
    }

    @Test
    fun keySourceIsTheHelpPageOrTheWebsite() {
        val withHelp = provider(AuthMode.RequiredApiKey, false).descriptor
        assertEquals("https://www.example.test/api-docs", withHelp.keySourceUrl())
        assertEquals("example.test", displayHost(withHelp.keySourceUrl()))
        val withoutHelp = provider(AuthMode.RequiredApiKey, false, keyHelpUrl = null).descriptor
        assertEquals("https://wallhaven.cc/", withoutHelp.keySourceUrl())
        assertEquals("wallhaven.cc", displayHost(withoutHelp.keySourceUrl()))
        assertEquals("not a url", displayHost("not a url"))
    }

    @Test
    fun downloadAuthorizationRowCoversEveryState() {
        assertEquals(R.string.provider_download_authorized, DownloadAuthorization.Authorized.labelRes())
        assertEquals(R.string.provider_download_display_only, DownloadAuthorization.DisplayOnly.labelRes())
        assertEquals(R.string.provider_download_pending, DownloadAuthorization.PendingPermission.labelRes())
        assertSame(AppIcons.Download, DownloadAuthorization.Authorized.icon())
        assertSame(AppIcons.ViewOnly, DownloadAuthorization.DisplayOnly.icon())
        assertSame(AppIcons.Clock, DownloadAuthorization.PendingPermission.icon())
    }

    @Test
    fun theStoredKeyIsOnlyEverShownAsAFixedMask() = runTest {
        assertFalse(MaskedKey.any { it.isLetterOrDigit() })
        val secret = "abcd-secret-9876"
        val repo = FakeProviderSettingsRepository(auth = AuthMode.RequiredApiKey)
        val viewModel = ProviderSettingsViewModel("wallhaven", repo)
        viewModel.startEditing()
        viewModel.updateDraft(secret)
        viewModel.submit()
        val state = viewModel.state.value
        assertEquals(secret, repo.stored)
        assertEquals("", state.draft.value)
        assertFalse(state.toString().contains(secret))
        assertFalse(state.toString().contains("9876"))
    }

    @Test
    fun providerScreenReadinessFollowsSaveAndRemove() = runTest {
        val repo = FakeProviderSettingsRepository(auth = AuthMode.RequiredApiKey)
        val viewModel = ProviderSettingsViewModel("wallhaven", repo)
        assertEquals(ProviderReadiness.SetupNeeded, viewModel.state.value.readiness)
        viewModel.startEditing()
        viewModel.updateDraft("key")
        viewModel.submit()
        assertEquals(ProviderReadiness.Ready, viewModel.state.value.readiness)
        viewModel.askRemove()
        viewModel.confirmRemove()
        assertEquals(ProviderReadiness.SetupNeeded, viewModel.state.value.readiness)
    }
}
