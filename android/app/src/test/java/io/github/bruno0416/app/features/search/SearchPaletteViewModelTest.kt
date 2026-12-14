package io.github.bruno0416.app.features.search

import androidx.lifecycle.SavedStateHandle
import io.github.bruno0416.app.core.model.PaletteMatch
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.features.search.domain.QUICK_COLOUR_ANCHORS
import io.github.bruno0416.app.features.search.domain.SearchDraftStore
import io.github.bruno0416.app.features.search.presentation.state.SearchViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Palette search in the Search ViewModel (v0.3.0). */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchPaletteViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = FakeSearchRepository(caps = refinementCaps(), historyEnabled = false)
    private val history = FakeHistory()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(initial: SearchQuery? = null, store: SearchDraftStore = SearchDraftStore()) =
        SearchViewModel(repository, history, SavedStateHandle(), initial, CoroutineScope(dispatcher), store)

    @Test fun `an indexed provider offers the fixed quick colours and accepts any colour`() = runTest {
        val vm = viewModel()
        assertEquals(QUICK_COLOUR_ANCHORS, vm.state.value.quickColours)
        assertTrue(repository.nearestCalls.isEmpty())
        assertEquals(0x123456, vm.colourResolver(0x123456))
        vm.applyColour(0x123456)
        assertEquals(0x123456, vm.submit()?.color)
    }

    @Test fun `swatches build a palette, removing back to one colour makes a colour search`() {
        val vm = viewModel()
        vm.toggleColour(Red)
        assertEquals(Red, vm.state.value.draft.requestedColor)
        vm.toggleColour(Blue)
        assertEquals(listOf(Red, Blue), vm.state.value.draft.palette)
        assertNull(vm.state.value.draft.requestedColor)
        vm.setPaletteMatch(PaletteMatch.All)

        val query = vm.submit()
        assertEquals(listOf(Red, Blue), query?.palette)
        assertEquals(PaletteMatch.All, query?.paletteMatch)
        assertNull(query?.color)

        vm.removeColour(Blue)
        assertTrue(vm.state.value.draft.palette.isEmpty())
        assertEquals(Red, vm.state.value.draft.requestedColor)
        vm.toggleColour(Red)
        assertFalse(vm.state.value.draft.hasColour)
    }

    @Test fun `the wheel adds at most five colours`() {
        val vm = viewModel()
        listOf(1, 2, 3, 4, 5, 6).forEach(vm::addColour)
        assertEquals(listOf(1, 2, 3, 4, 5), vm.state.value.draft.palette)
    }

    @Test fun `clearing the colour clears the palette and its mode`() {
        val vm = viewModel()
        vm.applyColours(listOf(Red, Blue))
        vm.setPaletteMatch(PaletteMatch.All)
        vm.clearColour()
        val d = vm.state.value.draft
        assertTrue(d.selectedColours.isEmpty())
        assertEquals(PaletteMatch.Any, d.paletteMatch)
    }

    @Test fun `a saved palette applies one colour as a colour and several as a palette`() {
        val vm = viewModel()
        vm.applyColours(listOf(Red))
        assertEquals(Red, vm.state.value.draft.requestedColor)
        vm.applyColours(listOf(Red, Blue, Red))
        assertEquals(listOf(Red, Blue), vm.state.value.draft.palette)
    }

    @Test fun `without palette search only the first colour of a saved palette is used`() {
        repository.caps = fullCaps()
        val vm = viewModel()
        vm.applyColours(listOf(0x123456, Red))
        assertTrue(vm.state.value.draft.palette.isEmpty())
        assertEquals(0x123456, vm.state.value.draft.requestedColor)
        // Native colour: the query uses the nearest provider colour.
        assertEquals(Blue, vm.state.value.draft.providerColor)
    }

    @Test fun `switching provider and back restores that provider's draft`() {
        val store = SearchDraftStore()
        val alpha = viewModel(store = store)
        repository.providerId = "alpha-coders"
        alpha.load()
        alpha.applyColours(listOf(Red, Blue))

        repository.providerId = "wallhaven"
        repository.caps = fullCaps()
        val wallhaven = viewModel(store = store)
        assertTrue(wallhaven.state.value.draft.palette.isEmpty())

        repository.providerId = "alpha-coders"
        repository.caps = refinementCaps()
        val back = viewModel(store = store)
        assertEquals(listOf(Red, Blue), back.state.value.draft.palette)
    }
}
