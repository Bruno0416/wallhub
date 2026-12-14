package io.github.bruno0416.app.features.search

import androidx.lifecycle.SavedStateHandle
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.SortKey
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Search controls driven by the declared capabilities. */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchCapabilitiesTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = FakeSearchRepository()
    private val history = FakeHistory()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = SearchViewModel(repository, history, SavedStateHandle(), null, CoroutineScope(dispatcher))

    @Test fun `a provider only gets the controls it declares`() {
        // Native orientation and its sorts, no colour.
        repository.caps = bareCaps().copy(
            orientation = FilterSupport.Native,
            sorts = listOf(SortKey.DateAdded, SortKey.Favorites, SortKey.Downloads, SortKey.Random),
            defaultSort = SortKey.DateAdded,
        )
        val s = viewModel().state.value
        assertFalse(s.hasColourFilter)
        assertNotNull(s.controls)
        assertTrue(s.controls!!.orientation)
        // A native orientation filter starts from the Portrait preference.
        assertEquals(io.github.bruno0416.app.core.model.OrientationFilter.Portrait, s.draft.orientation)
    }
}
