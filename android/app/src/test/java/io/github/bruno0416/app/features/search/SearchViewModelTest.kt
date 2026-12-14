package io.github.bruno0416.app.features.search

import androidx.lifecycle.SavedStateHandle
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.FileType
import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TimeRange
import io.github.bruno0416.app.core.model.WallpaperCategory
import io.github.bruno0416.app.features.search.domain.ResolutionMode
import io.github.bruno0416.app.features.search.presentation.state.SearchLoad
import io.github.bruno0416.app.features.search.presentation.state.SearchViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = FakeSearchRepository()
    private val history = FakeHistory(listOf("mountains", "city night"))

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        saved: SavedStateHandle = SavedStateHandle(),
        initial: SearchQuery? = null,
    ) = SearchViewModel(repository, history, saved, initial, CoroutineScope(dispatcher))

    @Test fun `loads capabilities, recents and quick colours resolved to the palette`() {
        val vm = viewModel()
        val s = vm.state.value
        assertEquals(SearchLoad.Ready, s.load)
        assertEquals(listOf("mountains", "city night"), s.recents.map { it.text })
        assertEquals(6, s.quickColours.size)
        assertTrue(s.quickColours.all { it in Palette })
        assertEquals(listOf(WallpaperCategory.General), s.draft.categories)
        assertFalse(s.canSubmit)
    }

    @Test fun `recent searches are not read when history is disabled`() {
        repository.historyEnabled = false
        val vm = viewModel()
        assertTrue(vm.state.value.recents.isEmpty())
        vm.setText("sea")
        assertNotNull(vm.submit())
        assertTrue(history.added.isEmpty())
    }

    @Test fun `submit saves words in the history when enabled`() {
        val vm = viewModel()
        vm.setText("  sea  ")
        val q = vm.submit()
        assertEquals("sea", q?.text)
        assertEquals(listOf("sea"), history.added)
    }

    @Test fun `a colour-only search is enabled and saves nothing`() {
        val vm = viewModel()
        vm.applyColour(Blue)
        val q = vm.submit()
        assertEquals(Blue, q?.color)
        assertEquals("", q?.text)
        assertTrue(history.added.isEmpty())
    }

    @Test fun `submit returns null while search is disabled`() {
        assertNull(viewModel().submit())
    }

    @Test fun `requested colour is kept while the query uses the provider colour`() {
        val vm = viewModel()
        val custom = 0x0A98CD
        repository.matches[custom] = Blue
        vm.applyColour(custom)
        assertEquals(custom, vm.state.value.draft.requestedColor)
        assertEquals(Blue, vm.state.value.draft.providerColor)
        assertEquals(Blue, vm.submit()?.color)
        vm.clearColour()
        assertNull(vm.state.value.draft.requestedColor)
        assertNull(vm.state.value.draft.providerColor)
    }

    @Test fun `opening and cancelling the wheel changes nothing but applying keeps other choices`() {
        val vm = viewModel()
        vm.setText("sea")
        vm.toggleCategory(WallpaperCategory.Anime)
        vm.applySort(SortKey.Views, null)
        vm.setFileType(FileType.Png)
        val before = vm.state.value.draft
        // Cancel never reaches the ViewModel; Apply only touches the colour.
        vm.applyColour(Red)
        assertEquals(before.copy(requestedColor = Red, providerColor = Red), vm.state.value.draft)
    }

    @Test fun `the nearest-colour resolver is a local engine call against the palette`() = kotlinx.coroutines.test.runTest {
        val vm = viewModel()
        assertEquals(Blue, vm.colourResolver(0x0A98CD))
        assertEquals(listOf(0x0A98CD), repository.nearestCalls.filter { it == 0x0A98CD })
    }

    @Test fun `toplist range is carried only with toplist`() {
        val vm = viewModel()
        vm.setText("x")
        vm.applySort(SortKey.Toplist, TimeRange.Week)
        assertEquals(TimeRange.Week, vm.submit()?.timeRange)
        vm.applySort(SortKey.Views, null)
        assertNull(vm.submit()?.timeRange)
    }

    @Test fun `the last category cannot be deselected`() {
        val vm = viewModel()
        vm.toggleCategory(WallpaperCategory.General)
        assertEquals(listOf(WallpaperCategory.General), vm.state.value.draft.categories)
        vm.toggleCategory(WallpaperCategory.Anime)
        vm.toggleCategory(WallpaperCategory.General)
        assertEquals(listOf(WallpaperCategory.Anime), vm.state.value.draft.categories)
    }

    @Test fun `mature is not selectable without an API key`() {
        val vm = viewModel()
        vm.toggleRating(ContentRating.Restricted)
        assertEquals(listOf(ContentRating.Safe), vm.state.value.draft.ratings)
        vm.toggleRating(ContentRating.Sketchy)
        assertEquals(listOf(ContentRating.Safe, ContentRating.Sketchy), vm.state.value.draft.ratings)
    }

    @Test fun `choosing a size mode fills this device's size and validates input`() {
        val vm = viewModel()
        vm.setResolutionMode(ResolutionMode.AtLeast)
        val d = vm.state.value.draft
        assertEquals("1080", d.resolutionWidth)
        assertEquals("2400", d.resolutionHeight)
        assertNull(d.resolutionError())
        vm.setResolutionWidth("")
        assertNotNull(vm.state.value.draft.resolutionError())
        vm.setText("sea")
        assertFalse(vm.state.value.canSubmit)
        vm.setResolutionWidth("12a3")
        assertEquals("123", vm.state.value.draft.resolutionWidth)
    }

    @Test fun `reset filters keeps words, colour, categories and sort`() {
        val vm = viewModel()
        vm.setText("sea")
        vm.applyColour(Blue)
        vm.applySort(SortKey.Views, null)
        vm.setFileType(FileType.Png)
        vm.setOrientation(OrientationFilter.Any)
        vm.setTags("a")
        vm.resetFilters()
        val d = vm.state.value.draft
        assertEquals("sea", d.text)
        assertEquals(Blue, d.requestedColor)
        assertEquals(SortKey.Views, d.sort)
        assertNull(d.fileType)
        assertEquals(OrientationFilter.Portrait, d.orientation)
        assertEquals("", d.tags)
        assertEquals(0, vm.state.value.advancedCount)
    }

    @Test fun `the draft survives process death through the saved state`() {
        val saved = SavedStateHandle()
        val first = viewModel(saved)
        first.setText("sea")
        first.applyColour(Blue)
        first.setFileType(FileType.Jpeg)
        first.applySort(SortKey.Toplist, TimeRange.Week)
        first.setTags("a, -b")
        val expected = first.state.value.draft

        // A new ViewModel with the restored handle (and a different initial query that must lose).
        val second = viewModel(SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) }), SearchQuery(text = "other"))
        assertEquals(expected, second.state.value.draft)
    }

    @Test fun `a draft saved before the context loaded does not hide the initial query`() {
        val vm = viewModel(initial = SearchQuery(text = "from explore", fileType = FileType.Png))
        assertEquals("from explore", vm.state.value.draft.text)
        assertEquals(FileType.Png, vm.state.value.draft.fileType)
    }

    @Test fun `recent searches can be deleted and cleared`() {
        val vm = viewModel()
        vm.deleteRecent(vm.state.value.recents.first())
        assertEquals(listOf("city night"), vm.state.value.recents.map { it.text })
        assertEquals(listOf("city night"), history.entries.map { it.text })
        vm.clearRecents()
        assertTrue(vm.state.value.recents.isEmpty())
        assertTrue(history.cleared)
    }

    @Test fun `the draft survives Back closing Search and is dropped by a submit`() {
        val store = io.github.bruno0416.app.features.search.domain.SearchDraftStore()
        fun vm() = SearchViewModel(repository, history, SavedStateHandle(), null, CoroutineScope(dispatcher), store)

        val first = vm()
        first.setText("sunset")
        first.setTags("sea")

        // A new ViewModel with an empty SavedStateHandle: the popped entry's state is gone.
        val reopened = vm()
        assertEquals("sunset", reopened.state.value.draft.text)
        assertEquals("sea", reopened.state.value.draft.tags)

        assertNotNull(reopened.submit())
        assertEquals("", vm().state.value.draft.text)
    }

    @Test fun `a ratio that contradicts the orientation switches the orientation`() {
        val vm = viewModel()
        assertEquals(OrientationFilter.Portrait, vm.state.value.draft.orientation)
        vm.setRatio(io.github.bruno0416.app.core.model.AspectRatioSpec(16, 9))
        assertEquals(OrientationFilter.Landscape, vm.state.value.draft.orientation)
        vm.setRatio(io.github.bruno0416.app.core.model.AspectRatioSpec(9, 16))
        assertEquals(OrientationFilter.Portrait, vm.state.value.draft.orientation)
        vm.setRatio(io.github.bruno0416.app.core.model.AspectRatioSpec(1, 1))
        assertEquals(OrientationFilter.Any, vm.state.value.draft.orientation)
        vm.setOrientation(OrientationFilter.Landscape)
        vm.setRatio(null)
        assertEquals(OrientationFilter.Landscape, vm.state.value.draft.orientation)
    }

    @Test fun `dimensions outside 1 to 20000 are invalid`() {
        val vm = viewModel()
        vm.setResolutionMode(ResolutionMode.AtLeast)
        vm.setResolutionWidth("20000")
        vm.setResolutionHeight("1")
        assertNull(vm.state.value.draft.resolutionError())
        vm.setResolutionWidth("20001")
        assertNotNull(vm.state.value.draft.resolutionError())
        vm.setResolutionWidth("0")
        assertNotNull(vm.state.value.draft.resolutionError())
    }

    // QA regressions ------------------------------------------------------------------------------

    @Test fun `the draft of another provider is discarded, not applied to this one`() {
        val store = io.github.bruno0416.app.features.search.domain.SearchDraftStore()
        val saved = SavedStateHandle()
        fun vm(initial: SearchQuery? = null, handle: SavedStateHandle = SavedStateHandle()) =
            SearchViewModel(repository, history, handle, initial, CoroutineScope(dispatcher), store)

        val first = vm(handle = saved)
        first.setText("sunset")
        first.setTags("sea")

        repository.providerId = "alphacoders"
        val reopened = vm(initial = SearchQuery(text = "from explore"))
        assertEquals("from explore", reopened.state.value.draft.text)
        assertEquals("", reopened.state.value.draft.tags)

        // The same applies to the SavedStateHandle copy (process death).
        val restored = vm(handle = SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) }))
        assertEquals("", restored.state.value.draft.text)
    }

    @Test fun `refreshing the provider picks up a new key and keeps the draft`() {
        repository.auth = io.github.bruno0416.app.core.model.AuthMode.RequiredApiKey
        val vm = viewModel()
        vm.setText("sunset")
        assertTrue(vm.state.value.needsApiKey)

        repository.hasCredential = true
        vm.refreshProvider()

        assertFalse(vm.state.value.needsApiKey)
        assertEquals("sunset", vm.state.value.draft.text)
    }
}
