import 'package:app/core/bridge/generated/api/downloads.dart' as bridge;
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/downloads/domain/downloads_repository.dart';

class BridgeDownloadsRepository implements DownloadsRepository {
  const BridgeDownloadsRepository();

  @override
  Stream<DownloadEvent> events() => bridge.downloadEvents();

  @override
  Future<List<DownloadRecord>> list() => bridge.downloadsList();

  @override
  Future<List<CommitRequest>> pendingCommits() =>
      bridge.downloadsPendingCommits();

  @override
  Future<DownloadRecord> start(WallpaperSummary summary) =>
      bridge.downloadStart(summary: summary);

  @override
  Future<void> cancel(int downloadId) =>
      bridge.downloadCancel(downloadId: downloadId);

  @override
  Future<DownloadRecord> retry(int downloadId) =>
      bridge.downloadRetry(downloadId: downloadId);

  @override
  Future<DownloadRecord> commitDone(int downloadId, String contentUri) =>
      bridge.downloadCommitDone(downloadId: downloadId, contentUri: contentUri);

  @override
  Future<DownloadRecord> commitFailed(int downloadId, ErrorKind kind) =>
      bridge.downloadCommitFailed(downloadId: downloadId, kind: kind);

  @override
  Future<DownloadRecord> markMissing(int downloadId) =>
      bridge.downloadMarkMissing(downloadId: downloadId);

  @override
  Future<void> removeRecord(int downloadId) =>
      bridge.downloadRemoveRecord(downloadId: downloadId);
}
