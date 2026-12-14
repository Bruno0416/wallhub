package io.github.bruno0416.app.features.collections

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.Folder
import io.github.bruno0416.app.core.model.LibraryItem
import io.github.bruno0416.app.core.model.LibrarySort
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.features.collections.domain.CollectionsRepository
import io.github.bruno0416.app.features.collections.presentation.state.AddToCollectionViewModel
import io.github.bruno0416.app.features.collections.presentation.state.CollectionDetailEvent
import io.github.bruno0416.app.features.collections.presentation.state.CollectionDetailViewModel
import io.github.bruno0416.app.features.collections.presentation.state.CollectionsViewModel
import io.github.bruno0416.app.features.collections.presentation.state.NameError
import io.github.bruno0416.app.features.library.FakePreferences
import io.github.bruno0416.app.features.library.LibraryMainDispatcherRule
import io.github.bruno0416.app.core.providers.ProviderNameSource
import io.github.bruno0416.app.features.library.testSummary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** In-memory collections with the engine's name rules (non-empty, at most 40, unique ignoring case). */
class FakeCollections : CollectionsRepository {
    val folders = mutableListOf<Folder>()
    val members = mutableMapOf<Long, MutableList<LibraryItem>>()
    var failNext: ErrorKind? = null
    private var nextId = 1L

    private fun check() {
        failNext?.let { failNext = null; throw BridgeException(it) }
    }

    private fun validate(name: String, ignoring: Long? = null) {
        if (name.isBlank() || name.length > 40) throw BridgeException(ErrorKind.InvalidInput)
        if (folders.any { it.id != ignoring && it.name.equals(name, ignoreCase = true) }) throw BridgeException(ErrorKind.AlreadyExists)
    }

    private fun refresh(id: Long) {
        val index = folders.indexOfFirst { it.id == id }
        folders[index] = folders[index].copy(itemCount = members[id].orEmpty().size)
    }

    override suspend fun collections(): List<Folder> = check().let { folders.toList() }

    override suspend fun create(name: String): Folder {
        check(); validate(name)
        return Folder(nextId++, name, 0, emptyList(), 0, 0).also { folders += it; members[it.id] = mutableListOf() }
    }

    override suspend fun rename(id: Long, name: String): Folder {
        check(); validate(name, ignoring = id)
        val index = folders.indexOfFirst { it.id == id }
        if (index < 0) throw BridgeException(ErrorKind.NotFound)
        folders[index] = folders[index].copy(name = name)
        return folders[index]
    }

    override suspend fun delete(id: Long) {
        check(); folders.removeAll { it.id == id }; members.remove(id)
    }

    override suspend fun items(id: Long, sort: LibrarySort, offset: Int, limit: Int): List<LibraryItem> =
        check().let { members[id].orEmpty().drop(offset).take(limit) }

    override suspend fun add(id: Long, summary: WallpaperSummary) {
        check(); members.getValue(id) += LibraryItem(summary, false, 0); refresh(id)
    }

    override suspend fun remove(id: Long, key: WallpaperKey) {
        check(); members.getValue(id).removeAll { it.summary.key == key }; refresh(id)
    }

    override suspend fun containing(key: WallpaperKey): List<Long> =
        members.filterValues { list -> list.any { it.summary.key == key } }.keys.toList()

    override suspend fun setFavorite(summary: WallpaperSummary, favorite: Boolean): Boolean = favorite
}

class CollectionsViewModelTest {
    @get:Rule val dispatcher = LibraryMainDispatcherRule()

    @Test
    fun createAddsTheCollectionAndClosesTheDialog() = runTest {
        val repo = FakeCollections()
        val vm = CollectionsViewModel(repo)
        vm.startCreate()
        vm.editName("Lock screen")
        vm.submitForm()
        assertNull(vm.state.value.form)
        assertEquals(listOf("Lock screen"), vm.state.value.collections.map { it.name })
    }

    @Test
    fun invalidAndDuplicateNamesStayInlineWithTheMappedError() = runTest {
        val repo = FakeCollections()
        val vm = CollectionsViewModel(repo)
        vm.startCreate(); vm.editName("Greens"); vm.submitForm()

        vm.startCreate(); vm.editName("greens"); vm.submitForm()
        assertEquals(NameError.AlreadyExists, vm.state.value.form?.error)

        vm.editName("x".repeat(41))
        assertNull(vm.state.value.form?.error)
        vm.submitForm()
        assertEquals(NameError.Invalid, vm.state.value.form?.error)
        assertEquals(1, vm.state.value.collections.size)
    }

    @Test
    fun otherFailuresMapToAGenericNameError() = runTest {
        val repo = FakeCollections()
        val vm = CollectionsViewModel(repo)
        vm.startCreate(); vm.editName("Night")
        repo.failNext = ErrorKind.DatabaseFailure
        vm.submitForm()
        assertEquals(NameError.Failed, vm.state.value.form?.error)
    }

    @Test
    fun renameKeepsTheIdAndRejectsAnExistingName() = runTest {
        val repo = FakeCollections()
        val vm = CollectionsViewModel(repo)
        vm.startCreate(); vm.editName("A"); vm.submitForm()
        vm.startCreate(); vm.editName("B"); vm.submitForm()
        val a = vm.state.value.collections.first { it.name == "A" }
        vm.startRename(a)
        assertTrue(vm.state.value.form!!.isRename)
        vm.editName("B"); vm.submitForm()
        assertEquals(NameError.AlreadyExists, vm.state.value.form?.error)
        vm.editName("Alpha"); vm.submitForm()
        assertNull(vm.state.value.form)
        assertEquals(setOf("Alpha", "B"), vm.state.value.collections.map { it.name }.toSet())
    }

    @Test
    fun deleteRequiresConfirmationAndRemovesOnlyTheCollection() = runTest {
        val repo = FakeCollections()
        val vm = CollectionsViewModel(repo)
        vm.startCreate(); vm.editName("Gone"); vm.submitForm()
        val folder = vm.state.value.collections.single()
        vm.askDelete(folder)
        assertEquals(folder, vm.state.value.deleting)
        assertEquals(1, repo.folders.size)
        vm.confirmDelete()
        assertTrue(vm.state.value.collections.isEmpty())
        assertNull(vm.state.value.deleting)
    }

    @Test
    fun blankNamesCannotBeSubmitted() = runTest {
        val vm = CollectionsViewModel(FakeCollections())
        vm.startCreate(); vm.editName("   ")
        assertTrue(!vm.state.value.form!!.canSubmit)
    }
}

class CollectionDetailViewModelTest {
    @get:Rule val dispatcher = LibraryMainDispatcherRule()

    private val names = ProviderNameSource { mapOf("wallhaven" to "Wallhaven") }

    private suspend fun seeded(): Pair<FakeCollections, Long> {
        val repo = FakeCollections()
        val folder = repo.create("Night skies")
        repo.add(folder.id, testSummary("a")); repo.add(folder.id, testSummary("b"))
        return repo to folder.id
    }

    @Test
    fun sequenceMirrorsTheGridAndRevealEmitsTheItemIndex() = runTest {
        val (repo, id) = seeded()
        val vm = CollectionDetailViewModel(id, "Night skies", repo, names, FakePreferences())

        assertEquals(vm.state.value.items.map { it.summary }, vm.sequence.snapshot.value.items)
        assertEquals(io.github.bruno0416.app.shared.sequence.SequencePaging.End, vm.sequence.snapshot.value.paging)
        vm.sequence.loadMore()
        vm.sequence.reveal(WallpaperKey("wallhaven", "b"))
        assertEquals(1, vm.revealRequests.first())
    }

    @Test
    fun removeItemOffersUndoAndUndoPutsItBack() = runTest {
        val (repo, id) = seeded()
        val vm = CollectionDetailViewModel(id, "Night skies", repo, names, FakePreferences())
        val item = vm.state.value.items[0]
        vm.removeItem(item)
        assertEquals(1, vm.state.value.items.size)
        assertTrue(vm.events.first() is CollectionDetailEvent.Removed)
        vm.undoRemove()
        assertEquals(listOf("a", "b"), vm.state.value.items.map { it.summary.key.externalId })
        assertEquals(2, repo.members.getValue(id).size)
    }

    @Test
    fun renameUpdatesTheTitleAndMapsErrors() = runTest {
        val (repo, id) = seeded()
        repo.create("Taken")
        val vm = CollectionDetailViewModel(id, "Night skies", repo, names, FakePreferences())
        vm.startRename(); vm.editName("taken"); vm.submitRename()
        assertEquals(NameError.AlreadyExists, vm.state.value.form?.error)
        vm.editName("Dusk"); vm.submitRename()
        assertEquals("Dusk", vm.state.value.name)
        assertNull(vm.state.value.form)
    }

    @Test
    fun deleteEmitsDeletedAfterConfirmation() = runTest {
        val (repo, id) = seeded()
        val vm = CollectionDetailViewModel(id, "Night skies", repo, names, FakePreferences())
        vm.askDelete()
        assertTrue(vm.state.value.confirmDelete)
        vm.confirmDelete()
        assertEquals(CollectionDetailEvent.Deleted, vm.events.first())
        assertTrue(repo.folders.isEmpty())
    }
}

class AddToCollectionViewModelTest {
    @get:Rule val dispatcher = LibraryMainDispatcherRule()

    @Test
    fun checkmarksComeFromFoldersContainingAndToggleAddsAndRemoves() = runTest {
        val repo = FakeCollections()
        val one = repo.create("One"); val two = repo.create("Two")
        val summary = testSummary("w1")
        repo.add(one.id, summary)
        val vm = AddToCollectionViewModel(summary, repo)
        assertEquals(setOf(one.id), vm.state.value.memberOf)

        vm.toggle(vm.state.value.collections.first { it.id == two.id })
        assertEquals(setOf(one.id, two.id), vm.state.value.memberOf)
        assertEquals(1, repo.members.getValue(two.id).size)

        vm.toggle(vm.state.value.collections.first { it.id == one.id })
        assertEquals(setOf(two.id), vm.state.value.memberOf)
        assertTrue(repo.members.getValue(one.id).isEmpty())
    }

    @Test
    fun failedToggleRevertsTheCheckmark() = runTest {
        val repo = FakeCollections()
        val one = repo.create("One")
        val vm = AddToCollectionViewModel(testSummary("w1"), repo)
        repo.failNext = ErrorKind.DatabaseFailure
        vm.toggle(vm.state.value.collections.single { it.id == one.id })
        assertTrue(vm.state.value.memberOf.isEmpty())
    }

    @Test
    fun inlineCreateMakesTheCollectionAndAddsTheWallpaper() = runTest {
        val repo = FakeCollections()
        val summary = testSummary("w1")
        val vm = AddToCollectionViewModel(summary, repo)
        vm.startCreate(); vm.editName("Phone"); vm.submitCreate()
        val created = vm.state.value.collections.single()
        assertEquals("Phone", created.name)
        assertEquals(setOf(created.id), vm.state.value.memberOf)
        assertNotNull(repo.members.getValue(created.id).singleOrNull())
        assertNull(vm.state.value.form)
    }

    @Test
    fun inlineCreateShowsEngineValidation() = runTest {
        val repo = FakeCollections()
        repo.create("Phone")
        val vm = AddToCollectionViewModel(testSummary("w1"), repo)
        vm.startCreate(); vm.editName("phone"); vm.submitCreate()
        assertEquals(NameError.AlreadyExists, vm.state.value.form?.error)
    }
}
