package io.github.bruno0416.app.features.downloads

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.DownloadState
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.downloads.DownloadGroup
import io.github.bruno0416.app.features.downloads.presentation.state.DownloadsEvent
import io.github.bruno0416.app.features.downloads.presentation.state.DownloadsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import io.github.bruno0416.app.core.model.WallpaperKey

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadsViewModelTest {
    private val repository = FakeDownloadsRepository()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val favourites = FakeDownloadFavourites()

    /** The test records come from Wallhaven, which may save again. */
    private fun newViewModel(): DownloadsViewModel =
        DownloadsViewModel(repository, favourites, permissions = { setOf("wallhaven") })

    /** Keeps the WhileSubscribed state flow active for the duration of a test. */
    private fun DownloadsViewModel.observe(scope: kotlinx.coroutines.CoroutineScope) = state.launchIn(scope)

    @Test
    fun `starts loading then shows the empty state`() = runTest(UnconfinedTestDispatcher()) {
        val vm = newViewModel()
        vm.observe(backgroundScope)

        assertFalse(vm.state.value.loading)
        assertTrue(vm.state.value.isEmpty)
    }

    @Test
    fun `provider display names reach the state for the rows`() = runTest(UnconfinedTestDispatcher()) {
        val names = mapOf("alpha-coders" to "Alpha Coders", "nasa-svs" to "NASA SVS")
        val vm = DownloadsViewModel(repository, favourites, providerNames = { names })
        vm.observe(backgroundScope)

        assertEquals(names, vm.state.value.providerNames)
    }

    @Test
    fun `a failed load shows the error and reload recovers`() = runTest(UnconfinedTestDispatcher()) {
        repository.loadFailure = BridgeException(ErrorKind.DatabaseFailure)
        val vm = newViewModel()
        vm.observe(backgroundScope)
        assertTrue(vm.state.value.loadFailed)

        repository.loadFailure = null
        vm.load()

        assertFalse(vm.state.value.loadFailed)
        assertTrue(vm.state.value.isEmpty)
    }

    @Test
    fun `records are grouped for the list`() = runTest(UnconfinedTestDispatcher()) {
        repository.put(record(1, DownloadState.Completed))
        repository.put(record(2, DownloadState.Running, total = 10))
        repository.put(record(3, DownloadState.Failed, error = ErrorKind.Offline))
        val vm = newViewModel()
        vm.observe(backgroundScope)

        assertEquals(
            listOf(DownloadGroup.InProgress, DownloadGroup.NeedsAttention, DownloadGroup.Done),
            vm.state.value.groups.keys.toList(),
        )
    }

    @Test
    fun `cancel and retry call the repository`() = runTest(UnconfinedTestDispatcher()) {
        repository.put(record(1, DownloadState.Running, total = 10))
        repository.put(record(2, DownloadState.Failed, error = ErrorKind.Timeout))
        val vm = newViewModel()
        vm.observe(backgroundScope)

        vm.cancel(record(1, DownloadState.Running))
        vm.retry(record(2, DownloadState.Failed))

        assertEquals(listOf(1L), repository.cancelled)
        assertEquals(listOf(2L), repository.retried)
    }

    @Test
    fun `a retired provider's verified file the engine can still publish offers retry only`() = runTest(UnconfinedTestDispatcher()) {
        val verified = record(6, DownloadState.Failed).let {
            it.copy(summary = it.summary.copy(key = WallpaperKey("nasa-svs", "n1")), retryable = true)
        }
        repository.put(verified)
        val vm = DownloadsViewModel(repository, favourites, permissions = { setOf("wallhaven") })
        vm.observe(backgroundScope)

        assertTrue(vm.state.value.canRetry(verified))
        assertFalse(vm.state.value.canSaveAgain(verified)) // never "download again" from a retired source
        vm.retry(verified)
        vm.downloadAgain(verified)
        assertEquals(listOf(6L), repository.retried)
        assertTrue(repository.started.isEmpty())
    }

    @Test
    fun `a provider that may not save again gets no retry or download again`() = runTest(UnconfinedTestDispatcher()) {
        val retired = record(3, DownloadState.Failed).let { it.copy(summary = it.summary.copy(key = WallpaperKey("calyxos", "c1"))) }
        val missing = record(4, DownloadState.Missing).let { it.copy(summary = it.summary.copy(key = WallpaperKey("calyxos", "c2"))) }
        repository.put(retired)
        repository.put(missing)
        repository.put(record(5, DownloadState.Failed, externalId = "ok"))
        val vm = DownloadsViewModel(repository, favourites, permissions = { setOf("wallhaven") })
        vm.observe(backgroundScope)

        assertFalse(vm.state.value.canSaveAgain(retired))
        assertTrue(vm.state.value.canSaveAgain(record(5, DownloadState.Failed, externalId = "ok")))
        vm.retry(retired)
        vm.downloadAgain(missing)
        assertTrue(repository.retried.isEmpty())
        assertTrue(repository.started.isEmpty())

        vm.retry(record(5, DownloadState.Failed, externalId = "ok"))
        assertEquals(listOf(5L), repository.retried)
    }

    @Test
    fun `known permissions let an authorised provider save again`() = runTest(UnconfinedTestDispatcher()) {
        val vm = newViewModel()
        vm.observe(backgroundScope)
        assertTrue(vm.state.value.canSaveAgain(record(1, DownloadState.Failed)))
    }

    @Test
    fun `unknown permissions offer no retry or download again`() = runTest(UnconfinedTestDispatcher()) {
        repository.put(record(1, DownloadState.Failed))
        val vm = DownloadsViewModel(repository, favourites)
        vm.observe(backgroundScope)

        assertFalse(vm.state.value.canSaveAgain(record(1, DownloadState.Failed)))
        vm.retry(record(1, DownloadState.Failed))
        assertTrue(repository.retried.isEmpty())
    }

    @Test
    fun `a failed permission read offers no retry or download again`() = runTest(UnconfinedTestDispatcher()) {
        repository.put(record(2, DownloadState.Missing))
        val vm = DownloadsViewModel(repository, favourites, permissions = { throw BridgeException(ErrorKind.Unexpected) })
        vm.observe(backgroundScope)

        assertFalse(vm.state.value.canSaveAgain(record(2, DownloadState.Missing)))
        vm.downloadAgain(record(2, DownloadState.Missing))
        assertTrue(repository.started.isEmpty())
    }

    @Test
    fun `an engine error on an action becomes an event`() = runTest(UnconfinedTestDispatcher()) {
        repository.put(record(2, DownloadState.Missing))
        repository.startFailure = BridgeException(ErrorKind.InsufficientSpace)
        val vm = newViewModel()
        vm.observe(backgroundScope)

        vm.downloadAgain(record(2, DownloadState.Missing))

        assertEquals(DownloadsEvent.Failed(ErrorKind.InsufficientSpace), withTimeout(2_000) { vm.events.first() })
    }

    @Test
    fun `removing a completed download asks first, other states remove directly`() = runTest(UnconfinedTestDispatcher()) {
        val done = record(1, DownloadState.Completed, uri = "content://media/1")
        val failed = record(2, DownloadState.Failed)
        repository.put(done)
        repository.put(failed)
        val vm = newViewModel()
        vm.observe(backgroundScope)

        vm.requestRemove(done)
        assertEquals(done, vm.state.value.removeDialogFor)
        assertTrue(repository.removed.isEmpty())

        vm.dismissDialog()
        assertNull(vm.state.value.removeDialogFor)

        vm.requestRemove(failed)
        assertEquals(listOf(2L), repository.removed)
        assertNull(vm.state.value.removeDialogFor)
    }

    @Test
    fun `remove from list keeps the file and delete file removes it`() = runTest(UnconfinedTestDispatcher()) {
        val done = record(1, DownloadState.Completed, uri = "content://media/1")
        repository.put(done)
        val vm = newViewModel()
        vm.observe(backgroundScope)
        vm.requestRemove(done)

        vm.removeFromList(done)
        assertEquals(listOf(1L), repository.removed)
        assertNull(vm.state.value.removeDialogFor)
        assertEquals(DownloadsEvent.Removed, withTimeout(2_000) { vm.events.first() })
    }

    @Test
    fun `delete file reports success and refusal`() = runTest(UnconfinedTestDispatcher()) {
        val done = record(1, DownloadState.Completed, uri = "content://media/1")
        repository.put(done)
        val vm = newViewModel()
        vm.observe(backgroundScope)

        vm.deleteFile(done)
        assertEquals(DownloadsEvent.FileDeleted, withTimeout(2_000) { vm.events.first() })

        repository.put(done)
        repository.deleteOutcome = io.github.bruno0416.app.core.downloads.DeleteFileOutcome.Denied
        vm.deleteFile(done)
        assertEquals(DownloadsEvent.DeleteFailed, withTimeout(2_000) { vm.events.first() })
    }

    @Test
    fun `consent result removes the record only when granted`() = runTest(UnconfinedTestDispatcher()) {
        val done = record(1, DownloadState.Completed, uri = "content://media/1")
        repository.put(done)
        val vm = newViewModel()
        vm.observe(backgroundScope)

        vm.onConsentResult(done, granted = false)
        assertTrue(repository.removed.isEmpty())

        vm.onConsentResult(done, granted = true)
        assertEquals(listOf(1L), repository.removed)
    }

    @Test
    fun `opening a missing file raises the open failed event`() = runTest(UnconfinedTestDispatcher()) {
        val done = record(1, DownloadState.Completed, uri = "content://media/1")
        repository.put(done)
        repository.openResult = io.github.bruno0416.app.core.downloads.OpenResult.Missing
        val vm = newViewModel()
        vm.observe(backgroundScope)

        vm.open(done)

        assertEquals(DownloadsEvent.OpenFailed, withTimeout(2_000) { vm.events.first() })
    }

    @Test
    fun `a favourite toggled from the menu updates the state and rolls back on failure`() = runTest(UnconfinedTestDispatcher()) {
        val vm = newViewModel()
        vm.observe(backgroundScope)
        val item = summary("a")

        vm.toggleFavourite(item)
        assertTrue(item.key in vm.state.value.favourites)
        assertEquals(listOf(true), favourites.setCalls)

        favourites.failure = BridgeException(ErrorKind.DatabaseFailure)
        vm.toggleFavourite(item)
        assertTrue(item.key in vm.state.value.favourites) // unchanged: the removal failed and rolled back
        assertEquals(DownloadsEvent.Failed(ErrorKind.DatabaseFailure), withTimeout(2_000) { vm.events.first() })
    }

    @Test
    fun `sequence lists every record once in on-screen order and has nothing to load`() = runTest(UnconfinedTestDispatcher()) {
        repository.put(record(1, DownloadState.Completed))
        repository.put(record(2, DownloadState.Running, total = 10))
        repository.put(record(3, DownloadState.Failed, error = ErrorKind.Offline))
        val vm = newViewModel()
        vm.observe(backgroundScope)

        val snapshot = vm.sequence.snapshot.value
        assertEquals(vm.state.value.groups.values.flatten().map { it.summary }.distinctBy { it.key }, snapshot.items)
        assertEquals(io.github.bruno0416.app.shared.sequence.SequencePaging.End, snapshot.paging)
        vm.sequence.loadMore()
        vm.sequence.retry()
        vm.sequence.reveal(snapshot.items.first().key)
        assertEquals(snapshot, vm.sequence.snapshot.value)
    }
}

class FakeDownloadFavourites : io.github.bruno0416.app.features.downloads.domain.DownloadFavourites {
    val stored = mutableSetOf<io.github.bruno0416.app.core.model.WallpaperKey>()
    val setCalls = mutableListOf<Boolean>()
    var failure: BridgeException? = null

    override suspend fun keys() = stored.toSet()

    override suspend fun set(summary: io.github.bruno0416.app.core.model.WallpaperSummary, favourite: Boolean): Boolean {
        failure?.let { throw it }
        setCalls += favourite
        if (favourite) stored += summary.key else stored -= summary.key
        return favourite
    }
}
