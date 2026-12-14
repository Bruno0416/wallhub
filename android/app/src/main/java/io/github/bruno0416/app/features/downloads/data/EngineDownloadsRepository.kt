package io.github.bruno0416.app.features.downloads.data

import io.github.bruno0416.app.core.bridge.EngineApi
import io.github.bruno0416.app.core.model.CommitRequest
import io.github.bruno0416.app.core.model.DownloadEvent
import io.github.bruno0416.app.core.model.DownloadEventKind
import io.github.bruno0416.app.core.model.DownloadRecord
import io.github.bruno0416.app.core.model.DownloadState
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.core.platform.DeleteResult
import io.github.bruno0416.app.core.platform.IntentSenderConsent
import io.github.bruno0416.app.core.platform.MediaStorePublisher
import io.github.bruno0416.app.core.downloads.DeleteFileOutcome
import io.github.bruno0416.app.core.downloads.DownloadsRepository
import io.github.bruno0416.app.core.downloads.OpenResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * [DownloadsRepository] over the engine bridge and the MediaStore adapter. [engine] opens the
 * engine on first use. Call [attach] once per process so engine events keep [records] live.
 */
class EngineDownloadsRepository(
    private val engine: suspend () -> EngineApi,
    private val events: Flow<DownloadEvent>,
    private val publisher: MediaStorePublisher,
) : DownloadsRepository {
    private val state = MutableStateFlow<List<DownloadRecord>?>(null)
    override val records: StateFlow<List<DownloadRecord>?> = state.asStateFlow()

    private val commits = MutableSharedFlow<CommitRequest>(extraBufferCapacity = COMMIT_BUFFER)
    override val commitRequests: Flow<CommitRequest> = commits.asSharedFlow()

    /** Starts consuming engine events for the lifetime of [scope]. */
    fun attach(scope: CoroutineScope): Job = scope.launch { events.collect(::onEvent) }

    internal fun onEvent(event: DownloadEvent) {
        when (event.kind) {
            DownloadEventKind.Progress -> state.update { list ->
                list?.map {
                    if (it.id == event.downloadId) {
                        it.copy(bytesDone = event.bytesDone, bytesTotal = event.bytesTotal ?: it.bytesTotal)
                    } else {
                        it
                    }
                }
            }
            DownloadEventKind.Changed -> event.record?.let(::upsert)
            DownloadEventKind.ReadyToCommit -> event.commit?.let { commits.tryEmit(it) }
        }
    }

    private fun upsert(record: DownloadRecord) {
        state.update { list ->
            val current = list ?: return@update list
            (current.filterNot { it.id == record.id } + record).sortedByDescending { it.id }
        }
    }

    /**
     * Applies a record returned by an engine call (start, retry, commit). The engine may already
     * have emitted newer states for it through events (an offline transfer fails within
     * milliseconds of starting), so the snapshot never replaces a record that is at least as recent.
     */
    private fun mergeSnapshot(record: DownloadRecord) {
        state.update { list ->
            val current = list ?: return@update list
            val known = current.firstOrNull { it.id == record.id }
            if (known != null && known.updatedAt >= record.updatedAt) {
                current
            } else {
                (current.filterNot { it.id == record.id } + record).sortedByDescending { it.id }
            }
        }
    }

    private fun remove(downloadId: Long) {
        state.update { list -> list?.filterNot { it.id == downloadId } }
    }

    override suspend fun load() {
        state.value = engine().downloadsList().sortedByDescending { it.id }
    }

    override suspend fun start(summary: WallpaperSummary): DownloadRecord {
        val record = engine().downloadStart(summary)
        ensureLoadedThen { mergeSnapshot(record) }
        return record
    }

    private suspend fun ensureLoadedThen(block: () -> Unit) {
        if (state.value == null) load()
        block()
    }

    override suspend fun cancel(downloadId: Long) {
        engine().downloadCancel(downloadId)
        load()
    }

    override suspend fun retry(downloadId: Long): DownloadRecord {
        val record = engine().downloadRetry(downloadId)
        ensureLoadedThen { mergeSnapshot(record) }
        return record
    }

    override suspend fun removeRecord(downloadId: Long) {
        engine().downloadRemoveRecord(downloadId)
        remove(downloadId)
    }

    override suspend fun deleteFile(record: DownloadRecord): DeleteFileOutcome {
        val uri = record.contentUri
        if (uri == null) {
            removeRecord(record.id)
            return DeleteFileOutcome.Deleted
        }
        return when (val result = publisher.delete(uri)) {
            DeleteResult.Deleted, DeleteResult.NotFound -> {
                removeRecord(record.id)
                DeleteFileOutcome.Deleted
            }
            is DeleteResult.NeedsUserConsent -> DeleteFileOutcome.NeedsConsent(IntentSenderConsent(result.intentSender))
            DeleteResult.Denied -> DeleteFileOutcome.Denied
        }
    }

    override suspend fun confirmFileDeleted(downloadId: Long) = removeRecord(downloadId)

    override suspend fun open(record: DownloadRecord): OpenResult {
        val uri = record.contentUri ?: return OpenResult.NoApp
        if (!publisher.exists(uri)) {
            upsert(engine().downloadMarkMissing(record.id))
            return OpenResult.Missing
        }
        return if (publisher.open(uri, record.mime ?: "image/*")) OpenResult.Opened else OpenResult.NoApp
    }

    override suspend fun refreshMissing() {
        if (state.value == null) load()
        for (record in state.value.orEmpty()) {
            val uri = record.contentUri
            if (record.state == DownloadState.Completed && uri != null && !publisher.exists(uri)) {
                upsert(engine().downloadMarkMissing(record.id))
            }
        }
    }

    override suspend fun pendingCommits(): List<CommitRequest> = engine().downloadsPendingCommits()

    override suspend fun commitDone(downloadId: Long, contentUri: String) {
        val record = engine().downloadCommitDone(downloadId, contentUri)
        ensureLoadedThen { mergeSnapshot(record) }
    }

    override suspend fun commitFailed(downloadId: Long, kind: ErrorKind) {
        val record = engine().downloadCommitFailed(downloadId, kind)
        ensureLoadedThen { mergeSnapshot(record) }
    }

    private companion object {
        const val COMMIT_BUFFER = 64
    }
}
