package io.github.bruno0416.app.core.downloads

import io.github.bruno0416.app.core.model.DownloadRecord
import io.github.bruno0416.app.core.model.DownloadState
import io.github.bruno0416.app.core.model.ErrorKind

/** What the primary download action offers for the latest download of a wallpaper. */
enum class DownloadPhase {
    /** Nothing, or a cancelled attempt: "Download". */
    Idle,

    /** Accepted by the engine, not transferring yet. */
    Queued,

    /** Transferring: progress and cancel. */
    Downloading,

    /** Verified, being published to the gallery. */
    Saving,

    /** In the gallery: "Open". */
    Completed,

    /** Failed: "Retry" with the reason. */
    Failed,

    /** The published file was deleted elsewhere: "Download again". */
    Missing,
}

/** Presentation-ready state derived from one [DownloadRecord]. Pure. */
data class DownloadUi(
    val phase: DownloadPhase,
    /** 0..1 while transferring with a known size; null when indeterminate. */
    val progress: Float? = null,
    /** Whole percent for text; null when indeterminate or queued. */
    val percent: Int? = null,
    val error: ErrorKind? = null,
) {
    val isBusy: Boolean
        get() = phase == DownloadPhase.Queued || phase == DownloadPhase.Downloading || phase == DownloadPhase.Saving

    companion object {
        val Idle = DownloadUi(DownloadPhase.Idle)

        fun from(record: DownloadRecord?): DownloadUi {
            if (record == null) return Idle
            return when (record.state) {
                DownloadState.Queued -> DownloadUi(DownloadPhase.Queued)
                DownloadState.Running -> {
                    val total = record.bytesTotal
                    if (total == null || total <= 0) {
                        DownloadUi(DownloadPhase.Downloading)
                    } else {
                        val fraction = (record.bytesDone.coerceIn(0, total).toDouble() / total).toFloat()
                        DownloadUi(DownloadPhase.Downloading, fraction, (fraction * 100).toInt())
                    }
                }
                DownloadState.AwaitingCommit -> DownloadUi(DownloadPhase.Saving)
                DownloadState.Completed -> DownloadUi(DownloadPhase.Completed)
                DownloadState.Failed -> DownloadUi(DownloadPhase.Failed, error = record.error ?: ErrorKind.Unexpected)
                DownloadState.Cancelled -> Idle
                DownloadState.Missing -> DownloadUi(DownloadPhase.Missing)
            }
        }
    }
}

/** Sections of the downloads list. */
enum class DownloadGroup { InProgress, NeedsAttention, Done }

fun DownloadState.group(): DownloadGroup = when (this) {
    DownloadState.Queued, DownloadState.Running, DownloadState.AwaitingCommit -> DownloadGroup.InProgress
    DownloadState.Failed, DownloadState.Missing, DownloadState.Cancelled -> DownloadGroup.NeedsAttention
    DownloadState.Completed -> DownloadGroup.Done
}

/** Groups records for the list; each group is newest first and empty groups are omitted. */
fun groupDownloads(records: List<DownloadRecord>): Map<DownloadGroup, List<DownloadRecord>> =
    records
        .sortedByDescending { it.id }
        .groupBy { it.state.group() }
        .toSortedMap()

/** The newest record per wallpaper key, for the detail screen. */
fun List<DownloadRecord>.latestFor(key: io.github.bruno0416.app.core.model.WallpaperKey): DownloadRecord? =
    filter { it.summary.key == key }.maxByOrNull { it.id }
