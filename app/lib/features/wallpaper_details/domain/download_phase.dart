import 'package:app/core/bridge/generated/api/mirror.dart';

/// What the primary action of the detail screen offers for the latest download of a wallpaper.
enum DownloadPhase {
  /// Nothing (or a cancelled attempt): "Download".
  idle,

  /// Queued or transferring: progress and cancel.
  inProgress,

  /// Transferred and verified, being published to the gallery.
  saving,

  /// In the gallery: "Open".
  completed,

  /// Failed: "Retry" with the reason.
  failed,

  /// The published file was deleted elsewhere: "Download again".
  missing,
}

/// Presentation state derived from one [DownloadRecord].
class DownloadUi {
  const DownloadUi(this.phase, {this.progress, this.percent, this.error});

  final DownloadPhase phase;

  /// 0..1 while transferring and the size is known; null when indeterminate.
  final double? progress;

  /// Whole percent for text; null when indeterminate or queued.
  final int? percent;

  /// Reason of a failure.
  final ErrorKind? error;

  bool get isBusy =>
      phase == DownloadPhase.inProgress || phase == DownloadPhase.saving;

  static const idle = DownloadUi(DownloadPhase.idle);

  /// Maps the latest record (or none) to the UI state.
  factory DownloadUi.from(DownloadRecord? record) {
    if (record == null) return idle;
    switch (record.state) {
      case DownloadState.queued:
        return const DownloadUi(DownloadPhase.inProgress);
      case DownloadState.running:
        final total = record.bytesTotal?.toInt();
        if (total == null || total <= 0) {
          return const DownloadUi(DownloadPhase.inProgress);
        }
        final done = record.bytesDone.toInt().clamp(0, total);
        final fraction = done / total;
        return DownloadUi(
          DownloadPhase.inProgress,
          progress: fraction,
          percent: (fraction * 100).floor(),
        );
      case DownloadState.awaitingCommit:
        return const DownloadUi(DownloadPhase.saving);
      case DownloadState.completed:
        return const DownloadUi(DownloadPhase.completed);
      case DownloadState.failed:
        return DownloadUi(
          DownloadPhase.failed,
          error: record.error ?? ErrorKind.unexpected,
        );
      case DownloadState.cancelled:
        return idle;
      case DownloadState.missing:
        return const DownloadUi(DownloadPhase.missing);
    }
  }
}
