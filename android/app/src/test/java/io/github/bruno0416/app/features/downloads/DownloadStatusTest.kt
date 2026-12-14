package io.github.bruno0416.app.features.downloads

import io.github.bruno0416.app.core.model.DownloadState
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.downloads.DownloadGroup
import io.github.bruno0416.app.core.downloads.DownloadPhase
import io.github.bruno0416.app.core.downloads.DownloadUi
import io.github.bruno0416.app.core.downloads.groupDownloads
import io.github.bruno0416.app.core.downloads.latestFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadStatusTest {
    @Test
    fun `no record and cancelled attempts are idle`() {
        assertEquals(DownloadPhase.Idle, DownloadUi.from(null).phase)
        assertEquals(DownloadPhase.Idle, DownloadUi.from(record(1, DownloadState.Cancelled)).phase)
    }

    @Test
    fun `running with a known size maps to a fraction and a whole percent`() {
        val ui = DownloadUi.from(record(1, DownloadState.Running, done = 620, total = 1000))

        assertEquals(DownloadPhase.Downloading, ui.phase)
        assertEquals(0.62f, ui.progress!!, 0.0001f)
        assertEquals(62, ui.percent)
        assertTrue(ui.isBusy)
    }

    @Test
    fun `running without a size is indeterminate and bytes are clamped to the total`() {
        val unknown = DownloadUi.from(record(1, DownloadState.Running, done = 10, total = null))
        assertEquals(DownloadPhase.Downloading, unknown.phase)
        assertNull(unknown.progress)
        assertNull(unknown.percent)

        val over = DownloadUi.from(record(1, DownloadState.Running, done = 2000, total = 1000))
        assertEquals(100, over.percent)
    }

    @Test
    fun `every state has a phase`() {
        val expected = mapOf(
            DownloadState.Queued to DownloadPhase.Queued,
            DownloadState.AwaitingCommit to DownloadPhase.Saving,
            DownloadState.Completed to DownloadPhase.Completed,
            DownloadState.Failed to DownloadPhase.Failed,
            DownloadState.Missing to DownloadPhase.Missing,
        )
        expected.forEach { (state, phase) -> assertEquals(state.name, phase, DownloadUi.from(record(1, state)).phase) }
        assertFalse(DownloadUi.from(record(1, DownloadState.Completed)).isBusy)
    }

    @Test
    fun `a failure keeps its reason and defaults to unexpected`() {
        assertEquals(ErrorKind.Offline, DownloadUi.from(record(1, DownloadState.Failed, error = ErrorKind.Offline)).error)
        assertEquals(ErrorKind.Unexpected, DownloadUi.from(record(1, DownloadState.Failed)).error)
    }

    @Test
    fun `records group into in progress, needs attention and done, newest first`() {
        val groups = groupDownloads(
            listOf(
                record(1, DownloadState.Completed),
                record(2, DownloadState.Running),
                record(3, DownloadState.Failed),
                record(4, DownloadState.Missing),
                record(5, DownloadState.Queued),
                record(6, DownloadState.Cancelled),
                record(7, DownloadState.AwaitingCommit),
            ),
        )

        assertEquals(listOf(DownloadGroup.InProgress, DownloadGroup.NeedsAttention, DownloadGroup.Done), groups.keys.toList())
        assertEquals(listOf(7L, 5L, 2L), groups[DownloadGroup.InProgress]!!.map { it.id })
        assertEquals(listOf(6L, 4L, 3L), groups[DownloadGroup.NeedsAttention]!!.map { it.id })
        assertEquals(listOf(1L), groups[DownloadGroup.Done]!!.map { it.id })
    }

    @Test
    fun `empty groups are omitted`() {
        assertTrue(groupDownloads(emptyList()).isEmpty())
        assertEquals(setOf(DownloadGroup.Done), groupDownloads(listOf(record(1, DownloadState.Completed))).keys)
    }

    @Test
    fun `latest record of a wallpaper is the one with the highest id`() {
        val all = listOf(record(1, externalId = "a"), record(3, externalId = "a"), record(2, externalId = "b"))

        assertEquals(3L, all.latestFor(summary("a").key)!!.id)
        assertNull(all.latestFor(summary("zzz").key))
    }
}
