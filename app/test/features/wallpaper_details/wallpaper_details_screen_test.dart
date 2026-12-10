import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/wallpaper_details/presentation/widgets/details_info_sheet.dart';
import 'package:app/features/wallpaper_details/presentation/widgets/download_button.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../helpers/fake_rust.dart';
import 'details_test_support.dart';

Finder inDownloadButton(Finder f) =>
    find.descendant(of: find.byType(DownloadButton), matching: f);

Finder inInfoSheet(Finder f) =>
    find.descendant(of: find.byType(DetailsInfoSheet), matching: f);

/// Lets timers and short animations run without waiting for endless ones (progress rings).
Future<void> settle(WidgetTester tester) async {
  await tester.pump();
  for (var i = 0; i < 6; i++) {
    await tester.pump(const Duration(milliseconds: 400));
  }
}

/// Scrolls the info sheet until [finder] is on screen, then taps it.
Future<void> tapInInfoSheet(WidgetTester tester, Finder finder) async {
  await tester.scrollUntilVisible(
    finder,
    200,
    scrollable: inInfoSheet(find.byType(Scrollable)).first,
  );
  await tester.tap(finder);
  await tester.pumpAndSettle();
}

/// Opens the info sheet and drags it to its expanded height (it opens half-height).
Future<void> openInfo(WidgetTester tester) async {
  await tester.tap(iconButton('Details'));
  await tester.pumpAndSettle();
  await tester.dragFrom(const Offset(200, 700), const Offset(0, -500));
  await tester.pumpAndSettle();
}

void main() {
  final summary = sampleSummary(1);

  group('summary data and title', () {
    testWidgets('shows provider and metadata at once, title from tags', (
      tester,
    ) async {
      final h = DetailsHarness();
      await pumpDetails(tester, h, summary);
      expect(find.text('Wallhaven'), findsWidgets);
      expect(find.text('1440 × 3200 · 9:20 · JPEG · 1.4 MB'), findsOneWidget);
      // Tags arrived: the title is made of them.
      expect(find.text('mountains · lake'), findsOneWidget);
    });

    testWidgets('title is never invented: resolution while details fail', (
      tester,
    ) async {
      final h = DetailsHarness();
      h.details.result = const BridgeError(kind: ErrorKind.offline);
      await pumpDetails(tester, h, summary);
      expect(find.text('1440 × 3200'), findsOneWidget);
      expect(find.textContaining('Uploaded by'), findsNothing);
      // The summary data is still on screen.
      expect(find.text('1440 × 3200 · 9:20 · JPEG · 1.4 MB'), findsOneWidget);
    });

    testWidgets('uploader is labelled "Uploaded by", never artist', (
      tester,
    ) async {
      final h = DetailsHarness();
      await pumpDetails(tester, h, summary);
      expect(find.text('Uploaded by alice'), findsOneWidget);
      expect(
        find.textContaining(RegExp('artist', caseSensitive: false)),
        findsNothing,
      );
    });

    testWidgets('Spanish labels', (tester) async {
      final h = DetailsHarness();
      await pumpDetails(tester, h, summary, locale: const Locale('es'));
      expect(find.text('Subido por alice'), findsOneWidget);
      expect(find.text('Descargar'), findsOneWidget);
      // Locale decimal separator in the size.
      expect(find.text('1440 × 3200 · 9:20 · JPEG · 1,4 MB'), findsOneWidget);
    });
  });

  group('detail failure', () {
    testWidgets('info sheet keeps summary rows and offers retry', (
      tester,
    ) async {
      final h = DetailsHarness();
      h.details.result = const BridgeError(kind: ErrorKind.timeout);
      await pumpDetails(tester, h, summary);
      await openInfo(tester);
      expect(
        inInfoSheet(find.textContaining("Couldn't load more details")),
        findsOneWidget,
      );
      expect(inInfoSheet(find.text('Resolution')), findsOneWidget);
      expect(inInfoSheet(find.text('1440 × 3200')), findsWidgets);
      final before = h.details.calls;
      h.details.result = FakeDetailsRepository().result;
      await tapInInfoSheet(tester, inInfoSheet(find.text('Retry')));
      expect(h.details.calls, greaterThan(before));
      expect(inInfoSheet(find.text('mountains')), findsOneWidget);
    });
  });

  group('download button', () {
    testWidgets('state machine across download states', (tester) async {
      final h = DetailsHarness();
      await pumpDetails(tester, h, summary);
      expect(inDownloadButton(find.text('Download')), findsOneWidget);

      await tester.tap(inDownloadButton(find.text('Download')));
      await settle(tester);
      expect(h.downloads.starts, 1);
      expect(find.text('Waiting to download'), findsOneWidget);
      expect(find.text('Download started'), findsOneWidget);

      h.downloads.emit(
        FakeDownloads.record(
          summary,
          DownloadState.running,
          done: 400,
          total: 1000,
        ),
      );
      await tester.pump();
      await tester.pump();
      expect(find.text('Downloading 40%'), findsOneWidget);
      expect(iconButton('Cancel download'), findsOneWidget);

      await tester.tap(iconButton('Cancel download'));
      await tester.pump();
      expect(h.downloads.cancels, 1);

      h.downloads.emit(
        FakeDownloads.record(summary, DownloadState.awaitingCommit),
      );
      await tester.pump();
      await tester.pump();
      expect(find.text('Verifying and saving'), findsOneWidget);
      expect(iconButton('Cancel download'), findsNothing);

      h.downloads.emit(
        FakeDownloads.record(
          summary,
          DownloadState.completed,
          contentUri: 'content://media/1',
        ),
      );
      await settle(tester);
      expect(inDownloadButton(find.text('Open')), findsOneWidget);
      expect(find.text('Saved to your gallery'), findsOneWidget);
      await tester.tap(inDownloadButton(find.text('Open')));
      await settle(tester);
      expect(h.gallery.opened, 1);
    });

    testWidgets('failure shows the reason and Retry restarts', (tester) async {
      final h = DetailsHarness();
      h.downloads.records = [
        FakeDownloads.record(
          summary,
          DownloadState.failed,
          error: ErrorKind.insufficientSpace,
        ),
      ];
      await pumpDetails(tester, h, summary);
      expect(
        inDownloadButton(find.textContaining('Download failed.')),
        findsOneWidget,
      );
      await tester.tap(inDownloadButton(find.text('Retry')));
      await settle(tester);
      expect(h.downloads.retries, 1);
      expect(find.text('Waiting to download'), findsOneWidget);
    });

    testWidgets('a deleted file offers Download again', (tester) async {
      final h = DetailsHarness();
      h.downloads.records = [
        FakeDownloads.record(summary, DownloadState.missing),
      ];
      await pumpDetails(tester, h, summary);
      expect(inDownloadButton(find.text('Download again')), findsOneWidget);
    });

    testWidgets('start errors are shown, not swallowed', (tester) async {
      final h = DetailsHarness();
      h.downloads.startFailure = const BridgeError(kind: ErrorKind.offline);
      await pumpDetails(tester, h, summary);
      await tester.tap(inDownloadButton(find.text('Download')));
      await settle(tester);
      expect(find.textContaining("You're offline"), findsOneWidget);
      expect(inDownloadButton(find.text('Download')), findsOneWidget);
    });
  });

  group('favourite', () {
    testWidgets('toggles with a snackbar that replaces the previous one', (
      tester,
    ) async {
      final h = DetailsHarness();
      await pumpDetails(tester, h, summary);
      await tester.tap(iconButton('Add to favourites'));
      await tester.pumpAndSettle();
      expect(h.favorites.keysSet, contains(summary.key));
      expect(find.text('Added to favourites'), findsOneWidget);
      expect(iconButton('Remove from favourites'), findsOneWidget);

      await tester.tap(iconButton('Remove from favourites'));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 300));
      expect(h.favorites.keysSet, isEmpty);
      expect(find.text('Removed from favourites'), findsOneWidget);
      expect(find.text('Added to favourites'), findsNothing);
    });

    testWidgets('rolls back and reports the error', (tester) async {
      final h = DetailsHarness();
      h.favorites.failWith = const BridgeError(kind: ErrorKind.databaseFailure);
      await pumpDetails(tester, h, summary);
      await tester.tap(iconButton('Add to favourites'));
      await tester.pumpAndSettle();
      expect(iconButton('Add to favourites'), findsOneWidget);
      expect(iconButton('Remove from favourites'), findsNothing);
      expect(find.text('Added to favourites'), findsNothing);
      expect(find.textContaining('Local data'), findsOneWidget);
    });
  });

  group('chrome', () {
    testWidgets('tap hides and shows the controls', (tester) async {
      final h = DetailsHarness();
      await pumpDetails(tester, h, summary);
      double opacity() => tester
          .widget<AnimatedOpacity>(
            find.byKey(const ValueKey('details-bottom-chrome')),
          )
          .opacity;
      expect(opacity(), 1);
      await tester.tapAt(const Offset(200, 300));
      await settle(tester);
      expect(opacity(), 0);
      await tester.tapAt(const Offset(200, 300));
      await settle(tester);
      expect(opacity(), 1);
    });

    testWidgets('back returns to the previous screen', (tester) async {
      final h = DetailsHarness();
      await pumpDetails(tester, h, summary);
      await tester.tap(find.byTooltip('Back'));
      await tester.pumpAndSettle();
      expect(find.text('home'), findsOneWidget);
    });

    testWidgets('large text does not overflow', (tester) async {
      final h = DetailsHarness();
      await pumpDetails(tester, h, summary, textScale: 2.0);
      expect(tester.takeException(), isNull);
      expect(iconButton('Add to favourites'), findsOneWidget);
    });
  });

  group('info sheet', () {
    testWidgets('shows metadata, tags, palette, fit and similar', (
      tester,
    ) async {
      final h = DetailsHarness();
      h.feed.items = [sampleSummary(1), sampleSummary(2), sampleSummary(3)];
      await pumpDetails(tester, h, summary);
      await openInfo(tester);
      expect(inInfoSheet(find.text('Resolution')), findsOneWidget);
      expect(inInfoSheet(find.text('9:20')), findsOneWidget);
      expect(inInfoSheet(find.text('General')), findsOneWidget);
      expect(inInfoSheet(find.text('Safe')), findsOneWidget);
      expect(inInfoSheet(find.text('mountains')), findsOneWidget);

      final scrollable = inInfoSheet(find.byType(Scrollable)).first;
      await tester.scrollUntilVisible(
        find.text('Good fit'),
        200,
        scrollable: scrollable,
      );
      expect(find.text('Good fit'), findsOneWidget);
      expect(
        find.text('About 12% of the image is cropped to fill your screen.'),
        findsOneWidget,
      );
      expect(find.textContaining('scaled up'), findsOneWidget);

      await tester.scrollUntilVisible(
        find.text('Similar wallpapers'),
        200,
        scrollable: scrollable,
      );
      // The wallpaper itself is not listed among its similar ones.
      expect(
        find.bySemanticsLabel(RegExp('Open similar wallpaper')),
        findsNWidgets(2),
      );
      final (context, query) = h.feed.opened.last;
      expect(context, 'similar:w1');
      expect(query.similarTo, 'w1');
    });

    testWidgets('tapping a tag searches it in Explore', (tester) async {
      final h = DetailsHarness();
      await pumpDetails(tester, h, summary);
      await openInfo(tester);
      await tapInInfoSheet(tester, inInfoSheet(find.text('lake')));
      expect(find.text('explore-route'), findsOneWidget);
      final (context, query) = h.feed.opened.firstWhere(
        (e) => e.$1 == 'explore',
      );
      expect(context, 'explore');
      expect(query.requiredTags, ['lake']);
      expect(query.text, '');
    });
  });
}
