import 'package:app/app/navigation/router.dart';
import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/library/presentation/screens/library_screen.dart';
import 'package:app/features/library/presentation/state/favorites_list_state.dart';
import 'package:app/shared/widgets/wallpaper/wallpaper.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../helpers/fake_rust.dart';
import 'library_test_support.dart';

List<WallpaperSummary> samples(int n) => [
  for (var i = 0; i < n; i++) sampleSummary(i),
];

void main() {
  late FakeFavorites favorites;

  setUp(() => favorites = FakeFavorites(samples(5)));

  Future<void> pump(
    WidgetTester tester, {
    LibraryTab? initialTab,
    FakeFavorites? repo,
    double textScale = 1.0,
    bool pendingImages = false,
  }) async {
    final fakes = FeatureFakes(favorites: repo ?? favorites);
    fakes.images.pending = pendingImages;
    await pumpFeature(
      tester,
      LibraryScreen(initialTab: initialTab),
      textScale: textScale,
      overrides: fakes.overrides,
    );
    await settle(tester);
  }

  testWidgets('shows the title, a settings action and favourites by default', (
    tester,
  ) async {
    await pump(tester);
    expect(find.text('Library'), findsOneWidget);
    expect(byLabel('Settings'), findsOneWidget);
    expect(find.text('Newest first'), findsOneWidget);
    // Every tile names its provider of origin.
    expect(find.text('Wallhaven'), findsWidgets);
  });

  testWidgets('settings action opens settings', (tester) async {
    await pump(tester);
    await tester.tap(byLabel('Settings'));
    await settle(tester);
    expect(find.text('route:/settings'), findsOneWidget);
  });

  testWidgets('switches tabs and keeps each tab alive', (tester) async {
    await pump(tester);
    await tester.tap(find.text('Collections'));
    await settle(tester);
    expect(find.text('New collection'), findsWidgets);
    await tester.tap(find.text('Downloads'));
    await settle(tester);
    expect(find.text('No downloads yet'), findsOneWidget);
    await tester.tap(find.text('Favourites'));
    await settle(tester);
    expect(find.text('Newest first'), findsOneWidget);
  });

  testWidgets('deep link opens the requested tab', (tester) async {
    await pump(tester, initialTab: LibraryTab.downloads);
    expect(find.text('No downloads yet'), findsOneWidget);
    expect(find.text('Newest first'), findsNothing);
  });

  testWidgets('a new initialTab while open switches the tab', (tester) async {
    final tab = ValueNotifier<LibraryTab?>(null);
    addTearDown(tab.dispose);
    await pumpFeature(
      tester,
      ValueListenableBuilder<LibraryTab?>(
        valueListenable: tab,
        builder: (context, value, _) => LibraryScreen(initialTab: value),
      ),
      overrides: FeatureFakes(favorites: favorites).overrides,
    );
    await settle(tester);
    expect(find.text('Newest first'), findsOneWidget);
    // The drawer opens /library?tab=downloads while Library is already showing.
    tab.value = LibraryTab.downloads;
    await settle(tester);
    expect(find.text('No downloads yet'), findsOneWidget);
  });

  testWidgets('favourites: empty state offers a way back to Explore', (
    tester,
  ) async {
    await pump(tester, repo: FakeFavorites());
    expect(find.text('No favourites yet'), findsOneWidget);
    await tester.tap(find.text('Explore wallpapers'));
    await settle(tester);
    expect(find.text('route:/explore'), findsOneWidget);
  });

  testWidgets('favourites: error state retries', (tester) async {
    final repo = FakeFavorites(samples(2))
      ..failList = const BridgeError(kind: ErrorKind.databaseFailure);
    await pump(tester, repo: repo);
    expect(find.text("Couldn't load your library"), findsOneWidget);
    repo.failList = null;
    await tester.tap(find.text('Retry'));
    await settle(tester);
    expect(find.text("Couldn't load your library"), findsNothing);
    expect(find.text('Wallhaven'), findsWidgets);
  });

  testWidgets('favourites: sorts newest first, then oldest first', (
    tester,
  ) async {
    await pump(tester);
    final container = ProviderScope.containerOf(
      tester.element(find.byType(LibraryScreen)),
    );
    String firstId() => container
        .read(favoritesListProvider)
        .items
        .first
        .summary
        .key
        .externalId;
    expect(firstId(), 'w4');
    await tester.tap(find.text('Oldest first'));
    await settle(tester);
    expect(firstId(), 'w0');
    await tester.tap(find.text('Newest first'));
    await settle(tester);
    expect(firstId(), 'w4');
  });

  testWidgets('favourites: pages in as the user scrolls', (tester) async {
    final big = FakeFavorites(samples(75));
    await pump(tester, repo: big);
    expect(big.pages, [(0, 30)]);
    await tester.drag(
      find.byType(CustomScrollView).first,
      const Offset(0, -6000),
    );
    await settle(tester);
    expect(big.pages.map((p) => p.$1), contains(30));
  });

  testWidgets('favourites: tapping a tile opens the wallpaper', (tester) async {
    await pump(tester, pendingImages: true);
    await tester.tap(find.byType(WallpaperTile).first);
    await settle(tester);
    expect(find.text('route:/wallpaper'), findsOneWidget);
  });

  testWidgets('favourites: heart removes the item and Undo restores it', (
    tester,
  ) async {
    await pump(tester);
    expect(favorites.items, hasLength(5));
    await tester.tap(byLabel('Remove from favourites'));
    await settle(tester);
    expect(favorites.items, hasLength(4));
    expect(find.text('Removed from favourites'), findsOneWidget);
    await tester.tap(find.text('Undo'));
    await settle(tester);
    expect(favorites.items, hasLength(5));
  }, skip: false);

  testWidgets(
    'favourites: a failed removal shows the error and keeps the item',
    (tester) async {
      await pump(tester);
      favorites.failSet = const BridgeError(kind: ErrorKind.databaseFailure);
      await tester.tap(byLabel('Remove from favourites'));
      await settle(tester);
      expect(
        find.text('Local data couldn\'t be read or saved.'),
        findsOneWidget,
      );
      expect(favorites.items, hasLength(5));
    },
  );

  testWidgets('renders in Spanish at 200% text without overflow', (
    tester,
  ) async {
    await pumpFeature(
      tester,
      const LibraryScreen(),
      locale: const Locale('es'),
      textScale: 2.0,
      overrides: FeatureFakes(favorites: favorites).overrides,
    );
    await settle(tester);
    expect(find.text('Biblioteca'), findsOneWidget);
    expect(find.text('Colecciones'), findsOneWidget);
    // Only Flutter's debug note about a delegate lacking `es` may be reported.
    expect(
      '${tester.takeException() ?? 'Warning: This application'}',
      startsWith('Warning: This application'),
    );
  });
}
