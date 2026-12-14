package io.github.bruno0416.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class DownloadState {
    Queued,
    Running,

    /** Bytes on disk, waiting for the Android storage adapter to publish the file. */
    AwaitingCommit,
    Completed,
    Failed,
    Cancelled,

    /** Completed earlier but the published file no longer exists. */
    Missing,
}

/** A download row. */
@Serializable
data class DownloadRecord(
    val id: Long,
    val summary: WallpaperSummary,
    val state: DownloadState,
    @SerialName("bytes_done") val bytesDone: Long,
    @SerialName("bytes_total") val bytesTotal: Long? = null,
    @SerialName("display_name") val displayName: String,
    val mime: String? = null,
    /** `content://` URI of the published file, when completed. */
    @SerialName("content_uri") val contentUri: String? = null,
    val sha256: String? = null,
    val error: ErrorKind? = null,
    @SerialName("created_at") val createdAt: Long,
    @SerialName("updated_at") val updatedAt: Long,
    /**
     * A failed or cancelled row the engine would retry now, including a retired provider's file
     * that was verified before the retirement and can still be published without contacting it.
     */
    val retryable: Boolean = false,
)

/** A verified file the platform adapter must publish to shared storage. */
@Serializable
data class CommitRequest(
    @SerialName("download_id") val downloadId: Long,
    /** Absolute path of the verified temporary file (app cache dir). */
    @SerialName("temp_path") val tempPath: String,
    @SerialName("display_name") val displayName: String,
    val mime: String,
)

@Serializable
enum class DownloadEventKind {
    /** `bytesDone`/`bytesTotal` changed. */
    Progress,

    /** `record` holds the new state. */
    Changed,

    /** `commit` holds the verified file the platform adapter must publish. */
    ReadyToCommit,
}

/** Download event pulled from the engine queue. */
@Serializable
data class DownloadEvent(
    val kind: DownloadEventKind,
    @SerialName("download_id") val downloadId: Long,
    @SerialName("bytes_done") val bytesDone: Long,
    @SerialName("bytes_total") val bytesTotal: Long? = null,
    val record: DownloadRecord? = null,
    val commit: CommitRequest? = null,
)
