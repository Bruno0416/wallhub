import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/colors/presentation/screens/colors_screen.dart';
import 'package:app/shared/widgets/color_swatch_button.dart';
import 'package:app/shared/widgets/wallpaper/wallpaper.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show Scaffold;

import '../../helpers/fake_rust.dart';
import '../search/search_test_support.dart';

const _pink = 0xEA4C88;
const _pinkLabel = 'Pink, #EA4C88';

Future<SearchHarness> _pump(
  WidgetTester tester, {
  SearchHarness? harness,
  Size size = const Size(400, 900),
}) async {
  final h = harness ?? SearchHarness();
  await pumpSearchApp(tester, h, home: const ColorsScreen(), size: size);
  await tester.pumpAndSettle();
  return h;
}

void main() {
  setUpAll(() => installFakeRust(FakeRustLibApi()));

  testWidgets('shows the provider palette and asks to pick a colour', (
    tester,
  ) async {
    final h = await _pump(tester);

    expect(find.text('Colours'), findsOneWidget);
    expect(
      find.text('Wallhaven colour filter · fixed palette of 29 colours'),
      findsOneWidget,
    );
    expect(find.byType(ColorSwatchButton), findsNWidgets(29));
    expect(
      find.text('Pick a colour to see matching wallpapers.'),
      findsOneWidget,
    );
    expect(
      h.feed.opened,
      isEmpty,
      reason: 'nothing is requested before a pick',
    );
  });

  testWidgets('every swatch is at least 48 dp and named for screen readers', (
    tester,
  ) async {
    await _pump(tester);
    for (final e in tester.widgetList<ColorSwatchButton>(
      find.byType(ColorSwatchButton),
    )) {
      expect(e.semanticLabel, isNotEmpty);
    }
    final size = tester.getSize(find.byType(ColorSwatchButton).first);
    expect(size.width, greaterThanOrEqualTo(48));
    expect(size.height, greaterThanOrEqualTo(48));
    expect(find.bySemanticsLabel(_pinkLabel), findsOneWidget);
  });

  testWidgets('picking a swatch opens the colours feed and shows results', (
    tester,
  ) async {
    final h = await _pump(tester);
    h.feed.pages = [
      [sampleSummary(1), sampleSummary(2)],
    ];

    await tester.tap(find.bySemanticsLabel(_pinkLabel));
    await tester.pumpAndSettle();

    final (context, query) = h.feed.opened.single;
    expect(context, 'colors');
    expect(query.color, _pink);
    expect(query.text, isEmpty);
    expect(query.ratings, [ContentRating.safe]);
    expect(find.byType(WallpaperTile), findsNWidgets(2));
    expect(
      tester.getSemantics(find.bySemanticsLabel(_pinkLabel)),
      isSemantics(isSelected: true),
      reason: 'selection is announced, not only drawn',
    );
  });

  testWidgets('a custom HEX shows requested and matched colour with quality', (
    tester,
  ) async {
    final h = await _pump(tester);
    h.feed.pages = [
      [sampleSummary(1)],
    ];

    await tester.enterText(find.byType(EditableText), 'ec679c');
    await tester.pumpAndSettle();

    expect(
      find.text('Requested #EC679C → Wallhaven filter #EA4C88'),
      findsOneWidget,
    );
    expect(find.textContaining('match'), findsWidgets);
    expect(h.feed.opened, isEmpty, reason: 'typing does not request');

    await tester.tap(find.text('Show wallpapers'));
    await tester.pumpAndSettle();
    expect(h.feed.opened.single.$2.color, _pink);
    expect(find.text('Wallpapers for #EA4C88'), findsOneWidget);
  });

  testWidgets('an invalid HEX is reported and cannot be applied', (
    tester,
  ) async {
    final h = await _pump(tester);
    await tester.enterText(find.byType(EditableText), 'ec67');
    await tester.pumpAndSettle();

    expect(
      find.text('Not a valid colour. Use 3 or 6 hex digits, such as #EC679C.'),
      findsOneWidget,
    );
    expect(find.text('Show wallpapers'), findsNothing);
    expect(h.feed.opened, isEmpty);
  });

  testWidgets('3-digit shorthand is accepted', (tester) async {
    await _pump(tester);
    await tester.enterText(find.byType(EditableText), '#f00');
    await tester.pumpAndSettle();
    expect(find.textContaining('Requested #FF0000'), findsOneWidget);
  });

  testWidgets('clearing the selection returns to the pick-a-colour state', (
    tester,
  ) async {
    final h = await _pump(tester);
    h.feed.pages = [
      [sampleSummary(1)],
    ];
    await tester.tap(find.bySemanticsLabel(_pinkLabel));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Clear colour'),
      300,
      scrollable: find.byType(Scrollable).first,
    );

    await tester.tap(find.text('Clear colour'));
    await tester.pumpAndSettle();

    expect(
      find.text('Pick a colour to see matching wallpapers.'),
      findsOneWidget,
    );
    expect(find.byType(WallpaperTile), findsNothing);
  });

  testWidgets('empty result and error states', (tester) async {
    final h = await _pump(tester);
    h.feed.pages = [const <WallpaperSummary>[]];
    await tester.tap(find.bySemanticsLabel(_pinkLabel));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('No wallpapers for this colour'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('No wallpapers for this colour'), findsOneWidget);

    h.feed.nextPageCalls = 0;
    h.feed.pages = [
      const BridgeError(kind: ErrorKind.offline),
      [sampleSummary(3)],
    ];
    await tester.tap(find.bySemanticsLabel('Orange, #FF9900'));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text("Couldn't load wallpapers"),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    expect(
      find.text("You're offline. Check your connection and try again."),
      findsOneWidget,
    );

    await tester.tap(find.text('Retry'));
    await tester.pumpAndSettle();
    expect(find.byType(WallpaperTile), findsOneWidget);
  });

  testWidgets('opening a result keeps the colour state when coming back', (
    tester,
  ) async {
    // A failed image would put its retry button over the tile centre and swallow the tap.
    final h = SearchHarness()..images.pending = true;
    await _pump(tester, harness: h);
    h.feed.pages = [
      [sampleSummary(1)],
    ];
    await tester.tap(find.bySemanticsLabel(_pinkLabel));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.byType(WallpaperTile),
      300,
      scrollable: find.byType(Scrollable).first,
    );

    await tester.tap(find.byType(WallpaperTile));
    await tester.pumpAndSettle();
    expect(find.text('wallpaper-route'), findsOneWidget);

    GoRouter.of(tester.element(find.byType(Scaffold).first)).pop();
    await tester.pumpAndSettle();
    expect(find.byType(WallpaperTile), findsOneWidget);
    expect(h.feed.opened, hasLength(1), reason: 'coming back does not reload');
  });

  testWidgets('layout survives text scale 2.0', (tester) async {
    final h = SearchHarness();
    await pumpSearchApp(tester, h, home: const ColorsScreen(), textScale: 2.0);
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
    expect(find.byType(ColorSwatchButton), findsWidgets);
  });
}
