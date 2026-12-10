import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:app/features/feed/presentation/state/feed_state.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/wallpaper/wallpaper.dart';
import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

import '../../../helpers/fake_rust.dart';
import '../../../helpers/fake_images.dart';
import 'test_app.dart';

// 1x1 transparent PNG.
final _png = base64Decode(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==',
);

void main() {
  late FakeEngine api;

  setUp(() {
    api = FakeEngine();
    installFakeRust(FakeRustLibApi());
    resetImageCaches();
  });

  group('WallpaperTile', () {
    testWidgets('label is resolution plus provider, no invented title', (
      tester,
    ) async {
      final handle = tester.ensureSemantics();
      await pumpApp(
        tester,
        engine: api,
        SizedBox(
          width: 150,
          height: 266,
          child: WallpaperTile(summary: sampleSummary(1), onTap: () {}),
        ),
      );
      await tester.pump();
      await tester.pump();
      expect(
        find.bySemanticsLabel(RegExp('^1440 by 3200, [Ww]allhaven\$')),
        findsOneWidget,
      );
      handle.dispose();
    });

    testWidgets('tap calls onTap', (tester) async {
      var taps = 0;
      await pumpApp(
        tester,
        engine: api,
        SizedBox(
          width: 150,
          height: 266,
          child: WallpaperTile(summary: sampleSummary(1), onTap: () => taps++),
        ),
      );
      await tester.tap(find.byType(WallpaperTile));
      expect(taps, 1);
    });

    testWidgets('favourite heart toggles through the core', (tester) async {
      final handle = tester.ensureSemantics();
      await pumpApp(
        tester,
        engine: api,
        SizedBox(
          width: 150,
          height: 266,
          child: WallpaperTile(summary: sampleSummary(1), onTap: () {}),
        ),
      );
      await tester.pump();
      final add = find.bySemanticsLabel('Add to favourites');
      expect(add, findsOneWidget);
      // The heart target is at least 48 dp.
      expect(tester.getSize(add).width, greaterThanOrEqualTo(48));
      await tester.tap(add);
      await tester.pump();
      expect(api.favoriteCalls, [true]);
      expect(find.bySemanticsLabel('Remove from favourites'), findsOneWidget);
      handle.dispose();
    });

    testWidgets('showFavorite false hides the heart', (tester) async {
      final handle = tester.ensureSemantics();
      await pumpApp(
        tester,
        engine: api,
        SizedBox(
          width: 150,
          height: 266,
          child: WallpaperTile(
            summary: sampleSummary(1),
            onTap: () {},
            showFavorite: false,
          ),
        ),
      );
      expect(find.bySemanticsLabel('Add to favourites'), findsNothing);
      handle.dispose();
    });

    testWidgets('failed image shows tap-to-retry and asks Rust again', (
      tester,
    ) async {
      await pumpApp(
        tester,
        engine: api,
        SizedBox(
          width: 150,
          height: 266,
          child: WallpaperTile(summary: sampleSummary(1), onTap: () {}),
        ),
      );
      await tester.pump();
      await tester.pump();
      expect(api.imageFileCalls, 1);
      final retryIcon = find.byIcon(AppIcons.refresh.regular);
      expect(retryIcon, findsOneWidget);
      await tester.tap(retryIcon);
      await tester.pump();
      await tester.pump();
      expect(api.imageFileCalls, 2);
    });
  });

  group('CachedImageProvider', () {
    testWidgets('resolves the path once per image across loads', (
      tester,
    ) async {
      final dir = Directory.systemTemp.createTempSync('img_test');
      addTearDown(() => dir.deleteSync(recursive: true));
      final file = File('${dir.path}/a.png')..writeAsBytesSync(_png);
      api.imagePath = file.path;
      final a = CachedImageProvider(
        source: api,
        providerId: 'wallhaven',
        url: 'u1',
        cacheWidth: 64,
      );
      final b = CachedImageProvider(
        source: api,
        providerId: 'wallhaven',
        url: 'u1',
        cacheWidth: 128,
      );
      await tester.runAsync(() async {
        for (final provider in [a, b, a]) {
          final stream = provider.resolve(ImageConfiguration.empty);
          final done = Future<void>.delayed(const Duration(milliseconds: 300));
          stream.addListener(
            ImageStreamListener((_, _) {}, onError: (_, _) {}),
          );
          await done;
        }
      });
      expect(api.imageFileCalls, 1);
    });

    testWidgets(
      'a failed lookup completes with an error and is retried next time',
      (tester) async {
        final provider = CachedImageProvider(
          source: api,
          providerId: 'wallhaven',
          url: 'bad',
        );
        Future<bool> failsOnce() async {
          final failed = Completer<bool>();
          provider
              .resolve(ImageConfiguration.empty)
              .addListener(
                ImageStreamListener(
                  (_, _) => failed.complete(false),
                  onError: (_, _) => failed.complete(true),
                ),
              );
          return failed.future.timeout(const Duration(seconds: 2));
        }

        await tester.runAsync(() async {
          expect(await failsOnce(), isTrue);
          PaintingBinding.instance.imageCache.clear();
          PaintingBinding.instance.imageCache.clearLiveImages();
          expect(await failsOnce(), isTrue);
        });
        expect(api.imageFileCalls, 2, reason: 'failures are not remembered');
      },
    );

    testWidgets('a resolved path completes with a decoded frame', (
      tester,
    ) async {
      final dir = Directory.systemTemp.createTempSync('img_test');
      addTearDown(() => dir.deleteSync(recursive: true));
      api.imagePath = (File('${dir.path}/a.png')..writeAsBytesSync(_png)).path;
      final provider = CachedImageProvider(
        source: api,
        providerId: 'wallhaven',
        url: 'good',
        cacheWidth: 64,
      );
      final frame = await tester.runAsync(() {
        final done = Completer<bool>();
        provider
            .resolve(ImageConfiguration.empty)
            .addListener(
              ImageStreamListener(
                (_, _) => done.complete(true),
                onError: (_, _) => done.complete(false),
              ),
            );
        return done.future.timeout(const Duration(seconds: 2));
      });
      expect(frame, isTrue);
    });

    test('equality covers url, kind and width', () {
      CachedImageProvider make(String url, {int? width}) => CachedImageProvider(
        source: api,
        providerId: 'p',
        url: url,
        cacheWidth: width,
      );
      expect(make('u'), make('u'));
      expect(make('u') == make('v'), isFalse);
      expect(make('u') == make('u', width: 64), isFalse);
    });
  });

  group('WallpaperGridMetrics', () {
    test('columns follow density and window class', () {
      expect(WallpaperGridMetrics.of(GridDensity.comfortable, 400).columns, 2);
      expect(WallpaperGridMetrics.of(GridDensity.compact, 400).columns, 3);
      expect(WallpaperGridMetrics.of(GridDensity.large, 400).columns, 1);
      expect(WallpaperGridMetrics.of(GridDensity.comfortable, 700).columns, 3);
      expect(WallpaperGridMetrics.of(GridDensity.comfortable, 900).columns, 4);
    });
  });

  group('SliverWallpaperGrid', () {
    testWidgets('renders tiles and reports the opened one', (tester) async {
      WallpaperSummary? opened;
      await pumpApp(
        tester,
        engine: api,
        CustomScrollView(
          slivers: [
            SliverWallpaperGrid(
              items: [for (var i = 0; i < 4; i++) sampleSummary(i)],
              density: GridDensity.comfortable,
              onOpen: (s) => opened = s,
            ),
          ],
        ),
      );
      expect(find.byType(WallpaperTile), findsNWidgets(4));
      await tester.tap(find.byType(WallpaperTile).at(2));
      expect(opened?.key.externalId, 'w2');
    });

    testWidgets('cells keep one aspect ratio', (tester) async {
      await pumpApp(
        tester,
        engine: api,
        CustomScrollView(
          slivers: [
            SliverWallpaperGrid(
              items: [for (var i = 0; i < 2; i++) sampleSummary(i)],
              density: GridDensity.comfortable,
              onOpen: (_) {},
            ),
          ],
        ),
      );
      final size = tester.getSize(find.byType(WallpaperTile).first);
      expect(size.width / size.height, closeTo(9 / 16, 0.01));
    });
  });

  group('FeedFooter', () {
    FeedState state({
      List<WallpaperSummary>? items,
      FeedLoad load = FeedLoad.idle,
      BridgeError? error,
      bool end = false,
      bool exhausted = false,
    }) => FeedState(
      query: defaultQuery(null),
      items: items ?? [sampleSummary(0)],
      load: load,
      error: error,
      endReached: end,
      initialised: true,
      refinement: exhausted
          ? const RefinementStatus(
              pagesScanned: 5,
              itemsDiscarded: 100,
              budgetExhausted: true,
            )
          : null,
    );

    Future<void> pumpFooter(
      WidgetTester tester,
      FeedState s, {
      VoidCallback? onRetry,
      VoidCallback? onContinue,
    }) => pumpApp(
      tester,
      SingleChildScrollView(
        child: FeedFooter(
          state: s,
          onRetry: onRetry ?? () {},
          onContinue: onContinue ?? () {},
        ),
      ),
    );

    test('kind selection', () {
      expect(feedFooterKind(state(items: [])), FeedFooterKind.none);
      expect(feedFooterKind(state()), FeedFooterKind.none);
      expect(
        feedFooterKind(state(load: FeedLoad.loading)),
        FeedFooterKind.loading,
      );
      expect(feedFooterKind(state(end: true)), FeedFooterKind.end);
      expect(
        feedFooterKind(state(exhausted: true)),
        FeedFooterKind.partialMatch,
      );
    });

    testWidgets('paging error keeps items and offers retry', (tester) async {
      var retries = 0;
      await pumpFooter(
        tester,
        state(
          load: FeedLoad.error,
          error: const BridgeError(kind: ErrorKind.offline),
        ),
        onRetry: () => retries++,
      );
      expect(find.textContaining("You're offline"), findsOneWidget);
      await tester.tap(find.text('Retry'));
      expect(retries, 1);
    });

    testWidgets('end of results', (tester) async {
      await pumpFooter(tester, state(end: true));
      expect(find.text("You've reached the end"), findsOneWidget);
    });

    testWidgets('refinement budget exhausted offers continue', (tester) async {
      var continues = 0;
      await pumpFooter(
        tester,
        state(exhausted: true),
        onContinue: () => continues++,
      );
      expect(
        find.text('Only part of the loaded results match the local filter'),
        findsOneWidget,
      );
      await tester.tap(find.text('Continue'));
      expect(continues, 1);
    });
  });
}
