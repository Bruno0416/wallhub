import 'package:app/core/bridge/generated/api/mirror.dart';

/// Download jobs run by the engine (streaming, verification, recovery).
abstract interface class DownloadsRepository {
  /// Session-long event stream (progress, state changes, files ready to publish).
  Stream<DownloadEvent> events();
  Future<List<DownloadRecord>> list();
  Future<List<CommitRequest>> pendingCommits();
  Future<DownloadRecord> start(WallpaperSummary summary);
  Future<void> cancel(int downloadId);
  Future<DownloadRecord> retry(int downloadId);
  Future<DownloadRecord> commitDone(int downloadId, String contentUri);
  Future<DownloadRecord> commitFailed(int downloadId, ErrorKind kind);
  Future<DownloadRecord> markMissing(int downloadId);

  /// Removes the history entry only; the published file stays.
  Future<void> removeRecord(int downloadId);
}
