import 'dart:typed_data';

import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/wallpaper_details/domain/download_phase.dart';
import 'package:flutter_test/flutter_test.dart';

DownloadRecord record(
  DownloadState state, {
  int done = 0,
  int? total,
  ErrorKind? error,
}) => DownloadRecord(
  id: 1,
  summary: WallpaperSummary(
    key: const WallpaperKey(providerId: 'wallhaven', externalId: 'a'),
    width: 10,
    height: 10,
    rating: ContentRating.safe,
    thumbUrl: 't',
    previewUrl: 'p',
    originalUrl: 'o',
    pageUrl: 'u',
    colors: Uint32List(0),
  ),
  state: state,
  bytesDone: BigInt.from(done),
  bytesTotal: total == null ? null : BigInt.from(total),
  displayName: 'a.jpg',
  error: error,
  createdAt: 0,
  updatedAt: 0,
);

void main() {
  test('no record or cancelled offers Download', () {
    expect(DownloadUi.from(null).phase, DownloadPhase.idle);
    expect(
      DownloadUi.from(record(DownloadState.cancelled)).phase,
      DownloadPhase.idle,
    );
  });

  test('queued is in progress without a percentage', () {
    final ui = DownloadUi.from(record(DownloadState.queued));
    expect(ui.phase, DownloadPhase.inProgress);
    expect(ui.progress, isNull);
    expect(ui.percent, isNull);
  });

  test('running with a known size reports progress', () {
    final ui = DownloadUi.from(
      record(DownloadState.running, done: 250, total: 1000),
    );
    expect(ui.phase, DownloadPhase.inProgress);
    expect(ui.progress, 0.25);
    expect(ui.percent, 25);
    expect(ui.isBusy, isTrue);
  });

  test('running with an unknown size is indeterminate', () {
    final ui = DownloadUi.from(record(DownloadState.running, done: 5));
    expect(ui.progress, isNull);
  });

  test('bytes beyond the total clamp to 100 %', () {
    final ui = DownloadUi.from(
      record(DownloadState.running, done: 2000, total: 1000),
    );
    expect(ui.percent, 100);
  });

  test('awaiting commit is saving and busy', () {
    final ui = DownloadUi.from(record(DownloadState.awaitingCommit));
    expect(ui.phase, DownloadPhase.saving);
    expect(ui.isBusy, isTrue);
  });

  test('completed offers Open', () {
    expect(
      DownloadUi.from(record(DownloadState.completed)).phase,
      DownloadPhase.completed,
    );
  });

  test('failed carries the reason, unknown becomes unexpected', () {
    final ui = DownloadUi.from(
      record(DownloadState.failed, error: ErrorKind.insufficientSpace),
    );
    expect(ui.phase, DownloadPhase.failed);
    expect(ui.error, ErrorKind.insufficientSpace);
    expect(
      DownloadUi.from(record(DownloadState.failed)).error,
      ErrorKind.unexpected,
    );
  });

  test('missing offers Download again', () {
    expect(
      DownloadUi.from(record(DownloadState.missing)).phase,
      DownloadPhase.missing,
    );
  });
}
