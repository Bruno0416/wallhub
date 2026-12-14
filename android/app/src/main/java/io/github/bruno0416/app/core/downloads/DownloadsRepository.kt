package io.github.bruno0416.app.core.downloads

import io.github.bruno0416.app.core.model.CommitRequest
import io.github.bruno0416.app.core.model.DownloadRecord
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.WallpaperSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Result of opening a downloaded file. */
enum class OpenResult {
    Opened,

    /** The published file no longer exists; the record was marked missing. */
    Missing,

    /** No app can show the image, or the record has no file. */
    NoApp,
}

/**
 * Opaque request for a system consent dialog. The domain only carries it; the platform adapter
 * (`core.platform.IntentSenderConsent`) creates it and the presentation layer launches it.
 */
interface ConsentRequest

/** Result of deleting the published file of a download. */
sealed interface DeleteFileOutcome {
    /** File and record are gone. */
    data object Deleted : DeleteFileOutcome

    /** The user must confirm in a system dialog; call `confirmFileDeleted` when it returns OK. */
    class NeedsConsent(val request: ConsentRequest) : DeleteFileOutcome

    /** The system refused and no consent flow exists. */
    data object Denied : DeleteFileOutcome
}

/**
 * Download jobs run by the engine (streaming, verification, duplicates and retries stay in Rust)
 * plus the Android publishing steps around them.
 */
interface DownloadsRepository {
    /** Live list, newest first. Null until the first load completes. */
    val records: StateFlow<List<DownloadRecord>?>

    /** Verified files the platform must publish (from `ReadyToCommit` events). */
    val commitRequests: Flow<CommitRequest>

    /** (Re)loads the list from the engine. Throws `BridgeException`. */
    suspend fun load()

    /** Starts a download. The engine applies the duplicate policy and may return an existing record. */
    suspend fun start(summary: WallpaperSummary): DownloadRecord

    suspend fun cancel(downloadId: Long)

    suspend fun retry(downloadId: Long): DownloadRecord

    /** Removes the history row only; the gallery file stays. */
    suspend fun removeRecord(downloadId: Long)

    /** Deletes the published file, then the record. */
    suspend fun deleteFile(record: DownloadRecord): DeleteFileOutcome

    /** Call after the system consent dialog of [DeleteFileOutcome.NeedsConsent] returned OK. */
    suspend fun confirmFileDeleted(downloadId: Long)

    /** Opens the file in a viewer; marks the record missing when the file is gone. */
    suspend fun open(record: DownloadRecord): OpenResult

    /** Checks completed downloads against the gallery and marks the vanished ones missing. */
    suspend fun refreshMissing()

    // Commit protocol (used by DownloadCommitter) --------------------------------------------

    suspend fun pendingCommits(): List<CommitRequest>

    suspend fun commitDone(downloadId: Long, contentUri: String)

    suspend fun commitFailed(downloadId: Long, kind: ErrorKind)
}
