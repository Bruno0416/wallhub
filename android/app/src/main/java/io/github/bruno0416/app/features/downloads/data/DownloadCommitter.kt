package io.github.bruno0416.app.features.downloads.data

import android.util.Log
import io.github.bruno0416.app.core.bridge.BridgeException
import io.github.bruno0416.app.core.model.CommitRequest
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.platform.MediaStorePublisher
import io.github.bruno0416.app.core.platform.PlatformException
import io.github.bruno0416.app.core.downloads.DownloadsRepository
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Publishes verified downloads to the gallery. Started once per process: it answers every
 * `ReadyToCommit` request and, at start, the commits left pending by an interrupted run.
 *
 * Each download id is published at most once per process: overlapping requests (event plus
 * recovery) are dropped while one is in flight, a completed id is never published again, and a
 * published Uri is reused if only the engine acknowledgement failed. Failures are reported to the
 * engine with a typed [ErrorKind]; nothing is swallowed (kinds are logged, never paths or Uris).
 */
class DownloadCommitter(
    private val repository: DownloadsRepository,
    private val publisher: MediaStorePublisher,
    private val scope: CoroutineScope,
) {
    private val lock = Mutex()
    private val inFlight = mutableSetOf<Long>()
    private val completed = mutableSetOf<Long>()
    private val publishedUris = mutableMapOf<Long, String>()

    /** Subscribes to commit requests, then recovers the ones left pending. Call once per process. */
    fun start(): Job = scope.launch {
        // UNDISPATCHED: the subscription exists before recovery runs, so no request falls between.
        launch(start = CoroutineStart.UNDISPATCHED) {
            repository.commitRequests.collect { request -> launch { commit(request) } }
        }
        recoverPending()
    }

    internal suspend fun recoverPending() {
        val pending = try {
            repository.pendingCommits()
        } catch (e: BridgeException) {
            Log.w(TAG, "pending commits unavailable: ${e.kind}")
            return
        }
        for (request in pending) scope.launch { commit(request) }
    }

    /** Publishes [request] and acknowledges the engine. Safe to call repeatedly for one id. */
    suspend fun commit(request: CommitRequest) {
        val id = request.downloadId
        val admitted = lock.withLock { id !in completed && inFlight.add(id) }
        if (!admitted) return
        try {
            val uri = publishedUris[id] ?: publish(request) ?: return
            publishedUris[id] = uri
            repository.commitDone(id, uri)
            lock.withLock {
                completed += id
                publishedUris.remove(id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: BridgeException) {
            Log.w(TAG, "commit acknowledgement failed: ${e.kind}")
            resync()
        } finally {
            lock.withLock { inFlight.remove(id) }
        }
    }

    /** Returns the content Uri, or null after reporting the failure to the engine. */
    private suspend fun publish(request: CommitRequest): String? {
        val kind = try {
            return publisher.publish(File(request.tempPath), request.displayName, request.mime)
        } catch (e: CancellationException) {
            throw e
        } catch (e: PlatformException) {
            e.kind
        } catch (e: Exception) {
            ErrorKind.StorageFailure
        }
        Log.w(TAG, "publish failed: $kind")
        try {
            repository.commitFailed(request.downloadId, kind)
        } catch (e: BridgeException) {
            Log.w(TAG, "commit failure report rejected: ${e.kind}")
            resync()
        }
        return null
    }

    private suspend fun resync() {
        try {
            repository.load()
        } catch (e: BridgeException) {
            Log.w(TAG, "downloads resync failed: ${e.kind}")
        }
    }

    private companion object {
        const val TAG = "DownloadCommitter"
    }
}
