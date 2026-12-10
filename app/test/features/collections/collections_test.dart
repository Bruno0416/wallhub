import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/collections/presentation/screens/collection_screen.dart';
import 'package:app/features/collections/presentation/widgets/collections_tab.dart';
import 'package:app/shared/widgets/wallpaper/wallpaper.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:morph_expressive/morph_expressive.dart';

import '../../helpers/fake_rust.dart';
import '../library/library_test_support.dart';
import 'collections_test_support.dart';

List<WallpaperSummary> samples(int n, {int start = 0}) => [
  for (var i = start; i < start + n; i++) sampleSummary(i),
];

void main() {
  late FeatureFakes fakes;
  late FakeCollections collections;

  void seed({bool empty = false}) {
    collections = FakeCollections(
      initial: empty
          ? const []
          : [
              ('Neon', samples(5)),
              ('Calm', samples(2, start: 10)),
              ('Void', const []),
            ],
    );
    fakes = FeatureFakes(collections: collections);
  }

  setUp(seed);

  Future<void> pumpTab(WidgetTester tester, {double textScale = 1.0}) async {
    await pumpFeature(
      tester,
      const CollectionsTab(),
      overrides: fakes.overrides,
      textScale: textScale,
    );
    await settle(tester);
  }

  group('Collections tab', () {
    testWidgets('lists collections with names, counts and up to four covers', (
      tester,
    ) async {
      await pumpTab(tester);
      expect(find.text('Neon'), findsOneWidget);
      expect(find.text('5 wallpapers'), findsOneWidget);
      expect(find.text('2 wallpapers'), findsOneWidget);
      expect(find.text('Empty'), findsOneWidget);
      // 4 covers for Neon (5 items), 2 for Calm, none for Void.
      expect(find.byType(WallpaperImage), findsNWidgets(6));
    });

    testWidgets('empty state invites creating the first collection', (
      tester,
    ) async {
      seed(empty: true);
      await pumpTab(tester);
      expect(find.text('No collections yet'), findsOneWidget);
      await tester.tap(find.text('New collection').last);
      await settle(tester);
      expect(find.byType(MorphTextField), findsOneWidget);
    });

    testWidgets('creating validates the name inline', (tester) async {
      await pumpTab(tester);
      await tester.tap(find.text('New collection').first);
      await settle(tester);

      // Empty name.
      await tester.tap(find.text('Create'));
      await settle(tester);
      expect(find.text('Enter a name for the collection.'), findsOneWidget);

      // Duplicate name (case-insensitive).
      await tester.enterText(find.byType(MorphTextField), 'neon');
      await tester.pump();
      expect(find.text('Enter a name for the collection.'), findsNothing);
      await tester.tap(find.text('Create'));
      await settle(tester);
      expect(
        find.text('You already have a collection with that name.'),
        findsOneWidget,
      );
      expect(collections.names, isNot(contains('neon')));

      // A valid name closes the dialog and shows the new card.
      await tester.enterText(find.byType(MorphTextField), 'Forest');
      await tester.tap(find.text('Create'));
      await settle(tester);
      expect(find.byType(MorphTextField), findsNothing);
      expect(find.text('Forest'), findsOneWidget);
      expect(collections.names, contains('Forest'));
    });

    testWidgets('renaming starts from the current name and validates', (
      tester,
    ) async {
      await pumpTab(tester);
      await tester.tap(byLabel('Options for Calm'));
      await settle(tester);
      await tester.tap(find.text('Rename'));
      await settle(tester);
      expect(find.text('Rename collection'), findsOneWidget);
      final field = tester.widget<EditableText>(find.byType(EditableText));
      expect(field.controller.text, 'Calm');

      await tester.enterText(find.byType(MorphTextField), 'Neon');
      await tester.tap(find.text('Save'));
      await settle(tester);
      expect(
        find.text('You already have a collection with that name.'),
        findsOneWidget,
      );

      await tester.enterText(find.byType(MorphTextField), 'Quiet');
      await tester.tap(find.text('Save'));
      await settle(tester);
      expect(find.text('Quiet'), findsOneWidget);
      expect(find.text('Calm'), findsNothing);
    });

    testWidgets('deleting asks first and keeps the collection on cancel', (
      tester,
    ) async {
      await pumpTab(tester);
      await tester.tap(byLabel('Options for Void'));
      await settle(tester);
      await tester.tap(find.text('Delete'));
      await settle(tester);
      expect(find.text('Delete this collection?'), findsOneWidget);
      await tester.tap(find.text('Cancel'));
      await settle(tester);
      expect(collections.deleted, isEmpty);

      await tester.tap(byLabel('Options for Void'));
      await settle(tester);
      await tester.tap(find.text('Delete'));
      await settle(tester);
      await tester.tap(find.widgetWithText(MorphButton, 'Delete'));
      await settle(tester);
      expect(collections.deleted, ['Void']);
      expect(find.text('Void'), findsNothing);
      expect(find.text('Collection deleted'), findsOneWidget);
    });

    testWidgets('long press opens the same options', (tester) async {
      await pumpTab(tester);
      await tester.longPress(find.text('Neon'));
      await settle(tester);
      expect(find.text('Rename'), findsOneWidget);
      expect(find.text('Delete'), findsOneWidget);
    });

    testWidgets('tapping a card opens the collection', (tester) async {
      await pumpTab(tester);
      await tester.tap(find.text('Neon'));
      await settle(tester);
      expect(find.text('route:/library/collection/1'), findsOneWidget);
    });

    testWidgets('options keep 48 dp targets at text scale 2.0', (tester) async {
      await pumpTab(tester, textScale: 2.0);
      final size = tester.getSize(byLabel('Options for Neon'));
      expect(
        size.shortestSide,
        greaterThanOrEqualTo(SpacingTokens.touchTarget),
      );
      expect(tester.takeException(), isNull);
    });
  });

  group('Collection screen', () {
    Future<void> pumpScreen(WidgetTester tester, int id) async {
      await pumpFeature(
        tester,
        CollectionScreen(collectionId: id),
        overrides: fakes.overrides,
      );
      await settle(tester);
    }

    testWidgets('shows the name and the wallpapers', (tester) async {
      await pumpScreen(tester, 1);
      expect(find.text('Neon'), findsOneWidget);
      expect(find.byTooltip('Remove from collection'), findsNothing);
      expect(byLabel('Remove from collection'), findsWidgets);
      expect(find.text('Wallhaven'), findsWidgets);
    });

    testWidgets('empty collection explains how to fill it', (tester) async {
      await pumpScreen(tester, 3);
      expect(find.text('This collection is empty'), findsOneWidget);
    });

    testWidgets('removing a wallpaper offers Undo', (tester) async {
      await pumpScreen(tester, 2);
      expect(collections.itemsOf(2), hasLength(2));
      await tester.tap(byLabel('Remove from collection'));
      await settle(tester);
      expect(collections.itemsOf(2), hasLength(1));
      expect(find.text('Removed from collection'), findsOneWidget);
      await tester.tap(find.text('Undo'));
      await settle(tester);
      expect(collections.itemsOf(2), hasLength(2));
    });

    testWidgets('renaming updates the title', (tester) async {
      await pumpScreen(tester, 1);
      await tester.tap(byLabel('Rename'));
      await settle(tester);
      await tester.enterText(find.byType(MorphTextField), 'Cyber');
      await tester.tap(find.text('Save'));
      await settle(tester);
      expect(find.text('Cyber'), findsOneWidget);
      expect(find.text('Neon'), findsNothing);
    });

    testWidgets('deleting leaves the screen', (tester) async {
      await pumpScreen(tester, 3);
      await tester.tap(byLabel('Delete'));
      await settle(tester);
      await tester.tap(find.widgetWithText(MorphButton, 'Delete'));
      await settle(tester);
      expect(collections.deleted, ['Void']);
      expect(find.text('route:/library?tab=collections'), findsOneWidget);
    });

    testWidgets('a collection that no longer exists says so', (tester) async {
      await pumpScreen(tester, 99);
      expect(find.text('This collection no longer exists'), findsOneWidget);
    });
  });
}
