import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/downloads/presentation/widgets/downloads_tab.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:morph_expressive/morph_expressive.dart';

import '../library/library_test_support.dart';
import 'downloads_test_support.dart';

void main() {
  late FakeDownloads downloads;
  late FakeGallery gallery;
  late FeatureFakes fakes;

  void seed(List<DownloadRecord> records, {Set<String> present = const {}}) {
    downloads = FakeDownloads(records);
    gallery = FakeGallery(present: present);
    fakes = FeatureFakes(downloads: downloads, gallery: gallery);
  }

  Future<void> pump(
    WidgetTester tester, {
    double textScale = 1.0,
    Size size = const Size(400, 2600),
  }) async {
    await pumpFeature(
      tester,
      const DownloadsTab(),
      overrides: fakes.overrides,
      textScale: textScale,
      size: size,
    );
    await settle(tester);
  }

  Finder button(String label) => find.widgetWithText(MorphButton, label);

  testWidgets('empty state links back to Explore', (tester) async {
    seed(const []);
    await pump(tester);
    expect(find.text('No downloads yet'), findsOneWidget);
    await tester.tap(find.text('Explore wallpapers'));
    await settle(tester);
    expect(find.text('route:/explore'), findsOneWidget);
  });

  testWidgets('lists newest first with provider, resolution and size', (
    tester,
  ) async {
    seed([
      downloadRecord(
        1,
        DownloadState.completed,
        bytesTotal: 2 * 1024 * 1024,
        contentUri: 'content://a',
      ),
      downloadRecord(2, DownloadState.failed, error: ErrorKind.offline),
      downloadRecord(
        3,
        DownloadState.running,
        bytesDone: 1024 * 1024,
        bytesTotal: 4 * 1024 * 1024,
      ),
    ]);
    await pump(tester);
    expect(find.text('Wallhaven · 1440 × 3200'), findsNWidgets(3));
    final y = [
      for (final label in ['Downloading', 'Failed', 'Saved'])
        tester.getTopLeft(find.text(label)).dy,
    ];
    expect(y, orderedEquals([...y]..sort()));
    expect(find.text('2.0 MB'), findsOneWidget);
    expect(find.text('1.0 MB of 4.0 MB'), findsOneWidget);
  });

  testWidgets('running: progress bar and cancel only', (tester) async {
    seed([
      downloadRecord(1, DownloadState.running, bytesDone: 10, bytesTotal: 100),
    ]);
    await pump(tester);
    expect(find.byType(MorphProgressIndicator), findsOneWidget);
    expect(button('Cancel'), findsOneWidget);
    expect(button('Open'), findsNothing);
    expect(button('Retry'), findsNothing);
    expect(button('Remove from history'), findsNothing);
    await tester.tap(button('Cancel'));
    await settle(tester);
    expect(downloads.cancelled, [1]);
  });

  testWidgets('queued shows a waiting state with cancel', (tester) async {
    seed([downloadRecord(1, DownloadState.queued)]);
    await pump(tester);
    expect(find.text('Waiting'), findsOneWidget);
    expect(button('Cancel'), findsOneWidget);
  });

  testWidgets('saving offers no actions', (tester) async {
    seed([downloadRecord(1, DownloadState.awaitingCommit)]);
    await pump(tester);
    expect(find.text('Saving'), findsOneWidget);
    expect(find.byType(MorphButton), findsNothing);
  });

  testWidgets('a refused commit is reported and the list resyncs', (
    tester,
  ) async {
    seed([downloadRecord(1, DownloadState.awaitingCommit)]);
    downloads.commitError = const BridgeError(kind: ErrorKind.invalidInput);
    await pump(tester);
    downloads.events$.add(
      DownloadEvent(
        kind: DownloadEventKind.readyToCommit,
        downloadId: 1,
        bytesDone: BigInt.zero,
        commit: const CommitRequest(
          downloadId: 1,
          tempPath: '/tmp/1.jpg',
          displayName: 'w1.jpg',
          mime: 'image/jpeg',
        ),
      ),
    );
    await settle(tester);
    expect(tester.takeException(), isNull);
    expect(find.text('Saving'), findsOneWidget);
  });

  testWidgets('completed: open and remove from history', (tester) async {
    seed(
      [downloadRecord(1, DownloadState.completed, contentUri: 'content://a')],
      present: {'content://a'},
    );
    await pump(tester);
    expect(find.text('Saved'), findsOneWidget);
    await tester.tap(button('Open'));
    await settle(tester);
    expect(gallery.opened, ['content://a']);

    await tester.tap(button('Remove from history'));
    await settle(tester);
    expect(downloads.removed, [1]);
    expect(find.text('Removed from history'), findsOneWidget);
    expect(find.text('No downloads yet'), findsOneWidget);
  });

  testWidgets('opening a file another app deleted marks it missing', (
    tester,
  ) async {
    seed([
      downloadRecord(1, DownloadState.completed, contentUri: 'content://gone'),
    ]);
    await pump(tester);
    await tester.tap(button('Open'));
    await settle(tester);
    expect(downloads.missing, [1]);
    expect(find.text('File missing'), findsOneWidget);
    expect(
      find.text("Couldn't open the file. It may have been moved or deleted."),
      findsOneWidget,
    );
  });

  testWidgets('failed: reason, retry and remove', (tester) async {
    seed([downloadRecord(1, DownloadState.failed, error: ErrorKind.offline)]);
    await pump(tester);
    expect(
      find.text("You're offline. Check your connection and try again."),
      findsOneWidget,
    );
    await tester.tap(button('Retry'));
    await settle(tester);
    expect(downloads.retried, [1]);
    expect(find.text('Waiting'), findsOneWidget);
  });

  testWidgets('cancelled can be retried or removed', (tester) async {
    seed([downloadRecord(1, DownloadState.cancelled)]);
    await pump(tester);
    expect(find.text('Cancelled'), findsOneWidget);
    expect(button('Retry'), findsOneWidget);
    expect(button('Remove from history'), findsOneWidget);
  });

  testWidgets('missing: says so and offers a new download', (tester) async {
    seed([downloadRecord(1, DownloadState.missing)]);
    await pump(tester);
    expect(find.text('File missing'), findsOneWidget);
    expect(find.textContaining('deleted or moved outside'), findsOneWidget);
    expect(button('Open'), findsNothing);
    await tester.tap(button('Download again'));
    await settle(tester);
    expect(downloads.started, hasLength(1));
  });

  testWidgets('pull to refresh marks completed files that vanished', (
    tester,
  ) async {
    seed(
      [
        downloadRecord(
          1,
          DownloadState.completed,
          contentUri: 'content://here',
        ),
        downloadRecord(
          2,
          DownloadState.completed,
          contentUri: 'content://gone',
        ),
      ],
      present: {'content://here'},
    );
    await pump(tester, size: const Size(400, 900));
    await tester.fling(
      find.byType(CustomScrollView),
      const Offset(0, 400),
      1000,
    );
    await settle(tester);
    await tester.pump(const Duration(seconds: 1));
    expect(downloads.missing, [2]);
  });

  testWidgets('action targets are at least 48 dp at text scale 2.0', (
    tester,
  ) async {
    seed([downloadRecord(1, DownloadState.failed, error: ErrorKind.timeout)]);
    await pump(tester, textScale: 2.0);
    final size = tester.getSize(button('Retry'));
    expect(size.height, greaterThanOrEqualTo(SpacingTokens.touchTarget));
    expect(tester.takeException(), isNull);
  });
}
