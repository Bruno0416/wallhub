package io.github.bruno0416.app.features.explore

import androidx.lifecycle.SavedStateHandle
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.core.model.ProviderSession
import io.github.bruno0416.app.core.model.Resolution
import io.github.bruno0416.app.core.model.ScreenSpec
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.query.QueryDefaults
import io.github.bruno0416.app.features.explore.presentation.state.ExploreEffect
import io.github.bruno0416.app.features.explore.presentation.state.PagingStatus
import io.github.bruno0416.app.features.explore.presentation.viewmodel.ExploreViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExploreProviderFlowTest {
    private val dispatcher = StandardTestDispatcher()
    private val closeScope = TestScope(dispatcher)
    private val repository = FakeExploreRepository()
    private val screen = ScreenSpec(1080, 2400)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()) =
        ExploreViewModel(repository, closeScope, saved, clock = { 1_000L }, seedGenerator = { "seed0001" })

    private val other = testProvider("alphacoders")

    // Active provider --------------------------------------------------------------------------

    @Test
    fun switchingProviderSavesTheLeavingSessionAndOpensTheNewFeed() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a", "b", "c")) }
        val vm = viewModel()
        advanceUntilIdle()
        vm.onFirstVisibleIndex(1)

        repository.switchTo(other)
        advanceUntilIdle()

        val saved = repository.savedSessions.single()
        assertEquals("wallhaven", saved.providerId)
        assertEquals("b", saved.anchorExternalId)
        assertEquals(1_000L, saved.updatedAt)
        assertEquals(listOf("wallhaven", "alphacoders"), repository.openedFor)
        assertEquals("alphacoders", vm.state.value.provider?.descriptor?.id)
        assertEquals(listOf(1L), repository.closed)
    }

    @Test
    fun theNewProviderListNeverContainsTheOldItems() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, if (it.feedId == 1L) listOf("a") else listOf("x")) }
        val vm = viewModel()
        advanceUntilIdle()
        repository.switchTo(other)
        advanceUntilIdle()
        assertEquals(listOf("x"), vm.state.value.items.map { it.key.externalId })
    }

    @Test
    fun aStoredSessionIsRestoredInsteadOfTheDefaultQuery() = runTest(dispatcher) {
        val savedQuery = SearchQuery(text = "forest", sort = SortKey.Relevance)
        repository.sessions["alphacoders"] = ProviderSession("alphacoders", savedQuery, null, 5L)
        val vm = viewModel()
        advanceUntilIdle()
        repository.switchTo(other)
        advanceUntilIdle()
        assertEquals(savedQuery, vm.state.value.query)
        assertEquals(savedQuery, repository.opened.last())
    }

    @Test
    fun withoutASessionTheDefaultQueryOfTheProviderIsUsed() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        repository.switchTo(other)
        advanceUntilIdle()
        assertEquals(testCapabilities().defaultCategories, vm.state.value.query.categories)
        assertEquals("", vm.state.value.query.text)
    }

    @Test
    fun theAnchorOfARestoredSessionIsReachedByPagingAndScrolledTo() = runTest(dispatcher) {
        repository.sessions["alphacoders"] = ProviderSession("alphacoders", SearchQuery(), anchorExternalId = "c", updatedAt = 1L)
        val vm = viewModel()
        advanceUntilIdle()
        var calls = 0
        repository.onNextPage = {
            when (calls++) {
                0 -> testPage(it.generation, listOf("a"))
                1 -> testPage(it.generation, listOf("b"), page = 2)
                else -> testPage(it.generation, listOf("c", "d"), page = 3)
            }
        }
        val effects = mutableListOf<ExploreEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.effects.toList(effects) }

        repository.switchTo(other)
        advanceUntilIdle()

        assertEquals(listOf("a", "b", "c", "d"), vm.state.value.items.map { it.key.externalId })
        assertTrue(ExploreEffect.ScrollToItem(index = 2) in effects)
        assertEquals(PagingStatus.Idle, vm.state.value.paging)
    }

    @Test
    fun aSavedQueryOfAnotherProviderIsNotRestoredAfterProcessDeath() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val first = viewModel(saved)
        advanceUntilIdle()
        first.selectSort(SortKey.Toplist)
        advanceUntilIdle()

        repository.provider = other
        val reborn = viewModel(saved)
        advanceUntilIdle()
        assertEquals(SortKey.DateAdded, reborn.state.value.query.sort)
    }

    // Required key -----------------------------------------------------------------------------

    @Test
    fun aProviderThatNeedsAKeyShowsSetupAndSendsNoRequest() = runTest(dispatcher) {
        repository.provider = testProvider(auth = AuthMode.RequiredApiKey, hasCredential = false)
        val vm = viewModel()
        advanceUntilIdle()
        assertTrue(vm.state.value.needsApiKey)
        assertEquals(PagingStatus.Idle, vm.state.value.paging)
        assertTrue(repository.opened.isEmpty())
        vm.loadMore()
        advanceUntilIdle()
        assertTrue(repository.opened.isEmpty())
    }

    @Test
    fun theFeedLoadsOnceTheKeyIsSetUp() = runTest(dispatcher) {
        repository.provider = testProvider(auth = AuthMode.RequiredApiKey, hasCredential = false)
        repository.onNextPage = { testPage(it.generation, listOf("a")) }
        val vm = viewModel()
        advanceUntilIdle()

        repository.provider = testProvider(auth = AuthMode.RequiredApiKey, hasCredential = true)
        vm.refreshLocalState()
        advanceUntilIdle()

        assertFalse(vm.state.value.needsApiKey)
        assertEquals(listOf("a"), vm.state.value.items.map { it.key.externalId })
    }

    @Test
    fun aRejectedKeyRetriesOnResumeOnceItIsFixed() = runTest(dispatcher) {
        var failing = true
        repository.onNextPage = {
            if (failing) throw bridgeError(ErrorKind.InvalidApiKey)
            testPage(it.generation, listOf("a"))
        }
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(PagingStatus.Error(ErrorKind.InvalidApiKey, null, initial = true), vm.state.value.paging)

        failing = false
        vm.refreshLocalState()
        advanceUntilIdle()
        assertEquals(1, vm.state.value.items.size)
    }

    // Default orientation ----------------------------------------------------------------------

    @Test
    fun theOrientationPreferenceShapesAFreshQuery() = runTest(dispatcher) {
        repository.defaults = QueryDefaults(DefaultOrientation.Landscape, screen)
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(OrientationFilter.Landscape, vm.state.value.query.orientation)
    }

    @Test
    fun fitScreenPreferenceBuildsTheFitQuery() = runTest(dispatcher) {
        repository.defaults = QueryDefaults(DefaultOrientation.FitScreen, screen)
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(screen, vm.state.value.query.fit?.screen)
    }

    @Test
    fun aChangedPreferenceDoesNotTouchARestoredSession() = runTest(dispatcher) {
        val restored = SearchQuery(orientation = OrientationFilter.Portrait, text = "city")
        repository.sessions["wallhaven"] = ProviderSession("wallhaven", restored, null, 1L)
        repository.defaults = QueryDefaults(DefaultOrientation.Landscape, screen)
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(restored, vm.state.value.query)

        // The next fresh query (reset) uses the new preference.
        vm.resetFilters()
        advanceUntilIdle()
        assertEquals(OrientationFilter.Landscape, vm.state.value.query.orientation)
    }

    // Quick filters ----------------------------------------------------------------------------

    @Test
    fun orientationChoiceReopensTheFeedAndTurnsTheMinimumSize() = runTest(dispatcher) {
        repository.defaults = QueryDefaults(DefaultOrientation.Portrait, screen)
        val vm = viewModel()
        advanceUntilIdle()
        vm.selectMinResolution(Resolution(1080, 1920))
        advanceUntilIdle()
        assertEquals(Resolution(1080, 1920), vm.state.value.query.minResolution)

        vm.selectOrientation(DefaultOrientation.Landscape)
        advanceUntilIdle()
        assertEquals(OrientationFilter.Landscape, vm.state.value.query.orientation)
        assertEquals(Resolution(1920, 1080), vm.state.value.query.minResolution)
        assertEquals(3, repository.opened.size)
    }

    @Test
    fun catalogChoiceAppliesToTheQuery() = runTest(dispatcher) {
        repository.provider = testProvider(caps = testCapabilities().copy(catalogs = Catalog.entries, defaultCatalog = Catalog.Mobile))
        val vm = viewModel()
        advanceUntilIdle()
        vm.selectCatalog(Catalog.Desktop)
        advanceUntilIdle()
        assertEquals(Catalog.Desktop, vm.state.value.query.catalog)
    }

    @Test
    fun aNativeColourIsResolvedToThePaletteBeforeItIsApplied() = runTest(dispatcher) {
        repository.provider = testProvider(
            caps = testCapabilities().copy(colorFilter = FilterSupport.Native, colorPalette = listOf(0x0099CC)),
        )
        repository.nearest = { 0x0099CC }
        val vm = viewModel()
        advanceUntilIdle()
        vm.selectColour(0x0088BB)
        advanceUntilIdle()
        assertEquals(0x0099CC, vm.state.value.query.color)
        vm.selectColour(null)
        advanceUntilIdle()
        assertNull(vm.state.value.query.color)
    }

    @Test
    fun aRefiningColourIsAppliedAsPicked() = runTest(dispatcher) {
        repository.provider = testProvider(caps = testCapabilities().copy(colorFilter = FilterSupport.LocalRefinement))
        val vm = viewModel()
        advanceUntilIdle()
        vm.selectColour(0x123456)
        advanceUntilIdle()
        assertEquals(0x123456, vm.state.value.query.color)
    }

    // Feed states ------------------------------------------------------------------------------

    @Test
    fun pageCapIsNotTheEndOfTheResults() = runTest(dispatcher) {
        repository.onNextPage = { testPage(it.generation, listOf("a"), endReached = true, pageCapReached = true) }
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(PagingStatus.PageCapReached, vm.state.value.paging)
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(1, vm.state.value.items.size)
    }

    @Test
    fun singleBatchRandomDoesNotLoadMoreAndShufflesWithANewSeed() = runTest(dispatcher) {
        repository.provider = testProvider(
            caps = testCapabilities().copy(sorts = listOf(SortKey.DateAdded, SortKey.Random), randomSingleBatch = true, seededRandom = true),
        )
        repository.onNextPage = { testPage(it.generation, listOf("a", "b"), endReached = false) }
        val vm = viewModel()
        advanceUntilIdle()
        assertFalse(vm.state.value.isSingleBatchRandom)
        assertEquals(PagingStatus.Idle, vm.state.value.paging)

        vm.selectSort(SortKey.Random)
        advanceUntilIdle()
        assertTrue(vm.state.value.isSingleBatchRandom)
        assertEquals(PagingStatus.EndReached, vm.state.value.paging)
        val opensBefore = repository.opened.size
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(opensBefore, repository.opened.size)

        vm.shuffle()
        advanceUntilIdle()
        assertEquals("seed0001", repository.opened.last().seed)
        assertEquals(SortKey.Random, repository.opened.last().sort)
        assertEquals(opensBefore + 1, repository.opened.size)
        assertNotNull(vm.state.value.items.firstOrNull())
    }

    @Test
    fun aNonSeededProviderShufflesByReopeningWithoutASeed() = runTest(dispatcher) {
        repository.provider = testProvider(
            caps = testCapabilities().copy(sorts = listOf(SortKey.DateAdded, SortKey.Random), randomSingleBatch = true, seededRandom = false),
        )
        val vm = viewModel()
        advanceUntilIdle()
        vm.selectSort(SortKey.Random)
        advanceUntilIdle()
        val before = repository.opened.size
        vm.shuffle()
        advanceUntilIdle()
        assertEquals(before + 1, repository.opened.size)
        assertNull(repository.opened.last().seed)
        assertNotEquals(0, repository.opened.size)
    }
}
