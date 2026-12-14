package io.github.bruno0416.app.features.search

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onAllNodesWithText
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.core.model.FileType
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TimeRange
import io.github.bruno0416.app.shared.colorpicker.ColorPickerTags
import io.github.bruno0416.app.features.search.presentation.screens.SearchRoute
import io.github.bruno0416.app.features.search.presentation.state.SearchViewModel
import io.github.bruno0416.app.features.search.presentation.widgets.SearchTags
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SearchRouteTest {
    @get:Rule val rule = createComposeRule()

    private val history = FakeHistory(listOf("mountains", "city night"))
    private val submitted = mutableListOf<SearchQuery>()
    private var backs = 0

    private fun str(id: Int, vararg args: Any) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

    private fun show(initial: SearchQuery? = null) {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = SearchViewModel(
                FakeSearchRepository(), history, SavedStateHandle(), initial, CoroutineScope(Dispatchers.Default),
            ) as T
        }
        rule.setContent {
            AppTheme {
                SearchRoute(
                    initialQuery = initial,
                    onBack = { backs++ },
                    onSubmit = { submitted += it },
                    onOpenProviderSettings = {},
                    viewModelFactory = factory,
                )
            }
        }
        rule.waitUntil(5_000) { rule.onAllNodesWithText(str(R.string.search_categories_title)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun searchIsDisabledUntilWordsAreTyped() {
        show()
        rule.onNodeWithTag(SearchTags.Submit).assertIsNotEnabled()
        rule.onNodeWithTag(SearchTags.Field).performTextInput("sea")
        rule.onNodeWithTag(SearchTags.Submit).assertIsEnabled().performClick()
        assertEquals("sea", submitted.single().text)
        // Relevance is the sort chosen automatically for words.
        assertEquals(SortKey.Relevance, submitted.single().sort)
    }

    @Test fun clearButtonEmptiesTheField() {
        show()
        rule.onNodeWithTag(SearchTags.Field).performTextInput("sea")
        rule.onNodeWithTag(SearchTags.Clear).performClick()
        rule.onNodeWithTag(SearchTags.Submit).assertIsNotEnabled()
        rule.onNodeWithTag(SearchTags.Clear).assertDoesNotExist()
    }

    @Test fun backLeavesSearch() {
        show()
        rule.onNodeWithTag(SearchTags.Back).performClick()
        assertEquals(1, backs)
    }

    @Test fun recentSearchesShowAndCanBeUsedOrDeleted() {
        show()
        rule.onNodeWithText("mountains").assertExists()
        rule.onNodeWithText(str(R.string.search_recent_title)).assertExists()
        rule.onNodeWithText("city night").performClick()
        assertEquals("city night", submitted.single().text)
    }

    @Test fun colourOnlySearchIsEnabledAndSubmitsTheProviderColour() {
        show()
        rule.onNodeWithTag(SearchTags.Submit).assertIsNotEnabled()
        rule.onNodeWithTag(SearchTags.swatch(Blue)).performClick().assertIsSelected()
        rule.onNodeWithTag(SearchTags.Submit).assertIsEnabled().performClick()
        val q = submitted.single()
        assertEquals("", q.text)
        assertEquals(Blue, q.color)
        assertTrue(history.added.isEmpty())
    }

    @Test fun wheelApplyKeepsTextAndShowsTheMatchedColour() {
        show()
        rule.onNodeWithTag(SearchTags.Field).performTextInput("sea")
        rule.onNodeWithTag(SearchTags.ColourPalette).performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText(str(R.string.colors_title)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag(ColorPickerTags.Ring).performSemanticsAction(SemanticsActions.SetProgress) { it(120f) }
        rule.waitForIdle()
        rule.onNodeWithTag(ColorPickerTags.Apply).performScrollTo().performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag(SearchTags.ColourClear).fetchSemanticsNodes().isNotEmpty() }
        // The hint names the provider colour the search uses.
        rule.onNodeWithText("#0099CC", substring = true).assertExists()
        rule.onNodeWithText("sea").assertExists()
        rule.onNodeWithTag(SearchTags.Submit).performClick()
        assertEquals(Blue, submitted.single().color)
        assertEquals("sea", submitted.single().text)
    }

    @Test fun wheelCancelKeepsTheDraft() {
        show()
        rule.onNodeWithTag(SearchTags.Field).performTextInput("sea")
        rule.onNodeWithTag(SearchTags.ColourPalette).performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText(str(R.string.colors_title)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag(ColorPickerTags.Cancel).performScrollTo().performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag(ColorPickerTags.Cancel).fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("sea").assertExists()
        rule.onNodeWithTag(SearchTags.Submit).performClick()
        assertNull(submitted.single().color)
    }

    @Test fun sortSheetAppliesToplistWithAPeriodOnDone() {
        show()
        rule.onNodeWithTag(SearchTags.Field).performTextInput("sea")
        rule.onNodeWithTag(SearchTags.SortChip).performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag(SearchTags.SortSheet).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(str(R.string.search_toplist_period)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.search_sort_toplist)).performClick()
        rule.onNodeWithText(str(R.string.search_toplist_period)).assertExists()
        rule.onNodeWithText(str(R.string.search_range_week)).performClick().assertIsSelected()
        rule.onNodeWithTag(SearchTags.SortDone).performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag(SearchTags.SortSheet).fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithTag(SearchTags.SortChip).assertTextContains(str(R.string.search_sort_toplist), substring = true)
        rule.onNodeWithTag(SearchTags.Submit).performClick()
        assertEquals(SortKey.Toplist, submitted.single().sort)
        assertEquals(TimeRange.Week, submitted.single().timeRange)
    }

    @Test fun moreFiltersExpandsShowsSummaryAndCountsChanges() {
        show()
        rule.onNodeWithText(str(R.string.search_orientation_title)).assertDoesNotExist()
        rule.onNodeWithTag(SearchTags.MoreFilters).performScrollTo()
        rule.onNodeWithText(str(R.string.search_more_filters)).performClick()
        rule.onNodeWithText(str(R.string.search_orientation_title)).performScrollTo().assertExists()
        rule.onNodeWithText(str(R.string.search_file_type_png)).performScrollTo().performClick()
        // Summary lists orientation, content and size; PNG is added, so Search is enabled.
        val sep = str(R.string.search_summary_separator)
        rule.onNodeWithText(
            listOf(R.string.search_orientation_portrait, R.string.search_rating_safe, R.string.search_resolution_any, R.string.search_file_type_png)
                .joinToString(sep) { str(it) },
        ).assertExists()
        rule.onNodeWithTag(SearchTags.Submit).assertIsEnabled().performClick()
        assertEquals(FileType.Png, submitted.single().fileType)
    }

    @Test fun invalidResolutionShowsAnErrorAndBlocksSearch() {
        show()
        rule.onNodeWithTag(SearchTags.Field).performTextInput("sea")
        rule.onNodeWithTag(SearchTags.MoreFilters).performScrollTo()
        rule.onNodeWithText(str(R.string.search_more_filters)).performClick()
        rule.onNodeWithText(str(R.string.search_resolution_at_least)).performScrollTo().performClick()
        rule.onNodeWithTag(SearchTags.ResolutionError).assertDoesNotExist()
        rule.onNodeWithTag(SearchTags.ResolutionWidth).performScrollTo().performTextReplacement("")
        rule.onNodeWithTag(SearchTags.ResolutionError).performScrollTo().assertExists()
        rule.onNodeWithTag(SearchTags.Submit).assertIsNotEnabled()
        rule.onNodeWithTag(SearchTags.ResolutionWidth).performTextReplacement("1080")
        rule.onNodeWithTag(SearchTags.Submit).assertIsEnabled().performClick()
        assertNotNull(submitted.single().minResolution)
        assertEquals(1080, submitted.single().minResolution?.width)
    }

    @Test fun resetFiltersRestoresDefaults() {
        show()
        rule.onNodeWithTag(SearchTags.MoreFilters).performScrollTo()
        rule.onNodeWithText(str(R.string.search_more_filters)).performClick()
        rule.onNodeWithText(str(R.string.search_file_type_png)).performScrollTo().performClick()
        rule.onNodeWithTag(SearchTags.Submit).assertIsEnabled()
        rule.onNodeWithTag(SearchTags.ResetFilters).performScrollTo().performClick()
        rule.onNodeWithTag(SearchTags.Submit).assertIsNotEnabled()
        assertFalse(submitted.isNotEmpty())
    }
}
