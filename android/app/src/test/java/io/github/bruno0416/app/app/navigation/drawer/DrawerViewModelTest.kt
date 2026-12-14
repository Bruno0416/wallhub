package io.github.bruno0416.app.app.navigation.drawer

import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.PaginationKind
import io.github.bruno0416.app.core.model.ProviderDescriptor
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.providers.ActiveProviderStore
import io.github.bruno0416.app.features.settings.domain.ProviderReadiness
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DrawerViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun caps() = Capabilities(
        textSearch = true, tagFilters = true, uploaderFilter = false, tagIdFilter = false, similar = false,
        fileTypes = emptyList(), categories = emptyList(), defaultCategories = emptyList(), ratings = emptyList(),
        sorts = listOf(SortKey.DateAdded), defaultSort = SortKey.DateAdded, sortOrder = false, timeRanges = emptyList(),
        seededRandom = false, minResolution = false, exactResolutions = false, ratios = false,
        orientation = FilterSupport.Unsupported, colorPalette = emptyList(), fitScreen = FilterSupport.Unsupported,
        pagination = PaginationKind.Page, pageSize = 24,
    )

    private fun info(id: String, name: String, auth: AuthMode, hasCredential: Boolean) = ProviderInfo(
        descriptor = ProviderDescriptor(id = id, displayName = name, websiteUrl = "https://example.org", auth = auth, capabilities = caps()),
        hasCredential = hasCredential,
    )

    private class FakeStore(private val all: List<ProviderInfo>, first: ProviderId) : ActiveProviderStore {
        private val mutableActive = MutableStateFlow<ProviderId?>(first)
        val selections = mutableListOf<ProviderId>()
        override val activeId: StateFlow<ProviderId?> = mutableActive
        override suspend fun providers(): List<ProviderInfo> = all
        override suspend fun active(): ProviderInfo = all.first { it.descriptor.id == mutableActive.value }
        override suspend fun select(id: ProviderId) {
            selections += id
            mutableActive.value = id
        }
    }

    private class FakeRepository : DrawerRepository {
        override suspend fun counts() = LibraryCounts(favourites = 3, collections = 2, downloads = 1)
    }

    private val wallhaven = info("wallhaven", "Wallhaven", AuthMode.OptionalApiKey, hasCredential = false)
    private val alpha = info("alpha_coders", "Alpha Coders", AuthMode.RequiredApiKey, hasCredential = false)

    @Test
    fun refreshListsEveryProviderWithTheActiveOne() = runTest(dispatcher) {
        val viewModel = DrawerViewModel(FakeRepository(), FakeStore(listOf(wallhaven, alpha), "wallhaven"))
        assertNull(viewModel.state.value.provider)

        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("wallhaven", "alpha_coders"), state.rows.map { it.descriptor.id })
        assertEquals("wallhaven", state.activeId)
        assertEquals(LibraryCounts(3, 2, 1), state.counts)
    }

    @Test
    fun providerRowsAreReadyBeforeTheDrawerFirstOpens() = runTest(dispatcher) {
        // Regression: rows used to load only after the open animation finished, so the section
        // was empty and then popped in. The start-up read fills them without any refresh call.
        val viewModel = DrawerViewModel(FakeRepository(), FakeStore(listOf(wallhaven, alpha), "wallhaven"))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("wallhaven", "alpha_coders"), state.rows.map { it.descriptor.id })
        assertEquals("wallhaven", state.activeId)
        assertEquals(LibraryCounts(3, 2, 1), state.counts)
    }

    @Test
    fun anUnchangedRefreshKeepsTheSameState() = runTest(dispatcher) {
        val viewModel = DrawerViewModel(FakeRepository(), FakeStore(listOf(wallhaven, alpha), "wallhaven"))
        advanceUntilIdle()
        val before = viewModel.state.value

        viewModel.refresh()
        advanceUntilIdle()

        // Equal values are dropped by StateFlow: opening the drawer does not rebuild the rows.
        assertEquals(before, viewModel.state.value)
    }

    @Test
    fun selectCallsTheStoreAndMovesTheSelection() = runTest(dispatcher) {
        val store = FakeStore(listOf(wallhaven, alpha), "wallhaven")
        val viewModel = DrawerViewModel(FakeRepository(), store)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.select("alpha_coders")
        advanceUntilIdle()

        assertEquals(listOf("alpha_coders"), store.selections)
        assertEquals("alpha_coders", viewModel.state.value.activeId)
    }

    @Test
    fun aRefreshInFlightDoesNotUndoANewerSelection() = runTest(dispatcher) {
        // Regression: the drawer refreshes as it opens; a tap on another provider while that read
        // was suspended used to flash the old selection back when the read resumed.
        val gate = CompletableDeferred<Unit>()
        var gated = false
        val store = object : ActiveProviderStore {
            private val mutableActive = MutableStateFlow<ProviderId?>("wallhaven")
            override val activeId: StateFlow<ProviderId?> = mutableActive
            override suspend fun providers(): List<ProviderInfo> = listOf(wallhaven, alpha)
            override suspend fun active(): ProviderInfo {
                val id = mutableActive.value
                if (gated) { gated = false; gate.await() }
                return listOf(wallhaven, alpha).first { it.descriptor.id == id }
            }
            override suspend fun select(id: ProviderId) { mutableActive.value = id }
        }
        val viewModel = DrawerViewModel(FakeRepository(), store)
        advanceUntilIdle()

        gated = true
        viewModel.refresh() // reads "wallhaven" as active, then waits
        runCurrent()
        val seen = mutableListOf<String?>()
        viewModel.select("alpha_coders")
        seen += viewModel.state.value.activeId
        runCurrent()
        gate.complete(Unit) // the stale read resumes
        runCurrent()
        seen += viewModel.state.value.activeId
        advanceUntilIdle()
        seen += viewModel.state.value.activeId

        assertEquals(listOf("alpha_coders", "alpha_coders", "alpha_coders"), seen)
    }

    @Test
    fun aProviderWithoutItsRequiredKeyIsStillSelectable() = runTest(dispatcher) {
        val store = FakeStore(listOf(wallhaven, alpha), "wallhaven")
        val viewModel = DrawerViewModel(FakeRepository(), store)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.select("alpha_coders")
        advanceUntilIdle()

        val selected = viewModel.state.value.provider!!
        val status = providerStatus(selected, selected = true)
        assertTrue(status.selected)
        assertTrue(status.needsSetup)
        assertEquals(ProviderReadiness.SetupNeeded, status.notice)
    }

    @Test
    fun statusFollowsAuthModeCredentialPreviewAndSelection() {
        val withKey = alpha.copy(hasCredential = true)
        assertEquals(ProviderStatus(false, ProviderReadiness.SetupNeeded), providerStatus(alpha, selected = false))
        assertEquals(ProviderStatus(true, ProviderReadiness.SetupNeeded), providerStatus(alpha, selected = true))
        assertEquals(ProviderStatus(false, ProviderReadiness.Ready), providerStatus(withKey, selected = false))
        assertNull(providerStatus(withKey, selected = true).notice)
        // An optional key never blocks or warns.
        val optional = providerStatus(wallhaven, selected = false)
        assertEquals(ProviderReadiness.KeyOptional, optional.readiness)
        assertNull(optional.notice)
        assertFalse(optional.needsSetup)
        // No key needed at all.
        assertNull(providerStatus(info("alpha-coders", "Alpha Coders", AuthMode.None, hasCredential = false), selected = true).notice)
    }

    @Test
    fun sixProvidersKeepRegistryOrder() = runTest(dispatcher) {
        val ids = listOf("wallhaven", "alpha-coders", "nasa-svs", "wallpapers-com", "artpexels", "nexwall")
        val all = ids.map { info(it, it, AuthMode.OptionalApiKey, hasCredential = false) }
        val viewModel = DrawerViewModel(FakeRepository(), FakeStore(all, "nasa-svs"))
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(ids, viewModel.state.value.rows.map { it.descriptor.id })
        assertEquals("nasa-svs", viewModel.state.value.activeId)
    }

    @Test
    fun rowsFallBackToTheActiveProviderBeforeTheListLoads() {
        val state = DrawerUiState(provider = wallhaven)
        assertEquals(listOf("wallhaven"), state.rows.map { it.descriptor.id })
        assertEquals("wallhaven", state.activeId)
    }
}
