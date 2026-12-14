package io.github.bruno0416.app.features.downloads

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.platform.PlatformException
import io.github.bruno0416.app.features.downloads.data.DownloadCommitter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadCommitterTest {
    private val repository = FakeDownloadsRepository(emptyList())
    private val publisher = FakeMediaStorePublisher()

    private fun TestScope.committer() = DownloadCommitter(repository, publisher, backgroundScope)

    @Test
    fun `ready to commit publishes the file and acknowledges the engine`() = runTest(UnconfinedTestDispatcher()) {
        committer().start()
        advanceUntilIdle()

        repository.commits.emit(commitRequest(7))
        advanceUntilIdle()

        assertEquals(listOf("wallhaven-7.jpg"), publisher.published)
        assertEquals(listOf(7L), repository.doneCalls.map { it.first })
        assertTrue(repository.doneCalls.single().second.startsWith("content://"))
    }

    @Test
    fun `pending commits left by an interrupted run are recovered at start`() = runTest(UnconfinedTestDispatcher()) {
        repository.pending = listOf(commitRequest(1), commitRequest(2))

        committer().start()
        advanceUntilIdle()

        assertEquals(setOf(1L, 2L), repository.doneCalls.map { it.first }.toSet())
        assertEquals(2, publisher.published.size)
    }

    @Test
    fun `an event and a recovery for the same id publish exactly once`() = runTest(UnconfinedTestDispatcher()) {
        val gate = CompletableDeferred<Unit>()
        publisher.gate = gate
        repository.pending = listOf(commitRequest(5))
        committer().start()
        advanceUntilIdle()

        // Same id arrives again while the first publish is still running.
        repository.commits.emit(commitRequest(5))
        repository.commits.emit(commitRequest(5))
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()
        // And once more after completion.
        repository.commits.emit(commitRequest(5))
        advanceUntilIdle()

        assertEquals(1, publisher.published.size)
        assertEquals(1, repository.doneCalls.size)
    }

    @Test
    fun `a platform failure is reported with its typed kind`() = runTest(UnconfinedTestDispatcher()) {
        publisher.publishFailure = PlatformException(ErrorKind.InsufficientSpace, "copy_failed")
        committer().start()
        advanceUntilIdle()

        repository.commits.emit(commitRequest(3))
        advanceUntilIdle()

        assertEquals(listOf(3L to ErrorKind.InsufficientSpace), repository.failedCalls)
        assertTrue(repository.doneCalls.isEmpty())
    }

    @Test
    fun `an unexpected failure maps to storage failure`() = runTest(UnconfinedTestDispatcher()) {
        publisher.publishFailure = IllegalStateException("boom")
        committer().start()
        advanceUntilIdle()

        repository.commits.emit(commitRequest(4))
        advanceUntilIdle()

        assertEquals(listOf(4L to ErrorKind.StorageFailure), repository.failedCalls)
    }

    @Test
    fun `a failed commit can be committed again after a retry`() = runTest(UnconfinedTestDispatcher()) {
        publisher.publishFailure = PlatformException(ErrorKind.StorageFailure, "copy_failed")
        committer().start()
        advanceUntilIdle()
        repository.commits.emit(commitRequest(9))
        advanceUntilIdle()

        publisher.publishFailure = null
        repository.commits.emit(commitRequest(9))
        advanceUntilIdle()

        assertEquals(1, repository.failedCalls.size)
        assertEquals(listOf(9L), repository.doneCalls.map { it.first })
    }

    @Test
    fun `when only the acknowledgement fails the published file is reused, not copied twice`() =
        runTest(UnconfinedTestDispatcher()) {
            repository.commitDoneFailure = BridgeException(ErrorKind.DatabaseFailure)
            committer().start()
            advanceUntilIdle()
            repository.commits.emit(commitRequest(6))
            advanceUntilIdle()

            repository.commitDoneFailure = null
            repository.commits.emit(commitRequest(6))
            advanceUntilIdle()

            assertEquals(1, publisher.published.size)
            assertEquals(listOf(6L), repository.doneCalls.map { it.first })
        }

    @Test
    fun `unavailable pending list does not crash the start`() = runTest(UnconfinedTestDispatcher()) {
        repository.pendingFailure = BridgeException(ErrorKind.Unexpected)

        committer().start()
        advanceUntilIdle()

        assertTrue(publisher.published.isEmpty())
    }
}
