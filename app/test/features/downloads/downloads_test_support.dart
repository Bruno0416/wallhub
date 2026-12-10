import 'dart:async';

import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/downloads/domain/downloads_repository.dart';
import 'package:app/features/downloads/domain/gallery_publisher.dart';

import '../../helpers/fake_rust.dart';

DownloadRecord downloadRecord(
  int id,
  DownloadState state, {
  int bytesDone = 0,
  int? bytesTotal,
  ErrorKind? error,
  String? contentUri,
}) => DownloadRecord(
  id: id,
  summary: sampleSummary(id),
  state: state,
  bytesDone: BigInt.from(bytesDone),
  bytesTotal: bytesTotal == null ? null : BigInt.from(bytesTotal),
  displayName: 'w$id.jpg',
  mime: 'image/jpeg',
  contentUri: contentUri,
  error: error,
  createdAt: id,
  updatedAt: id,
);

/// Download jobs held in memory; every call is recorded.
class FakeDownloads implements DownloadsRepository {
  FakeDownloads([List<DownloadRecord> initial = const []])
    : records = [...initial];

  final List<DownloadRecord> records;
  final events$ = StreamController<DownloadEvent>.broadcast();
  final List<int> cancelled = [];
  final List<int> retried = [];
  final List<int> removed = [];
  final List<int> missing = [];
  final List<WallpaperKey> started = [];

  /// When set, [commitDone] fails with it (engine refused the commit, e.g. after a cancel).
  Object? commitError;

  DownloadRecord _replace(int id, DownloadState state) {
    final i = records.indexWhere((r) => r.id == id);
    final old = records[i];
    final next = DownloadRecord(
      id: old.id,
      summary: old.summary,
      state: state,
      bytesDone: old.bytesDone,
      bytesTotal: old.bytesTotal,
      displayName: old.displayName,
      mime: old.mime,
      contentUri: old.contentUri,
      sha256: old.sha256,
      error: old.error,
      createdAt: old.createdAt,
      updatedAt: old.updatedAt,
    );
    return records[i] = next;
  }

  @override
  Stream<DownloadEvent> events() => events$.stream;

  @override
  Future<List<DownloadRecord>> list() async => [...records];

  @override
  Future<List<CommitRequest>> pendingCommits() async => const [];

  @override
  Future<DownloadRecord> start(WallpaperSummary summary) async {
    started.add(summary.key);
    final record = downloadRecord(100 + started.length, DownloadState.queued);
    records.add(record);
    return record;
  }

  @override
  Future<void> cancel(int downloadId) async => cancelled.add(downloadId);

  @override
  Future<DownloadRecord> retry(int downloadId) async {
    retried.add(downloadId);
    return _replace(downloadId, DownloadState.queued);
  }

  @override
  Future<DownloadRecord> commitDone(int downloadId, String contentUri) async {
    final error = commitError;
    if (error != null) throw error;
    return _replace(downloadId, DownloadState.completed);
  }

  @override
  Future<DownloadRecord> commitFailed(int downloadId, ErrorKind kind) async =>
      _replace(downloadId, DownloadState.failed);

  @override
  Future<DownloadRecord> markMissing(int downloadId) async {
    missing.add(downloadId);
    return _replace(downloadId, DownloadState.missing);
  }

  @override
  Future<void> removeRecord(int downloadId) async {
    removed.add(downloadId);
    records.removeWhere((r) => r.id == downloadId);
  }
}

/// Gallery whose files are the [present] content URIs.
class FakeGallery implements GalleryPublisher {
  FakeGallery({Set<String> present = const {}}) : present = {...present};

  final Set<String> present;
  final List<String> opened = [];

  @override
  Future<PublishResult> publishImage({
    required String tempPath,
    required String displayName,
    required String mime,
  }) async => const Published('content://gallery/new');

  @override
  Future<bool> exists(String contentUri) async => present.contains(contentUri);

  @override
  Future<bool> open(String contentUri, {String? mime}) async {
    opened.add(contentUri);
    return true;
  }
}
