package io.github.bruno0416.app.features.downloads

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.bridge.BridgeJson
import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.bridge.FakeEngineClient
import io.github.bruno0416.app.core.model.DownloadEvent
import io.github.bruno0416.app.core.model.DownloadEventKind
import io.github.bruno0416.app.core.model.DownloadRecord
import io.github.bruno0416.app.core.model.DownloadState
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.platform.DeleteResult
import io.github.bruno0416.app.features.downloads.data.EngineDownloadsRepository
import io.github.bruno0416.app.core.downloads.DeleteFileOutcome
import io.github.bruno0416.app.core.downloads.OpenResult
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineDownloadsRepositoryTest {
    private val client = FakeEngineClient()
    private val publisher = FakeMediaStorePublisher()
    private val repository = EngineDownloadsRepository({ EngineApi(client) }, client.events, publisher)

    private fun json(record: DownloadRecord): JsonElement = BridgeJson.encodeToJsonElement(DownloadRecord.serializer(), record)

    private fun list(vararg records: DownloadRecord) {
        client.respond("downloads_list", BridgeJson.encodeToJsonElement(ListSerializer(DownloadRecord.serializer()), records.toList()))
    }

    private fun event(kind: DownloadEventKind, id: Long, done: Long = 0, total: Long? = null, record: DownloadRecord? = null) =
        DownloadEvent(kind, id, done, total, record)

    @Test
    fun `load fills the list newest first`() = runBlocking {
        list(record(1), record(3), record(2))

        repository.load()

        assertEquals(listOf(3L, 2L, 1L), repository.records.value!!.map { it.id })
    }

    @Test
    fun `progress events update bytes and changed events replace the record`() = runBlocking {
        list(record(1, DownloadState.Running, total = 1000))
        repository.load()

        repository.onEvent(event(DownloadEventKind.Progress, 1, done = 620, total = 1000))
        val running = repository.records.value!!.single()
        assertEquals(620L, running.bytesDone)

        repository.onEvent(event(DownloadEventKind.Changed, 1, record = record(1, DownloadState.AwaitingCommit, done = 1000, total = 1000)))
        assertEquals(DownloadState.AwaitingCommit, repository.records.value!!.single().state)
    }

    @Test
    fun `ready to commit events reach the commit stream`() = runBlocking {
        val received = async(start = CoroutineStart.UNDISPATCHED) { repository.commitRequests.first() }

        repository.onEvent(DownloadEvent(DownloadEventKind.ReadyToCommit, 4, 10, 10, commit = commitRequest(4)))

        assertEquals(4L, withTimeout(2_000) { received.await() }.downloadId)
    }

    @Test
    fun `start inserts the record the engine returned`() = runBlocking {
        list()
        client.respond("download_start", json(record(5, DownloadState.Queued)))

        val started = repository.start(summary("abc123"))

        assertEquals(5L, started.id)
        assertEquals(listOf(5L), repository.records.value!!.map { it.id })
    }

    @Test
    fun `a start answer never overwrites a newer state already delivered by events`() = runBlocking {
        // Offline, the engine fails the transfer before download_start returns: the Failed event
        // is applied first and the Queued answer must not bring the record back to Waiting.
        list()
        repository.load()
        repository.onEvent(event(DownloadEventKind.Changed, 5, record = record(5, DownloadState.Failed, error = ErrorKind.Offline, updated = 12)))
        client.respond("download_start", json(record(5, DownloadState.Queued, updated = 10)))

        repository.start(summary("abc123"))

        val stored = repository.records.value!!.single()
        assertEquals(DownloadState.Failed, stored.state)
        assertEquals(ErrorKind.Offline, stored.error)
    }

    @Test
    fun `duplicate policy skip returns the existing completed record untouched`() = runBlocking {
        val existing = record(2, DownloadState.Completed, uri = "content://media/1")
        list(existing)
        client.respond("download_start", json(existing))
        repository.load()

        val result = repository.start(summary("abc123"))

        assertEquals(DownloadState.Completed, result.state)
        assertEquals(1, repository.records.value!!.size)
    }

    @Test
    fun `cancel calls the engine and reloads`() = runBlocking {
        list(record(1, DownloadState.Running))
        repository.load()
        client.respond("download_cancel", JsonNull)
        list(record(1, DownloadState.Cancelled))

        repository.cancel(1)

        assertEquals(1, client.payloadsOf("download_cancel").size)
        assertEquals(DownloadState.Cancelled, repository.records.value!!.single().state)
    }

    @Test
    fun `retry returns the requeued record`() = runBlocking {
        list(record(1, DownloadState.Failed, error = ErrorKind.Offline))
        repository.load()
        client.respond("download_retry", json(record(1, DownloadState.Queued, updated = 2)))

        repository.retry(1)

        assertEquals(DownloadState.Queued, repository.records.value!!.single().state)
        assertNull(repository.records.value!!.single().error)
    }

    @Test
    fun `opening a file that no longer exists marks the record missing`() = runBlocking {
        val completed = record(1, DownloadState.Completed, uri = "content://media/gone")
        list(completed)
        repository.load()
        client.respond("download_mark_missing", json(completed.copy(state = DownloadState.Missing)))

        val result = repository.open(completed)

        assertEquals(OpenResult.Missing, result)
        assertEquals(DownloadState.Missing, repository.records.value!!.single().state)
        assertTrue(publisher.opened.isEmpty())
    }

    @Test
    fun `opening an existing file starts the viewer and reports no app when none can handle it`() = runBlocking {
        val completed = record(1, DownloadState.Completed, uri = "content://media/1")
        publisher.existing += "content://media/1"
        list(completed)
        repository.load()

        assertEquals(OpenResult.Opened, repository.open(completed))
        publisher.canOpen = false
        assertEquals(OpenResult.NoApp, repository.open(completed))
    }

    @Test
    fun `refresh missing marks only the vanished completed downloads`() = runBlocking {
        val kept = record(1, DownloadState.Completed, externalId = "a", uri = "content://media/kept")
        val gone = record(2, DownloadState.Completed, externalId = "b", uri = "content://media/gone")
        publisher.existing += "content://media/kept"
        list(kept, gone)
        client.respond("download_mark_missing", json(gone.copy(state = DownloadState.Missing)))
        repository.load()

        repository.refreshMissing()

        val byId = repository.records.value!!.associateBy { it.id }
        assertEquals(DownloadState.Completed, byId[1]!!.state)
        assertEquals(DownloadState.Missing, byId[2]!!.state)
        assertEquals(1, client.payloadsOf("download_mark_missing").size)
    }

    @Test
    fun `delete file removes the record when the gallery file is gone or deleted`() = runBlocking {
        val completed = record(1, DownloadState.Completed, uri = "content://media/1")
        list(completed)
        repository.load()
        client.respond("download_remove_record", JsonNull)

        assertEquals(DeleteFileOutcome.Deleted, repository.deleteFile(completed))

        assertEquals(listOf("content://media/1"), publisher.deleted)
        assertTrue(repository.records.value!!.isEmpty())
    }

    @Test
    fun `a refused delete keeps the record`() = runBlocking {
        val completed = record(1, DownloadState.Completed, uri = "content://media/1")
        list(completed)
        repository.load()
        publisher.deleteResult = DeleteResult.Denied

        assertEquals(DeleteFileOutcome.Denied, repository.deleteFile(completed))

        assertEquals(1, repository.records.value!!.size)
    }

    @Test
    fun `commit done and failed update the record from the engine answer`() = runBlocking {
        list(record(1, DownloadState.AwaitingCommit))
        repository.load()
        client.respond("download_commit_done", json(record(1, DownloadState.Completed, uri = "content://media/9", updated = 2)))

        repository.commitDone(1, "content://media/9")
        assertEquals("content://media/9", repository.records.value!!.single().contentUri)

        client.respond("download_commit_failed", json(record(1, DownloadState.Failed, error = ErrorKind.StorageFailure, updated = 3)))
        repository.commitFailed(1, ErrorKind.StorageFailure)
        assertEquals(ErrorKind.StorageFailure, repository.records.value!!.single().error)
        assertEquals(ErrorKind.StorageFailure.name, client.payloadsOf("download_commit_failed").single()["kind"].toString().trim('"'))
    }

    @Test
    fun `engine errors surface as bridge exceptions`() = runBlocking {
        client.fail("downloads_list", ErrorKind.DatabaseFailure)
        val failure = runCatching { repository.load() }.exceptionOrNull()
        assertTrue(failure is BridgeException)
        assertEquals(ErrorKind.DatabaseFailure, (failure as BridgeException).kind)
        assertNull(repository.records.value)
    }
}
