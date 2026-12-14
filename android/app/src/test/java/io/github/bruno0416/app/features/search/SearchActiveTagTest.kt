package io.github.bruno0416.app.features.search

import androidx.lifecycle.SavedStateHandle
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.Catalog
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.FileType
import io.github.bruno0416.app.core.model.SearchQuery
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.model.TagSuggestion
import io.github.bruno0416.app.features.search.domain.ActiveTag
import io.github.bruno0416.app.features.search.domain.SearchDraft
import io.github.bruno0416.app.features.search.domain.SearchDraftStore
import io.github.bruno0416.app.features.search.domain.SearchRepository
import io.github.bruno0416.app.features.search.domain.TagSuggestionCache
import io.github.bruno0416.app.features.search.domain.canSubmit
import io.github.bruno0416.app.features.search.domain.effectiveSort
import io.github.bruno0416.app.features.search.domain.fromQuery
import io.github.bruno0416.app.features.search.domain.toQuery
import io.github.bruno0416.app.features.search.presentation.state.SearchViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** UX-04: suggestions quota (cache, de-duplication, rate-limit pause) and the active exact tag. */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchActiveTagTest {
    private val dispatcher = StandardTestDispatcher()
    private val base = FakeSearchRepository()

    /** Scriptable suggestions on top of the fake repository. */
    private var suggestionError: BridgeException? = null
    private val repository = object : SearchRepository by base {
        override suspend fun tagSuggestions(providerId: String, term: String, catalog: Catalog?): List<TagSuggestion> {
            base.suggestionCalls += term
            suggestionError?.let { throw it }
            return base.suggestions
        }
    }

    /** Alpha Coders-like: tag id search and suggestions, no tag-name filters, single-batch random. */
    private fun tagIdCaps() = fullCaps().copy(tagIdFilter = true, tagSuggestions = true, tagFilters = false, randomSingleBatch = true)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(
        initial: SearchQuery? = null,
        tagName: String? = null,
        cache: TagSuggestionCache = TagSuggestionCache(),
    ) = SearchViewModel(
        repository = repository,
        history = FakeHistory(),
        savedState = SavedStateHandle(),
        initialQuery = initial,
        appScope = CoroutineScope(dispatcher),
        draftStore = SearchDraftStore(),
        initialTagName = tagName,
        suggestionCache = cache,
        clock = { testScheduler.currentTime },
    )

    // Active tag ----------------------------------------------------------------------------------

    @Test fun pickingASuggestionSearchesTheExactTagById() = runTest(dispatcher) {
        base.caps = tagIdCaps()
        val vm = viewModel()
        runCurrent()
        vm.setText("fo")
        vm.addTag(TagSuggestion("42", "forest", 10))

        assertEquals(ActiveTag("42", "forest"), vm.state.value.draft.activeTag)
        assertEquals("", vm.state.value.draft.text)
        assertTrue(vm.state.value.canSubmit)
        val query = vm.submit()!!
        assertEquals("42", query.tagId)
        assertEquals("", query.text)
        assertTrue(query.requiredTags.isEmpty())
        assertEquals("forest", vm.submittedTagName(query))
    }

    @Test fun typingWordsReplacesTheTagAndClearingTheFieldKeepsIt() = runTest(dispatcher) {
        base.caps = tagIdCaps()
        val vm = viewModel()
        runCurrent()
        vm.addTag(TagSuggestion("42", "forest", null))
        vm.clearText()
        assertEquals("42", vm.state.value.draft.activeTag?.id)

        vm.setText("sea")
        assertNull(vm.state.value.draft.activeTag)
        val query = vm.submit()!!
        assertNull(query.tagId)
        assertEquals("sea", query.text)
    }

    @Test fun removingTheTagReturnsToWordSearch() = runTest(dispatcher) {
        base.caps = tagIdCaps()
        val vm = viewModel()
        runCurrent()
        vm.addTag(TagSuggestion("42", "forest", null))
        vm.removeActiveTag()
        assertNull(vm.state.value.draft.activeTag)
        assertNull(vm.submit())
    }

    @Test fun anExactTagNeverCarriesOtherTagsOrAFileType() {
        val caps = fullCaps().copy(tagIdFilter = true)
        val draft = SearchDraft(tags = "sea, -city", fileType = FileType.Png, activeTag = ActiveTag("42", "forest"))
        val query = draft.toQuery(caps, setOf(ContentRating.Safe), Screen)
        assertEquals("42", query.tagId)
        assertTrue(query.requiredTags.isEmpty())
        assertTrue(query.excludedTags.isEmpty())
        assertNull(query.fileType)
    }

    @Test fun withoutTagIdSearchTheActiveTagIsIgnored() {
        val caps = fullCaps().copy(tagIdFilter = false)
        val draft = SearchDraft(text = "", activeTag = ActiveTag("42", "forest"))
        assertNull(draft.toQuery(caps, setOf(ContentRating.Safe), Screen).tagId)
        assertTrue(!draft.canSubmit(caps, setOf(ContentRating.Safe)))
    }

    @Test fun aSingleBatchRandomSortIsNotCombinedWithAnExactTag() {
        val caps = tagIdCaps()
        val draft = SearchDraft(sort = SortKey.Random, activeTag = ActiveTag("42", "forest"))
        assertEquals(caps.defaultSort, draft.effectiveSort(caps))
        assertEquals(SortKey.Random, draft.copy(activeTag = null).effectiveSort(caps))
    }

    @Test fun aQueryWithATagIdRestoresTheActiveTagWithItsName() = runTest(dispatcher) {
        base.caps = tagIdCaps()
        val restored = SearchDraft.fromQuery(SearchQuery(tagId = "42"), base.caps, tagName = "forest")
        assertEquals(ActiveTag("42", "forest"), restored.activeTag)

        val vm = viewModel(initial = SearchQuery(tagId = "42"), tagName = "forest")
        runCurrent()
        assertEquals(ActiveTag("42", "forest"), vm.state.value.draft.activeTag)
    }

    // Suggestion quota ------------------------------------------------------------------------------

    @Test fun aTermAnsweredBeforeIsNeverRequestedAgain() = runTest(dispatcher) {
        base.caps = tagIdCaps()
        base.suggestions = listOf(TagSuggestion("1", "forest", 3))
        val cache = TagSuggestionCache()
        val vm = viewModel(cache = cache)
        runCurrent()
        vm.setText("fo")
        advanceTimeBy(500)
        runCurrent()
        vm.setText("f")
        vm.setText("Fo")
        runCurrent()
        assertEquals(listOf("fo"), base.suggestionCalls)
        assertEquals(listOf("forest"), vm.state.value.suggestions.map { it.name })

        // Another Search screen sharing the cache does not ask either.
        val again = viewModel(cache = cache)
        runCurrent()
        again.setText("fo")
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(1, base.suggestionCalls.size)
    }

    @Test fun theSameTermNeverStartsASecondRequestWhileOneIsPending() = runTest(dispatcher) {
        base.caps = tagIdCaps()
        val vm = viewModel()
        runCurrent()
        vm.setText("fo")
        advanceTimeBy(300)
        vm.setText("fo ")
        advanceTimeBy(300)
        runCurrent()
        assertEquals(listOf("fo"), base.suggestionCalls)
    }

    @Test fun aRateLimitPausesSuggestionsForTheRetryAfterWithoutRetrying() = runTest(dispatcher) {
        base.caps = tagIdCaps()
        base.suggestions = listOf(TagSuggestion("1", "forest", null))
        suggestionError = BridgeException(ErrorKind.RateLimited, retryAfterMs = 5_000)
        val vm = viewModel()
        runCurrent()
        vm.setText("fo")
        advanceTimeBy(500)
        runCurrent()
        assertEquals(1, base.suggestionCalls.size)
        assertEquals(5_000L, vm.state.value.suggestionsPausedMs)

        // Within the window: no request at all (and nothing retried by itself).
        suggestionError = null
        vm.setText("for")
        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(1, base.suggestionCalls.size)

        // After the window the next keystroke asks again and the pause note goes away.
        advanceTimeBy(2_000)
        vm.setText("fore")
        advanceTimeBy(500)
        runCurrent()
        assertEquals(listOf("fo", "fore"), base.suggestionCalls)
        assertNull(vm.state.value.suggestionsPausedMs)
        assertEquals(listOf("forest"), vm.state.value.suggestions.map { it.name })
    }

    @Test fun aCachedAnswerAfterThePauseClearsThePauseNote() = runTest(dispatcher) {
        base.caps = tagIdCaps()
        base.suggestions = listOf(TagSuggestion("1", "forest", null))
        val vm = viewModel()
        runCurrent()
        vm.setText("fo")
        advanceTimeBy(500)
        runCurrent()
        assertEquals(listOf("fo"), base.suggestionCalls)

        suggestionError = BridgeException(ErrorKind.RateLimited, retryAfterMs = 5_000)
        vm.setText("for")
        advanceTimeBy(500)
        runCurrent()
        assertEquals(5_000L, vm.state.value.suggestionsPausedMs)

        // Within the pause the cached term is shown but the pause still applies to new terms.
        vm.setText("fo")
        runCurrent()
        assertEquals(listOf("forest"), vm.state.value.suggestions.map { it.name })
        assertEquals(5_000L, vm.state.value.suggestionsPausedMs)

        // After the pause the cached answer comes back without the stale note and without a request.
        advanceTimeBy(6_000)
        vm.setText("f")
        vm.setText("fo")
        runCurrent()
        assertEquals(listOf("fo", "for"), base.suggestionCalls)
        assertEquals(listOf("forest"), vm.state.value.suggestions.map { it.name })
        assertNull(vm.state.value.suggestionsPausedMs)
    }

    @Test fun aFailedRequestAfterThePauseDoesNotKeepThePauseNote() = runTest(dispatcher) {
        base.caps = tagIdCaps()
        suggestionError = BridgeException(ErrorKind.RateLimited, retryAfterMs = 5_000)
        val vm = viewModel()
        runCurrent()
        vm.setText("fo")
        advanceTimeBy(500)
        runCurrent()
        assertEquals(5_000L, vm.state.value.suggestionsPausedMs)

        advanceTimeBy(6_000)
        suggestionError = BridgeException(ErrorKind.Offline)
        vm.setText("for")
        advanceTimeBy(500)
        runCurrent()
        assertEquals(listOf("fo", "for"), base.suggestionCalls)
        assertNull(vm.state.value.suggestionsPausedMs)
    }

    @Test fun aRateLimitWithoutRetryAfterPausesForAMinute() = runTest(dispatcher) {
        base.caps = tagIdCaps()
        suggestionError = BridgeException(ErrorKind.RateLimited)
        val vm = viewModel()
        runCurrent()
        vm.setText("fo")
        advanceTimeBy(500)
        runCurrent()
        assertEquals(60_000L, vm.state.value.suggestionsPausedMs)
    }
}
