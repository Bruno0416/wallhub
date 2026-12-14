package io.github.bruno0416.app.features.search

import io.github.bruno0416.app.core.query.fitFilterFor
import io.github.bruno0416.app.core.model.ScreenSpec
import io.github.bruno0416.app.core.model.FitClass
import io.github.bruno0416.app.core.model.FitFilter
import androidx.lifecycle.SavedStateHandle
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.DefaultOrientation
import io.github.bruno0416.app.core.model.OrientationFilter
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TagSuggestion
import io.github.bruno0416.app.features.search.domain.SaveSearchError
import io.github.bruno0416.app.features.search.domain.SearchDraft
import io.github.bruno0416.app.features.search.domain.appendTag
import io.github.bruno0416.app.features.search.domain.effectiveSort
import io.github.bruno0416.app.features.search.domain.validateSavedSearchName
import io.github.bruno0416.app.features.search.presentation.state.SearchLoad
import io.github.bruno0416.app.features.search.presentation.state.SearchViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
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
class SearchFeaturesTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeSearchRepository()
    private val history = FakeHistory()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(initial: SearchQuery? = null) =
        SearchViewModel(repository, history, SavedStateHandle(), initial, CoroutineScope(dispatcher))

    private fun suggestionCaps() = fullCaps().copy(tagSuggestions = true)

    // Tag suggestions --------------------------------------------------------------------------

    @Test fun suggestionsWaitForTheDebounceAndTwoCharacters() = runTest(dispatcher) {
        repository.caps = suggestionCaps()
        repository.suggestions = listOf(TagSuggestion("1", "forest", 120))
        val vm = viewModel()
        runCurrent()

        vm.setText("f")
        advanceTimeBy(1_000)
        assertTrue(repository.suggestionCalls.isEmpty())

        vm.setText("fo")
        advanceTimeBy(449)
        assertTrue(repository.suggestionCalls.isEmpty())
        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf("fo"), repository.suggestionCalls)
        assertEquals(listOf("forest"), vm.state.value.suggestions.map { it.name })
        assertEquals(120L, vm.state.value.suggestions.single().count)
    }

    @Test fun aNewKeystrokeCancelsTheStaleRequest() = runTest(dispatcher) {
        repository.caps = suggestionCaps()
        val vm = viewModel()
        runCurrent()
        vm.setText("fo")
        advanceTimeBy(200)
        vm.setText("for")
        advanceTimeBy(500)
        runCurrent()
        assertEquals(listOf("for"), repository.suggestionCalls)
    }

    @Test fun shorteningTheTextClearsTheSuggestions() = runTest(dispatcher) {
        repository.caps = suggestionCaps()
        repository.suggestions = listOf(TagSuggestion("1", "forest", null))
        val vm = viewModel()
        runCurrent()
        vm.setText("fo")
        advanceTimeBy(500)
        runCurrent()
        assertFalse(vm.state.value.suggestions.isEmpty())
        vm.setText("f")
        assertTrue(vm.state.value.suggestions.isEmpty())
    }

    @Test fun noRequestWhenTheProviderHasNoSuggestions() = runTest(dispatcher) {
        val vm = viewModel()
        runCurrent()
        vm.setText("forest")
        advanceTimeBy(1_000)
        assertTrue(repository.suggestionCalls.isEmpty())
    }

    @Test fun tappingASuggestionAddsTheTagAndClearsTheText() = runTest(dispatcher) {
        repository.caps = suggestionCaps()
        repository.suggestions = listOf(TagSuggestion("1", "forest", 10))
        val vm = viewModel()
        runCurrent()
        vm.setText("fo")
        advanceTimeBy(500)
        runCurrent()

        vm.addTag(vm.state.value.suggestions.single())

        assertEquals("forest", vm.state.value.draft.tags)
        assertEquals("", vm.state.value.draft.text)
        assertTrue(vm.state.value.suggestions.isEmpty())
        assertEquals(listOf("forest"), vm.submit()?.requiredTags)
    }

    @Test fun withoutTagFiltersASuggestionReplacesTheText() = runTest(dispatcher) {
        repository.caps = suggestionCaps().copy(tagFilters = false)
        val vm = viewModel()
        runCurrent()
        vm.addTag(TagSuggestion("1", "forest", null))
        assertEquals("forest", vm.state.value.draft.text)
        assertEquals("", vm.state.value.draft.tags)
    }

    @Test fun appendTagKeepsExistingTagsAndSkipsDuplicates() {
        assertEquals("forest", appendTag("", "forest"))
        assertEquals("sea, forest", appendTag("sea", "forest"))
        assertEquals("sea, -city, forest", appendTag("sea, -city", "forest"))
        assertEquals("sea", appendTag("sea", "SEA"))
        assertEquals("a b", appendTag("", "a,b".replace(',', ' ')))
    }

    // Saved searches ---------------------------------------------------------------------------

    @Test fun savingNamesTheCurrentQueryAndListsIt() = runTest(dispatcher) {
        val vm = viewModel()
        runCurrent()
        vm.setText("sea")
        vm.openSaveDialog()
        assertNotNull(vm.state.value.saveDialog)

        vm.saveSearch("  My sea  ")
        runCurrent()

        assertNull(vm.state.value.saveDialog)
        val saved = vm.state.value.savedSearches.single()
        assertEquals("My sea", saved.name)
        assertEquals("sea", saved.query.text)
    }

    @Test fun aDuplicateNameShowsAnInlineError() = runTest(dispatcher) {
        val vm = viewModel()
        runCurrent()
        vm.setText("sea")
        vm.openSaveDialog()
        vm.saveSearch("Sea")
        runCurrent()
        vm.openSaveDialog()
        vm.saveSearch("Sea")
        runCurrent()
        assertEquals(SaveSearchError.Duplicate, vm.state.value.saveDialog?.error)
        assertEquals(1, vm.state.value.savedSearches.size)
    }

    @Test fun nameLengthIsChecked() = runTest(dispatcher) {
        assertEquals(SaveSearchError.Empty, validateSavedSearchName("   "))
        assertNull(validateSavedSearchName("a".repeat(80)))
        assertEquals(SaveSearchError.TooLong, validateSavedSearchName("a".repeat(81)))
        val vm = viewModel()
        runCurrent()
        vm.setText("sea")
        vm.openSaveDialog()
        vm.saveSearch("a".repeat(81))
        runCurrent()
        assertEquals(SaveSearchError.TooLong, vm.state.value.saveDialog?.error)
        assertTrue(repository.saved.isEmpty())
    }

    @Test fun aSavedSearchWithAnOlderFitRunsWithTheCurrentRuleAndScreen() = runTest(dispatcher) {
        val seed = viewModel()
        runCurrent()
        seed.setText("sea")
        seed.openSaveDialog()
        seed.saveSearch("Sea")
        runCurrent()
        val vm = viewModel()
        runCurrent()
        val stored = vm.state.value.savedSearches.single()
        // As saved by 0.5.0 on another phone: strict rule, no upscaling, other screen.
        val legacy = stored.copy(
            query = stored.query.copy(
                fit = FitFilter(ScreenSpec(720, 1600), FitClass.Compatible, allowUpscaling = false),
            ),
        )

        val run = vm.runSavedSearch(legacy)

        assertEquals(fitFilterFor(Screen), run.fit)
        assertEquals(legacy.query.copy(fit = run.fit), run) // everything else runs as saved
    }

    @Test fun savedSearchesLoadForTheProviderRunAsSavedAndCanBeDeleted() = runTest(dispatcher) {
        val seed = viewModel()
        runCurrent()
        seed.setText("sea")
        seed.openSaveDialog()
        seed.saveSearch("Sea")
        runCurrent()

        val vm = viewModel()
        runCurrent()
        val saved = vm.state.value.savedSearches.single()
        assertEquals(saved.query, vm.runSavedSearch(saved))

        vm.deleteSavedSearch(saved)
        runCurrent()
        assertTrue(vm.state.value.savedSearches.isEmpty())
        assertTrue(repository.saved.isEmpty())
    }

    @Test fun theSaveDialogOpensOnlyForASubmittableForm() = runTest(dispatcher) {
        val vm = viewModel()
        runCurrent()
        vm.openSaveDialog()
        assertNull(vm.state.value.saveDialog)
    }

    // Catalogue, sort, key, orientation -------------------------------------------------------

    @Test fun theCatalogueChoiceIsCarriedOnlyWhenTheProviderOffersIt() = runTest(dispatcher) {
        repository.caps = fullCaps().copy(catalogs = Catalog.entries, defaultCatalog = Catalog.Mobile)
        val vm = viewModel()
        runCurrent()
        vm.setText("sea")
        vm.setCatalog(Catalog.Desktop)
        assertEquals(Catalog.Desktop, vm.submit()?.catalog)

        repository.caps = fullCaps()
        val plain = viewModel()
        runCurrent()
        plain.setText("sea")
        plain.setCatalog(Catalog.Desktop)
        assertNull(plain.submit()?.catalog)
    }

    @Test fun highestRatedIsUsedOnlyWhenTheProviderDeclaresIt() {
        val without = fullCaps()
        assertEquals(without.defaultSort, SearchDraft(sort = SortKey.HighestRated).effectiveSort(without))
        val with = without.copy(sorts = without.sorts + SortKey.HighestRated)
        assertEquals(SortKey.HighestRated, SearchDraft(sort = SortKey.HighestRated).effectiveSort(with))
    }

    @Test fun aProviderThatNeedsAKeyCannotSubmit() = runTest(dispatcher) {
        repository.auth = AuthMode.RequiredApiKey
        val vm = viewModel()
        runCurrent()
        assertEquals(SearchLoad.Ready, vm.state.value.load)
        assertTrue(vm.state.value.needsApiKey)
        vm.setText("sea")
        assertFalse(vm.state.value.canSubmit)
        assertNull(vm.submit())
        repository.hasCredential = true
        val withKey = viewModel()
        runCurrent()
        withKey.setText("sea")
        assertTrue(withKey.state.value.canSubmit)
    }

    @Test fun theFreshDraftFollowsTheOrientationPreference() = runTest(dispatcher) {
        repository.defaultOrientation = DefaultOrientation.Landscape
        val landscape = viewModel()
        runCurrent()
        assertEquals(OrientationFilter.Landscape, landscape.state.value.draft.orientation)
        // The default does not count as an active advanced filter.
        assertEquals(0, landscape.state.value.advancedCount)
        assertFalse(landscape.state.value.canSubmit)

        repository.defaultOrientation = DefaultOrientation.Any
        val any = viewModel()
        runCurrent()
        assertEquals(OrientationFilter.Any, any.state.value.draft.orientation)
        assertEquals(0, any.state.value.advancedCount)

        repository.defaultOrientation = DefaultOrientation.FitScreen
        val fit = viewModel()
        runCurrent()
        assertTrue(fit.state.value.draft.fitMyScreen)
        assertEquals(0, fit.state.value.advancedCount)
    }

    @Test fun resetGoesBackToThePreferenceNotToPortrait() = runTest(dispatcher) {
        repository.defaultOrientation = DefaultOrientation.Landscape
        val vm = viewModel()
        runCurrent()
        vm.setOrientation(OrientationFilter.Portrait)
        assertEquals(1, vm.state.value.advancedCount)
        vm.resetFilters()
        assertEquals(OrientationFilter.Landscape, vm.state.value.draft.orientation)
    }

    @Test fun anExploreQueryWithoutSearchTermsKeepsThePreferenceOrientation() = runTest(dispatcher) {
        repository.defaultOrientation = DefaultOrientation.Any
        val vm = viewModel(initial = SearchQuery(sort = SortKey.Views))
        runCurrent()
        assertEquals(OrientationFilter.Any, vm.state.value.draft.orientation)
        assertEquals(SortKey.Views, vm.state.value.draft.sort)
    }
}
