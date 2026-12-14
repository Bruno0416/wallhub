package io.github.bruno0416.app.features.downloads

import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.CommitRequest
import io.github.bruno0416.app.core.model.DownloadRecord
import io.github.bruno0416.app.core.model.DownloadState
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.core.downloads.DeleteFileOutcome
import io.github.bruno0416.app.core.downloads.DownloadsRepository
import io.github.bruno0416.app.core.downloads.OpenResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** In-memory [DownloadsRepository] that records every call. */
class FakeDownloadsRepository(initial: List<DownloadRecord>? = null) : DownloadsRepository {
    val state = MutableStateFlow(initial)
    override val records: StateFlow<List<DownloadRecord>?> = state

    val commits = MutableSharedFlow<CommitRequest>(extraBufferCapacity = 16)
    override val commitRequests: Flow<CommitRequest> = commits

    var pending: List<CommitRequest> = emptyList()
    var pendingFailure: BridgeException? = null
    var commitDoneFailure: BridgeException? = null
    var loadFailure: BridgeException? = null
    var startFailure: BridgeException? = null
    var openResult = OpenResult.Opened
    var deleteOutcome: DeleteFileOutcome = DeleteFileOutcome.Deleted

    val doneCalls = mutableListOf<Pair<Long, String>>()
    val failedCalls = mutableListOf<Pair<Long, ErrorKind>>()
    val started = mutableListOf<WallpaperSummary>()
    val cancelled = mutableListOf<Long>()
    val retried = mutableListOf<Long>()
    val removed = mutableListOf<Long>()
    val opened = mutableListOf<Long>()
    var loads = 0

    fun put(record: DownloadRecord) {
        state.value = ((state.value.orEmpty()).filterNot { it.id == record.id } + record).sortedByDescending { it.id }
    }

    override suspend fun load() {
        loads++
        loadFailure?.let { throw it }
        if (state.value == null) state.value = emptyList()
    }

    override suspend fun start(summary: WallpaperSummary): DownloadRecord {
        startFailure?.let { throw it }
        started += summary
        val next = (state.value.orEmpty().maxOfOrNull { it.id } ?: 0) + 1
        return DownloadRecord(
            id = next,
            summary = summary,
            state = DownloadState.Queued,
            bytesDone = 0,
            displayName = "x.jpg",
            createdAt = next,
            updatedAt = next,
        ).also(::put)
    }

    override suspend fun cancel(downloadId: Long) {
        cancelled += downloadId
        state.value?.firstOrNull { it.id == downloadId }?.let { put(it.copy(state = DownloadState.Cancelled)) }
    }

    override suspend fun retry(downloadId: Long): DownloadRecord {
        retried += downloadId
        return state.value!!.first { it.id == downloadId }.copy(state = DownloadState.Queued, error = null).also(::put)
    }

    override suspend fun removeRecord(downloadId: Long) {
        removed += downloadId
        state.value = state.value?.filterNot { it.id == downloadId }
    }

    override suspend fun deleteFile(record: DownloadRecord): DeleteFileOutcome {
        if (deleteOutcome == DeleteFileOutcome.Deleted) removeRecord(record.id)
        return deleteOutcome
    }

    override suspend fun confirmFileDeleted(downloadId: Long) = removeRecord(downloadId)

    override suspend fun open(record: DownloadRecord): OpenResult {
        opened += record.id
        return openResult
    }

    override suspend fun refreshMissing() = Unit

    override suspend fun pendingCommits(): List<CommitRequest> {
        pendingFailure?.let { throw it }
        return pending
    }

    override suspend fun commitDone(downloadId: Long, contentUri: String) {
        commitDoneFailure?.let { throw it }
        doneCalls += downloadId to contentUri
        state.value?.firstOrNull { it.id == downloadId }?.let {
            put(it.copy(state = DownloadState.Completed, contentUri = contentUri))
        }
    }

    override suspend fun commitFailed(downloadId: Long, kind: ErrorKind) {
        failedCalls += downloadId to kind
        state.value?.firstOrNull { it.id == downloadId }?.let { put(it.copy(state = DownloadState.Failed, error = kind)) }
    }
}
