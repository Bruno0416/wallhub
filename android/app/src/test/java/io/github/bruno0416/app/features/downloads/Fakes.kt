package io.github.bruno0416.app.features.downloads

import android.content.Intent
import io.github.bruno0416.app.core.model.CommitRequest
import io.github.bruno0416.app.core.model.ContentRating
import io.github.bruno0416.app.core.model.DownloadRecord
import io.github.bruno0416.app.core.model.DownloadState
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.WallpaperKey
import io.github.bruno0416.app.core.model.WallpaperSummary
import io.github.bruno0416.app.core.platform.DeleteResult
import io.github.bruno0416.app.core.platform.MediaStorePublisher
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

fun summary(externalId: String = "abc123", width: Int = 3840, height: Int = 2160) = WallpaperSummary(
    key = WallpaperKey("wallhaven", externalId),
    width = width,
    height = height,
    fileSize = 6_400_000,
    mime = "image/jpeg",
    rating = ContentRating.Safe,
    thumbUrl = "https://cdn.test/thumb/$externalId.jpg",
    previewUrl = "https://cdn.test/preview/$externalId.jpg",
    originalUrl = "https://cdn.test/full/$externalId.jpg",
    pageUrl = "https://provider.test/w/$externalId",
)

fun record(
    id: Long,
    state: DownloadState = DownloadState.Queued,
    externalId: String = "abc123",
    done: Long = 0,
    total: Long? = null,
    uri: String? = null,
    error: ErrorKind? = null,
    updated: Long = id,
) = DownloadRecord(
    id = id,
    summary = summary(externalId),
    state = state,
    bytesDone = done,
    bytesTotal = total,
    displayName = "wallhaven-$externalId.jpg",
    mime = "image/jpeg",
    contentUri = uri,
    error = error,
    createdAt = id,
    updatedAt = updated,
)

fun commitRequest(id: Long) = CommitRequest(id, "/cache/$id.jpg", "wallhaven-$id.jpg", "image/jpeg")

/** Scriptable [MediaStorePublisher]. */
class FakeMediaStorePublisher : MediaStorePublisher {
    val published = mutableListOf<String>()
    private val counter = AtomicInteger()
    var publishFailure: Throwable? = null
    var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    val existing = mutableSetOf<String>()
    var deleteResult: DeleteResult = DeleteResult.Deleted
    val deleted = mutableListOf<String>()
    val opened = mutableListOf<String>()
    var canOpen = true

    override suspend fun publish(tempFile: File, displayName: String, mime: String): String {
        gate?.await()
        publishFailure?.let { throw it }
        val uri = "content://media/external/images/media/${counter.incrementAndGet()}"
        published += displayName
        existing += uri
        return uri
    }

    override suspend fun exists(uri: String) = uri in existing

    override suspend fun delete(uri: String): DeleteResult {
        deleted += uri
        return deleteResult
    }

    override fun openIntent(uri: String, mime: String) = Intent()

    override fun open(uri: String, mime: String): Boolean {
        opened += uri
        return canOpen
    }
}
