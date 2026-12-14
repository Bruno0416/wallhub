package io.github.bruno0416.app.features.settings

import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.DuplicatePolicy
import io.github.bruno0416.app.core.model.Preferences
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.GridDensity
import io.github.bruno0416.app.core.model.ThemePreference
import io.github.bruno0416.app.features.library.FakePreferences
import io.github.bruno0416.app.features.library.LibraryMainDispatcherRule
import io.github.bruno0416.app.features.settings.presentation.state.SettingsEvent
import io.github.bruno0416.app.features.settings.presentation.state.SettingsSheet
import io.github.bruno0416.app.features.settings.presentation.state.SettingsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {
    @get:Rule val dispatcher = LibraryMainDispatcherRule()

    private val prefs = FakePreferences()
    private val storage = FakeStorageRepository(bytes = 2_048, history = 3)

    private fun viewModel(sdk: Int = 34) =
        SettingsViewModel(prefs, FakeProviderSettingsRepository(), storage, sdk)

    @Test
    fun loadsProvidersCacheAndHistoryCount() = runTest {
        val state = viewModel().state.value
        assertEquals(listOf("wallhaven"), state.providers.map { it.descriptor.id })
        assertEquals(2_048L, state.cacheBytes)
        assertEquals(3, state.historyCount)
    }

    /** With the licence gate and account testing both off the engine lists no account-only provider. */
    @Test
    fun noSignInTestSectionWhenTheEngineOffersNoAccountOnlyProvider() = runTest {
        val state = viewModel().state.value
        assertTrue(state.accountTests.isEmpty())
        assertTrue(state.providers.none { it.descriptor.auth == AuthMode.OAuthAccount })
    }

    @Test
    fun accountOnlyProvidersAreListedAsSignInTestsWhenABuildEnablesThem() = runTest {
        val repo = FakeProviderSettingsRepository().apply {
            accountOnly = listOf(testProvider(id = "account-test", auth = AuthMode.OAuthAccount).descriptor)
        }
        val state = SettingsViewModel(prefs, repo, storage, 34).state.value
        assertEquals(listOf("account-test"), state.accountTests.map { it.id })
        assertEquals(listOf("wallhaven"), state.providers.map { it.descriptor.id })
    }

    @Test
    fun deviceColoursAreOfferedOnlyFromAndroid12() = runTest {
        assertFalse(viewModel(sdk = 30).state.value.deviceColorsAvailable)
        assertFalse(viewModel(sdk = 29).state.value.deviceColorsAvailable)
        assertTrue(viewModel(sdk = 31).state.value.deviceColorsAvailable)
    }

    @Test
    fun settersPersistThemeDeviceColoursLanguageGridSearchHistoryAndDuplicates() = runTest {
        val vm = viewModel()
        vm.setTheme(ThemePreference.Dark)
        vm.setDeviceColors(true)
        vm.setLocale("es")
        vm.setDensity(GridDensity.Large)
        vm.setSearchHistoryEnabled(false)
        vm.setDuplicatePolicy(DuplicatePolicy.KeepBoth)
        val p = vm.state.value.preferences
        assertEquals(ThemePreference.Dark, p.theme)
        assertTrue(p.dynamicColor)
        assertEquals("es", p.locale)
        assertEquals(GridDensity.Large, p.density)
        assertFalse(p.searchHistoryEnabled)
        assertEquals(DuplicatePolicy.KeepBoth, p.duplicatePolicy)
    }

    @Test
    fun selectingTheSystemLanguageStoresNull() = runTest {
        val vm = viewModel()
        vm.setLocale("en")
        vm.setLocale(null)
        assertEquals(null, vm.state.value.preferences.locale)
    }

    @Test
    fun clearingHistoryNeedsConfirmationThenResetsTheCount() = runTest {
        val vm = viewModel()
        vm.askClearHistory()
        assertTrue(vm.state.value.confirmClearHistory)
        assertEquals(0, storage.historyCleared)
        vm.confirmClearHistory()
        assertEquals(1, storage.historyCleared)
        assertEquals(0, vm.state.value.historyCount)
        assertFalse(vm.state.value.confirmClearHistory)
    }

    @Test
    fun aFailedSaveRaisesAnEventAndKeepsTheOldValue() = runTest {
        val vm = viewModel()
        prefs.failNext = ErrorKind.DatabaseFailure
        vm.setTheme(ThemePreference.Dark)
        assertEquals(ThemePreference.System, vm.state.value.preferences.theme)
        assertEquals(SettingsEvent.Failed(ErrorKind.DatabaseFailure), vm.events.first())
    }

    @Test
    fun defaultOrientationStartsPortraitAndPersistsEveryChoice() = runTest {
        val vm = viewModel()
        assertEquals(DefaultOrientation.Portrait, vm.state.value.preferences.defaultOrientation)
        DefaultOrientation.entries.forEach {
            vm.setDefaultOrientation(it)
            assertEquals(it, vm.state.value.preferences.defaultOrientation)
            assertEquals(it, prefs.preferences.value.defaultOrientation)
        }
    }

    @Test
    fun aFailedOrientationSaveKeepsThePreviousChoice() = runTest {
        val vm = viewModel()
        prefs.failNext = ErrorKind.DatabaseFailure
        vm.setDefaultOrientation(DefaultOrientation.Square)
        assertEquals(DefaultOrientation.Portrait, vm.state.value.preferences.defaultOrientation)
        assertEquals(SettingsEvent.Failed(ErrorKind.DatabaseFailure), vm.events.first())
    }

    @Test
    fun resettingTheSaveExplanationClearsTheFlag() = runTest {
        val explained = FakePreferences(Preferences(downloadExplained = true))
        val vm = SettingsViewModel(explained, FakeProviderSettingsRepository(), storage, 34)
        assertTrue(vm.state.value.preferences.downloadExplained)
        vm.resetDownloadExplanation()
        assertFalse(vm.state.value.preferences.downloadExplained)
    }

    @Test
    fun sheetsOpenAndClose() = runTest {
        val vm = viewModel()
        vm.openSheet(SettingsSheet.Theme)
        assertEquals(SettingsSheet.Theme, vm.state.value.sheet)
        vm.closeSheet()
        assertEquals(null, vm.state.value.sheet)
    }
}
