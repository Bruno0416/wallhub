import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/explore/presentation/screens/explore_screen.dart';
import 'package:app/shared/widgets/wallpaper/wallpaper.dart';
import 'package:flutter/widgets.dart' show Size;
import 'package:flutter_test/flutter_test.dart';

import '../../helpers/fake_rust.dart';
import '../../helpers/fake_images.dart';
import '../../shared/widgets/wallpaper/test_app.dart';

void main() {
  late FakeEngine engine;

  setUp(() {
    engine = FakeEngine();
    installFakeRust(FakeRustLibApi());
    resetImageCaches();
  });

  Future<void> pumpExplore(WidgetTester tester) async {
    await pumpApp(
      tester,
      const ExploreScreen(),
      engine: engine,
      size: const Size(400, 1800),
    );
    await tester.pump();
    await tester.pump();
    await tester.pump();
  }

  testWidgets('shows provider title, search surface, chips and tiles', (
    tester,
  ) async {
    engine.pages = [pageOf(6, end: true)];
    await pumpExplore(tester);
    expect(find.text('Wallhaven'), findsWidgets);
    expect(find.text('Search Wallhaven'), findsOneWidget);
    expect(find.text('Latest'), findsOneWidget);
    expect(find.text('Anime'), findsOneWidget);
    expect(find.text('Fit my screen'), findsOneWidget);
    expect(find.byType(WallpaperTile), findsNWidgets(6));
    expect(find.text("You've reached the end"), findsOneWidget);
    expect(engine.opened, hasLength(1));
  });

  testWidgets('initial offline error offers retry that loads content', (
    tester,
  ) async {
    engine.pages = [
      const BridgeError(kind: ErrorKind.offline),
      pageOf(4, end: true),
    ];
    await pumpExplore(tester);
    expect(find.text("You're offline"), findsOneWidget);
    await tester.tap(find.text('Retry'));
    await tester.pump();
    await tester.pump();
    expect(find.byType(WallpaperTile), findsNWidgets(4));
  });

  testWidgets('empty result explains and offers reset', (tester) async {
    engine.pages = [pageOf(0, end: true)];
    await pumpExplore(tester);
    expect(find.text('No wallpapers found'), findsOneWidget);
    await tester.tap(find.text('Reset filters'));
    await tester.pump();
    expect(engine.opened, hasLength(2));
  });

  testWidgets('paging error keeps the items and shows retry', (tester) async {
    engine.pages = [pageOf(6), const BridgeError(kind: ErrorKind.timeout)];
    await pumpExplore(tester);
    expect(find.byType(WallpaperTile), findsNWidgets(6));
    expect(find.text('Retry'), findsOneWidget);
  });

  testWidgets('refinement budget exhausted shows continue', (tester) async {
    const refinement = RefinementStatus(
      pagesScanned: 5,
      itemsDiscarded: 90,
      budgetExhausted: true,
    );
    engine.pages = [
      pageOf(6, refinement: refinement),
      pageOf(6, start: 6, end: true),
    ];
    await pumpExplore(tester);
    expect(
      find.text('Only part of the loaded results match the local filter'),
      findsOneWidget,
    );
    await tester.tap(find.text('Continue'));
    await tester.pump();
    await tester.pump();
    expect(engine.nextPageCalls, 2);
  });

  Future<void> tapChip(WidgetTester tester, String label) async {
    await tester.ensureVisible(find.text(label));
    await tester.pump();
    await tester.tap(find.text(label));
    await tester.pump();
    await tester.pump();
  }

  testWidgets('category chips apply immediately and the last one stays', (
    tester,
  ) async {
    engine.pages = [pageOf(6, end: true)];
    await pumpExplore(tester);
    // All three categories start selected (provider defaults).
    await tapChip(tester, 'Anime');
    expect(engine.opened.last.categories, [
      WallpaperCategory.general,
      WallpaperCategory.people,
    ]);
    await tapChip(tester, 'General');
    expect(engine.opened.last.categories, [WallpaperCategory.people]);
    final opens = engine.opened.length;
    await tapChip(tester, 'People');
    expect(engine.opened.length, opens, reason: 'last category is kept');
    expect(engine.opened.last.categories, [WallpaperCategory.people]);
  });

  testWidgets('fit my screen sets the fit filter', (tester) async {
    engine.pages = [pageOf(6, end: true)];
    await pumpExplore(tester);
    await tapChip(tester, 'Fit my screen');
    final fit = engine.opened.last.fit;
    expect(fit, isNotNull);
    expect(fit!.maxClass, FitClass.compatible);
    expect(fit.allowUpscaling, isFalse);
    expect(engine.opened.last.minResolution, isNotNull);
  });

  testWidgets('tapping a tile opens the detail route', (tester) async {
    engine.pages = [pageOf(6, end: true)];
    await pumpExplore(tester);
    // The centre of a failed image is its retry button; tap the tile near a corner.
    await tester.tapAt(
      tester.getBottomLeft(find.byType(WallpaperTile).first) +
          const Offset(12, -12),
    );
    await tester.pumpAndSettle();
    expect(find.text('route:/wallpaper'), findsOneWidget);
  });

  testWidgets('search surface opens the search route', (tester) async {
    engine.pages = [pageOf(6, end: true)];
    await pumpExplore(tester);
    await tester.tap(find.text('Search Wallhaven'));
    await tester.pumpAndSettle();
    expect(find.text('route:/search'), findsOneWidget);
  });
}
