import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:app/core/bridge/engine.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/downloads/domain/downloads_repository.dart';
import 'package:app/features/downloads/domain/gallery_publisher.dart';

final downloadsRepositoryProvider = Provider<DownloadsRepository>(
  (ref) => throw UnimplementedError('bound in app/bootstrap/dependencies.dart'),
);

final galleryPublisherProvider = Provider<GalleryPublisher>(
  (ref) => throw UnimplementedError('bound in app/bootstrap/dependencies.dart'),
);

/// Download records by id, kept live from the core event stream. Also answers the core's
/// `ReadyToCommit` requests by publishing verified files through the MediaStore adapter.
class DownloadsNotifier extends AsyncNotifier<Map<int, DownloadRecord>> {
  StreamSubscription<DownloadEvent>? _events;
  final Set<int> _committing = {};

  DownloadsRepository get _repo => ref.read(downloadsRepositoryProvider);

  @override
  Future<Map<int, DownloadRecord>> build() async {
    await ref.watch(engineProvider.future);
    final repo = ref.read(downloadsRepositoryProvider);
    _events = repo.events().listen(_onEvent);
    ref.onDispose(() => _events?.cancel());
    final records = await repo.list();
    // Files verified before the last process ended still need publishing.
    for (final request in await repo.pendingCommits()) {
      unawaited(_commit(request));
    }
    return {for (final r in records) r.id.toInt(): r};
  }

  void _onEvent(DownloadEvent event) {
    final id = event.downloadId.toInt();
    final current = Map<int, DownloadRecord>.of(state.value ?? const {});
    switch (event.kind) {
      case DownloadEventKind.progress:
        final r = current[id];
        if (r == null) return;
        current[id] = _withProgress(r, event.bytesDone, event.bytesTotal);
      case DownloadEventKind.changed:
        final r = event.record;
        if (r == null) return;
        current[id] = r;
      case DownloadEventKind.readyToCommit:
        final c = event.commit;
        if (c != null) unawaited(_commit(c));
        return;
    }
    state = AsyncData(current);
  }

  Future<void> _commit(CommitRequest request) async {
    final id = request.downloadId.toInt();
    if (!_committing.add(id)) return;
    try {
      final result = await ref
          .read(galleryPublisherProvider)
          .publishImage(
            tempPath: request.tempPath,
            displayName: request.displayName,
            mime: request.mime,
          );
      final record = switch (result) {
        Published(:final contentUri) => await _repo.commitDone(id, contentUri),
        PublishFailed(:final insufficientSpace) => await _repo.commitFailed(
          id,
          insufficientSpace
              ? ErrorKind.insufficientSpace
              : ErrorKind.storageFailure,
        ),
      };
      _put(record);
    } on Object catch (e) {
      // The commit runs unawaited from the event stream: never let it fail silently. Report it
      // (type only, paths and URIs are not logged) and resync the visible state with the engine.
      debugPrint('download $id commit failed: ${e.runtimeType}');
      await _resync();
    } finally {
      _committing.remove(id);
    }
  }

  Future<void> _resync() async {
    try {
      final records = await _repo.list();
      state = AsyncData({for (final r in records) r.id.toInt(): r});
    } on Object catch (e) {
      debugPrint('download list resync failed: ${e.runtimeType}');
    }
  }

  void _put(DownloadRecord record) {
    state = AsyncData({...?state.value, record.id.toInt(): record});
  }

  Future<DownloadRecord> start(WallpaperSummary summary) async {
    final record = await _repo.start(summary);
    _put(record);
    return record;
  }

  Future<void> cancel(DownloadRecord record) => _repo.cancel(record.id);

  Future<void> retry(DownloadRecord record) async =>
      _put(await _repo.retry(record.id));

  /// Removes the history entry only; the file stays in the gallery.
  Future<void> removeRecord(DownloadRecord record) async {
    await _repo.removeRecord(record.id);
    state = AsyncData(
      Map.of(state.value ?? const {})..remove(record.id.toInt()),
    );
  }

  /// Opens a completed download; marks it missing when another app deleted it.
  Future<bool> open(DownloadRecord record) async {
    final uri = record.contentUri;
    if (uri == null) return false;
    final store = ref.read(galleryPublisherProvider);
    if (!await store.exists(uri)) {
      _put(await _repo.markMissing(record.id));
      return false;
    }
    return store.open(uri, mime: record.mime);
  }

  /// Checks completed downloads against the gallery (files deleted by other apps).
  Future<void> refreshMissing() async {
    final store = ref.read(galleryPublisherProvider);
    for (final r in [...?state.value?.values]) {
      final uri = r.contentUri;
      if (r.state == DownloadState.completed &&
          uri != null &&
          !await store.exists(uri)) {
        _put(await _repo.markMissing(r.id));
      }
    }
  }

  static DownloadRecord _withProgress(
    DownloadRecord r,
    BigInt done,
    BigInt? total,
  ) => DownloadRecord(
    id: r.id,
    summary: r.summary,
    state: r.state,
    bytesDone: done,
    bytesTotal: total ?? r.bytesTotal,
    displayName: r.displayName,
    mime: r.mime,
    contentUri: r.contentUri,
    sha256: r.sha256,
    error: r.error,
    createdAt: r.createdAt,
    updatedAt: r.updatedAt,
  );
}

final downloadsProvider =
    AsyncNotifierProvider<DownloadsNotifier, Map<int, DownloadRecord>>(
      DownloadsNotifier.new,
    );

/// Latest download of one wallpaper, if any (for detail screen buttons).
final downloadForProvider = Provider.family<DownloadRecord?, WallpaperKey>((
  ref,
  key,
) {
  final all = ref.watch(downloadsProvider).value;
  if (all == null) return null;
  DownloadRecord? latest;
  for (final r in all.values) {
    if (r.summary.key == key && (latest == null || r.id > latest.id)) {
      latest = r;
    }
  }
  return latest;
});
