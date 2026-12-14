package io.github.bruno0416.app.features.hiddentags

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.AuthMode
import io.github.bruno0416.app.core.model.Capabilities
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.FilterSupport
import io.github.bruno0416.app.core.model.HiddenTag
import io.github.bruno0416.app.core.model.HiddenTagDraft
import io.github.bruno0416.app.core.model.PaginationKind
import io.github.bruno0416.app.core.model.ProviderDescriptor
import io.github.bruno0416.app.core.model.SortKey
import io.github.bruno0416.app.core.hiddentags.HIDDEN_TAGS_MAX
import io.github.bruno0416.app.core.hiddentags.HiddenTagError
import io.github.bruno0416.app.core.hiddentags.HiddenTagsRepository
import io.github.bruno0416.app.core.hiddentags.normalizeTag
import io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagScope
import io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagsEvent
import io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagsLoad
import io.github.bruno0416.app.features.hiddentags.presentation.state.HiddenTagsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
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

/**
 * The hidden-tags ViewModel over an in-memory repository that answers like the engine: oldest
 * first, `AlreadyExists` for the same tag in the same scope, `InvalidInput` when the list is full,
 * `NotFound` for an unknown id. [FakeHiddenTagsRepository.failNext] scripts one engine failure.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HiddenTagsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = FakeHiddenTagsRepository()
    private val scopes = listOf(
        HiddenTagScope("wallhaven", "Wallhaven", native = true),
        HiddenTagScope("alphacoders", "Alpha Coders", native = false),
    )

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = HiddenTagsViewModel(repository) { scopes }

    // Load -------------------------------------------------------------------------------------------

    @Test fun `load reads tags, master switch and scopes`() {
        repository.seed("people")
        repository.seed("anime", providerId = "wallhaven")
        repository.enabled = false
        val state = viewModel().state.value
        assertEquals(HiddenTagsLoad.Ready, state.load)
        assertEquals(listOf("people", "anime"), state.tags.map { it.name })
        assertFalse(state.enabled)
        assertEquals(scopes, state.scopes)
        assertEquals("Wallhaven", state.scopeName("wallhaven"))
        assertEquals("deviantart", state.scopeName("deviantart"))
    }

    @Test fun `load failure shows the error and retry recovers`() {
        repository.failNext = ErrorKind.DatabaseFailure
        val vm = viewModel()
        assertEquals(HiddenTagsLoad.Failed(ErrorKind.DatabaseFailure), vm.state.value.load)
        vm.load()
        assertEquals(HiddenTagsLoad.Ready, vm.state.value.load)
    }

    @Test fun `scopes keep only providers that exclude tags, in registry order`() {
        val result = HiddenTagsViewModel.scopesOf(
            listOf(
                descriptor("wallhaven", "Wallhaven", FilterSupport.Native),
                descriptor("deviantart", "DeviantArt", FilterSupport.Unsupported),
                descriptor("alphacoders", "Alpha Coders", FilterSupport.LocalRefinement),
            ),
        )
        assertEquals(scopes, result)
    }

    // Add --------------------------------------------------------------------------------------------

    @Test fun `add saves a trimmed multi-word tag`() {
        val vm = viewModel()
        vm.startAdd()
        val opened = vm.state.value.editor!!
        assertEquals(HiddenTagError.Empty, opened.error)
        assertNull("untouched empty field shows no error", opened.visibleError)
        assertFalse(opened.canSave)

        vm.setName("  Model   Kit ")
        vm.setScope("alphacoders")
        assertNull(vm.state.value.editor!!.error)
        vm.saveEditor()

        assertNull(vm.state.value.editor)
        val saved = vm.state.value.tags.single()
        assertEquals("Model   Kit", saved.name)
        assertEquals("model kit", saved.normalized)
        assertEquals("alphacoders", saved.providerId)
        assertEquals(1, repository.stored.size)
    }

    @Test fun `duplicate in the same scope is refused live, another scope is allowed`() {
        repository.seed("people")
        val vm = viewModel()
        vm.startAdd()
        vm.setName("PEOPLE")
        assertEquals(HiddenTagError.Duplicate, vm.state.value.editor!!.visibleError)
        vm.saveEditor()
        assertEquals("nothing sent to the engine", 1, repository.stored.size)
        assertNotNull(vm.state.value.editor)

        vm.setScope("wallhaven")
        assertNull(vm.state.value.editor!!.error)
        vm.saveEditor()
        assertEquals(2, repository.stored.size)
    }

    @Test fun `engine duplicate is shown under the field`() {
        val vm = viewModel()
        repository.seed("people") // added elsewhere after the screen loaded
        vm.startAdd()
        vm.setName("people")
        vm.saveEditor()
        val editor = vm.state.value.editor!!
        assertEquals(HiddenTagError.Duplicate, editor.visibleError)
        assertFalse(editor.saving)
    }

    @Test fun `invalid input is validated while typing`() {
        val vm = viewModel()
        vm.startAdd()
        vm.setName("say \"cheese\"")
        assertEquals(HiddenTagError.Invalid, vm.state.value.editor!!.visibleError)
        vm.setName("x".repeat(65))
        assertEquals(HiddenTagError.TooLong, vm.state.value.editor!!.visibleError)
        vm.setName("   ")
        assertEquals(HiddenTagError.Empty, vm.state.value.editor!!.visibleError)
        vm.saveEditor()
        assertTrue(repository.stored.isEmpty())
    }

    @Test fun `a full list refuses to open the form`() = runTest(dispatcher) {
        repeat(HIDDEN_TAGS_MAX) { repository.seed("tag $it") }
        val vm = viewModel()
        assertTrue(vm.state.value.isFull)
        vm.startAdd()
        assertNull(vm.state.value.editor)
        assertEquals(HiddenTagsEvent.Failed(HiddenTagError.Full), vm.events.first())
    }

    @Test fun `engine full answer reads as the limit message`() {
        repeat(HIDDEN_TAGS_MAX - 1) { repository.seed("tag $it") }
        val vm = viewModel()
        repository.seed("added elsewhere")
        vm.startAdd()
        vm.setName("one more")
        vm.saveEditor()
        // The screen's list was not full yet: the refusal re-reads the list and names the limit.
        assertEquals(HiddenTagError.Full, vm.state.value.editor!!.error)
        assertTrue(vm.state.value.isFull)
    }

    // Edit -------------------------------------------------------------------------------------------

    @Test fun `edit renames and drops the provider tag id`() {
        val original = repository.seed("people", providerId = "wallhaven", tagId = "42")
        val vm = viewModel()
        vm.startEdit(original)
        vm.setName("persons")
        vm.saveEditor()
        val saved = vm.state.value.tags.single()
        assertEquals(original.id, saved.id)
        assertEquals("persons", saved.name)
        assertNull(saved.tagId)
        assertNull(vm.state.value.editor)
    }

    @Test fun `edit that only changes case keeps the provider tag id`() {
        val original = repository.seed("people", providerId = "wallhaven", tagId = "42")
        val vm = viewModel()
        vm.startEdit(original)
        vm.setName("People")
        vm.saveEditor()
        assertEquals("42", vm.state.value.tags.single().tagId)
    }

    @Test fun `edit without changes closes without asking the engine`() {
        val original = repository.seed("people")
        val vm = viewModel()
        vm.startEdit(original)
        vm.saveEditor()
        assertNull(vm.state.value.editor)
        assertEquals(0, repository.updates)
    }

    @Test fun `edit of a tag deleted elsewhere shows not found and refreshes`() {
        val original = repository.seed("people")
        val vm = viewModel()
        repository.stored.clear()
        vm.startEdit(original)
        vm.setName("persons")
        vm.saveEditor()
        assertEquals(HiddenTagError.NotFound, vm.state.value.editor!!.error)
        assertTrue(vm.state.value.tags.isEmpty())
    }

    // Toggle -----------------------------------------------------------------------------------------

    @Test fun `toggle turns one tag off without deleting it`() {
        val tag = repository.seed("people")
        val vm = viewModel()
        vm.setTagEnabled(tag, false)
        assertFalse(vm.state.value.tags.single().enabled)
        assertFalse(repository.stored.single().enabled)
    }

    @Test fun `toggle failure rolls back and reports`() = runTest(dispatcher) {
        val tag = repository.seed("people")
        val vm = viewModel()
        repository.failNext = ErrorKind.DatabaseFailure
        vm.setTagEnabled(tag, false)
        assertTrue(vm.state.value.tags.single().enabled)
        assertEquals(HiddenTagsEvent.Failed(HiddenTagError.Failed), vm.events.first())
    }

    // Delete and undo --------------------------------------------------------------------------------

    @Test fun `delete then undo puts the tag back`() = runTest(dispatcher) {
        val tag = repository.seed("people", providerId = "wallhaven", tagId = "7")
        repository.seed("anime")
        val vm = viewModel()
        vm.delete(tag)
        assertEquals(listOf("anime"), vm.state.value.tags.map { it.name })
        val event = vm.events.first() as HiddenTagsEvent.Deleted
        assertEquals(tag, event.tag)

        vm.undoDelete(event.tag)
        val restored = vm.state.value.tags.last()
        assertEquals("people", restored.name)
        assertEquals("wallhaven", restored.providerId)
        assertEquals("7", restored.tagId)
        assertEquals(2, repository.stored.size)
    }

    @Test fun `delete failure reports and reloads the list`() = runTest(dispatcher) {
        val tag = repository.seed("people")
        val vm = viewModel()
        repository.failNext = ErrorKind.DatabaseFailure
        vm.delete(tag)
        assertEquals(HiddenTagsEvent.Failed(HiddenTagError.Failed), vm.events.first())
        assertEquals(listOf("people"), vm.state.value.tags.map { it.name })
    }

    @Test fun `undo failure is reported`() = runTest(dispatcher) {
        val tag = repository.seed("people")
        val vm = viewModel()
        vm.delete(tag)
        val deleted = (vm.events.first() as HiddenTagsEvent.Deleted).tag
        repository.seed("people") // re-added meanwhile
        vm.undoDelete(deleted)
        assertEquals(HiddenTagsEvent.Failed(HiddenTagError.Duplicate), vm.events.first())
    }

    // Clear all --------------------------------------------------------------------------------------

    @Test fun `clear all asks first and reports how many were removed`() = runTest(dispatcher) {
        repository.seed("people")
        repository.seed("anime")
        repository.seed("text")
        val vm = viewModel()
        vm.confirmClear()
        assertEquals("no clear without confirmation", 3, repository.stored.size)

        vm.requestClear()
        assertTrue(vm.state.value.confirmClear)
        vm.confirmClear()
        assertFalse(vm.state.value.confirmClear)
        assertTrue(vm.state.value.tags.isEmpty())
        assertTrue(repository.stored.isEmpty())
        assertEquals(HiddenTagsEvent.Cleared(3), vm.events.first())
    }

    @Test fun `clear all is not offered on an empty list`() {
        val vm = viewModel()
        vm.requestClear()
        assertFalse(vm.state.value.confirmClear)
    }

    @Test fun `clear failure reports and keeps the list`() = runTest(dispatcher) {
        repository.seed("people")
        val vm = viewModel()
        vm.requestClear()
        repository.failNext = ErrorKind.DatabaseFailure
        vm.confirmClear()
        assertEquals(HiddenTagsEvent.Failed(HiddenTagError.Failed), vm.events.first())
        assertEquals(1, vm.state.value.tags.size)
    }

    // Master switch ----------------------------------------------------------------------------------

    @Test fun `master switch is stored`() {
        val vm = viewModel()
        vm.setEnabled(false)
        assertFalse(vm.state.value.enabled)
        assertFalse(repository.enabled)
        vm.setEnabled(true)
        assertTrue(repository.enabled)
    }

    @Test fun `master switch failure rolls back and reports`() = runTest(dispatcher) {
        val vm = viewModel()
        repository.failNext = ErrorKind.DatabaseFailure
        vm.setEnabled(false)
        assertTrue(vm.state.value.enabled)
        assertTrue(repository.enabled)
        assertEquals(HiddenTagsEvent.Failed(HiddenTagError.Failed), vm.events.first())
    }

    // Fixtures ---------------------------------------------------------------------------------------

    private fun descriptor(id: String, name: String, exclusion: FilterSupport) = ProviderDescriptor(
        id = id,
        displayName = name,
        websiteUrl = "https://example.org",
        auth = AuthMode.None,
        capabilities = Capabilities(
            textSearch = true, tagFilters = true, uploaderFilter = false, tagIdFilter = false, similar = false,
            fileTypes = emptyList(), categories = emptyList(), defaultCategories = emptyList(), ratings = emptyList(),
            sorts = listOf(SortKey.DateAdded), defaultSort = SortKey.DateAdded, sortOrder = false, timeRanges = emptyList(),
            seededRandom = false, minResolution = false, exactResolutions = false, ratios = false,
            orientation = FilterSupport.Unsupported, colorPalette = emptyList(), fitScreen = FilterSupport.Unsupported,
            pagination = PaginationKind.Page, pageSize = 24, tagExclusion = exclusion,
        ),
    )
}

/** In-memory [HiddenTagsRepository] with the engine's rules. */
private class FakeHiddenTagsRepository : HiddenTagsRepository {
    val stored = mutableListOf<HiddenTag>()
    var enabled = true
    var updates = 0

    /** The next call fails with this kind, once. */
    var failNext: ErrorKind? = null

    private var nextId = 1L
    private var clock = 1L
    private val changes = MutableStateFlow(0L)
    override val revision: StateFlow<Long> = changes

    fun seed(name: String, providerId: String? = null, tagId: String? = null): HiddenTag =
        HiddenTag(nextId++, name, normalizeTag(name), providerId, tagId, enabled = true, createdAt = clock++).also { stored += it }

    private fun maybeFail() {
        failNext?.let {
            failNext = null
            throw BridgeException(it)
        }
    }

    private fun changed() {
        changes.value += 1
    }

    override suspend fun list(): List<HiddenTag> {
        maybeFail()
        return stored.sortedBy { it.createdAt }
    }

    override suspend fun add(draft: HiddenTagDraft): HiddenTag {
        maybeFail()
        val normalized = normalizeTag(draft.name)
        if (normalized.isEmpty()) throw BridgeException(ErrorKind.InvalidInput)
        if (stored.size >= HIDDEN_TAGS_MAX) throw BridgeException(ErrorKind.InvalidInput)
        if (stored.any { it.normalized == normalized && it.providerId == draft.providerId }) throw BridgeException(ErrorKind.AlreadyExists)
        val tag = HiddenTag(nextId++, draft.name, normalized, draft.providerId, draft.tagId, draft.enabled, clock++)
        stored += tag
        changed()
        return tag
    }

    override suspend fun update(id: Long, draft: HiddenTagDraft): HiddenTag {
        maybeFail()
        updates++
        val old = stored.firstOrNull { it.id == id } ?: throw BridgeException(ErrorKind.NotFound)
        val normalized = normalizeTag(draft.name)
        if (stored.any { it.id != id && it.normalized == normalized && it.providerId == draft.providerId }) {
            throw BridgeException(ErrorKind.AlreadyExists)
        }
        val tag = old.copy(name = draft.name, normalized = normalized, providerId = draft.providerId, tagId = draft.tagId, enabled = draft.enabled)
        stored[stored.indexOf(old)] = tag
        changed()
        return tag
    }

    override suspend fun delete(id: Long): HiddenTag {
        maybeFail()
        val old = stored.firstOrNull { it.id == id } ?: throw BridgeException(ErrorKind.NotFound)
        stored.remove(old)
        changed()
        return old
    }

    override suspend fun restore(tag: HiddenTag): HiddenTag = add(HiddenTagDraft(tag.name, tag.providerId, tag.tagId, tag.enabled))

    override suspend fun clear(): Int {
        maybeFail()
        val count = stored.size
        stored.clear()
        changed()
        return count
    }

    override suspend fun isEnabled(): Boolean {
        maybeFail()
        return enabled
    }

    override suspend fun setEnabled(enabled: Boolean) {
        maybeFail()
        this.enabled = enabled
        changed()
    }
}
