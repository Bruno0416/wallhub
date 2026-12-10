import 'package:app/app/navigation/router.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:morph_expressive/morph_expressive.dart';

import '../../helpers/fake_rust.dart';
import 'search_test_support.dart';

const _tall = Size(400, 2600);

late GoRouter _router;

Future<SearchHarness> _open(
  WidgetTester tester, {
  SearchHarness? harness,
  Size size = _tall,
  double textScale = 1.0,
}) async {
  final h = harness ?? SearchHarness();
  final router = await pumpSearchApp(
    tester,
    h,
    size: size,
    textScale: textScale,
  );
  await tester.pumpAndSettle();
  _router = router;
  router.push(Routes.search);
  await tester.pumpAndSettle();
  return h;
}

Finder get _searchField => find.byType(EditableText).first;

void main() {
  setUpAll(() => installFakeRust(FakeRustLibApi()));

  testWidgets('editing requests nothing; Search opens the feed once and pops', (
    tester,
  ) async {
    final h = await _open(tester);

    await tester.enterText(_searchField, 'forest');
    await tester.tap(find.text('Anime'));
    await tester.tap(find.text('Views'));
    await tester.pumpAndSettle();
    expect(
      h.feed.opened,
      isEmpty,
      reason: 'nothing is requested while editing',
    );
    expect(h.history.added, isEmpty);

    await tester.tap(find.text('Search'));
    await tester.pumpAndSettle();

    expect(h.feed.opened, hasLength(1));
    final (context, query) = h.feed.opened.single;
    expect(context, 'explore');
    expect(query.text, 'forest');
    expect(query.sort, SortKey.views);
    expect(query.categories, isNot(contains(WallpaperCategory.anime)));
    expect(h.history.added, ['forest']);
    expect(find.text('home'), findsOneWidget, reason: 'popped back');
  });

  testWidgets('back without applying keeps the previous query', (tester) async {
    final h = await _open(tester);
    await tester.enterText(_searchField, 'mountain');
    await tester.tap(find.text('Sketchy'));
    await tester.pumpAndSettle();

    await tester.tap(find.bySemanticsLabel('Back'));
    await tester.pumpAndSettle();

    expect(find.text('home'), findsOneWidget);
    expect(h.feed.opened, isEmpty);
    expect(h.history.added, isEmpty);

    // Reopening starts again from the applied (default) query, not the discarded draft.
    _router.push(Routes.search);
    await tester.pumpAndSettle();
    final field = tester.widget<EditableText>(_searchField);
    expect(field.controller.text, isEmpty);
  });

  testWidgets('toplist period appears only while Toplist is selected', (
    tester,
  ) async {
    await _open(tester);
    expect(find.text('Toplist period'), findsNothing);

    await tester.tap(find.text('Toplist'));
    await tester.pumpAndSettle();
    expect(find.text('Toplist period'), findsOneWidget);
    expect(find.text('Last day'), findsOneWidget);

    await tester.tap(find.text('Views'));
    await tester.pumpAndSettle();
    expect(find.text('Toplist period'), findsNothing);
  });

  testWidgets('restricted content is disabled without a key and explains why', (
    tester,
  ) async {
    final h = await _open(tester);
    expect(
      find.text('Restricted content needs a Wallhaven API key.'),
      findsOneWidget,
    );
    expect(find.text('Open provider settings'), findsOneWidget);

    await tester.tap(find.text('Restricted'), warnIfMissed: false);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Search'));
    await tester.pumpAndSettle();
    expect(h.feed.opened.single.$2.ratings, [ContentRating.safe]);
  });

  testWidgets('restricted content can be chosen with an API key', (
    tester,
  ) async {
    final h = await _open(
      tester,
      harness: SearchHarness(
        providers: FakeProviderRepository(hasCredential: true),
      ),
    );
    expect(find.textContaining('needs a Wallhaven API key'), findsNothing);

    await tester.tap(find.text('Restricted'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Search'));
    await tester.pumpAndSettle();
    expect(
      h.feed.opened.single.$2.ratings,
      containsAll([ContentRating.safe, ContentRating.restricted]),
    );
  });

  testWidgets('ratings turned off in provider settings are disabled', (
    tester,
  ) async {
    final h = await _open(
      tester,
      harness: SearchHarness(
        providers: FakeProviderRepository(enabled: [ContentRating.safe]),
      ),
    );
    await tester.tap(find.text('Sketchy'), warnIfMissed: false);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Search'));
    await tester.pumpAndSettle();
    expect(h.feed.opened.single.$2.ratings, [ContentRating.safe]);
  });

  testWidgets('local-refinement filters say they apply to loaded results', (
    tester,
  ) async {
    await _open(tester);
    expect(
      find.text('Applies to loaded results only, not the whole catalogue.'),
      findsNWidgets(2),
      reason: 'orientation and fit are local in the fake provider',
    );
  });

  testWidgets('custom resolution is validated and applied', (tester) async {
    final h = await _open(tester);
    await tester.tap(find.text('Custom'));
    await tester.pumpAndSettle();

    final fields = find.byType(EditableText);
    // Field order: search, width, height.
    await tester.enterText(fields.at(1), '0');
    await tester.enterText(fields.at(2), '1080');
    await tester.pumpAndSettle();
    expect(find.text('Use 1 to 20000'), findsOneWidget);

    await tester.enterText(fields.at(1), '2560');
    await tester.tap(find.text('Set'));
    await tester.pumpAndSettle();
    expect(find.text('Use 1 to 20000'), findsNothing);

    await tester.tap(find.text('Search'));
    await tester.pumpAndSettle();
    expect(
      h.feed.opened.single.$2.minResolution,
      const Resolution(width: 2560, height: 1080),
    );
  });

  testWidgets('recent searches fill the field, delete one, clear all', (
    tester,
  ) async {
    final h = await _open(
      tester,
      harness: SearchHarness(history: FakeSearchHistory(['neon city', 'fog'])),
    );
    expect(find.text('neon city'), findsOneWidget);
    expect(find.text('fog'), findsOneWidget);

    await tester.tap(find.text('neon city'));
    await tester.pumpAndSettle();
    expect(
      tester.widget<EditableText>(_searchField).controller.text,
      'neon city',
    );

    await tester.tap(
      find.byWidgetPredicate(
        (w) =>
            w is MorphIconButton &&
            w.semanticLabel == 'Delete recent search fog',
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('fog'), findsNothing);

    await tester.tap(find.text('Clear all'));
    await tester.pumpAndSettle();
    expect(h.history.cleared, isTrue);
    expect(find.text('Clear all'), findsNothing);
  });

  testWidgets('Reset restores the defaults but keeps the text', (tester) async {
    final h = await _open(tester);
    await tester.enterText(_searchField, 'sea');
    await tester.tap(find.text('Views'));
    await tester.tap(find.text('Reset'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Search'));
    await tester.pumpAndSettle();
    final q = h.feed.opened.single.$2;
    expect(q.text, 'sea');
    expect(q.sort, SortKey.dateAdded);
  });

  testWidgets('provider line and bottom action fit at text scale 2.0', (
    tester,
  ) async {
    await _open(tester, size: const Size(400, 900), textScale: 2.0);
    expect(find.text('Search Wallhaven'), findsOneWidget);
    expect(find.text('Search'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('sections are built only from declared capabilities', (
    tester,
  ) async {
    await _open(tester);
    for (final t in [
      'Categories',
      'Content',
      'Sort by',
      'Resolution',
      'Display',
      'Colour',
      'Advanced',
    ]) {
      expect(find.text(t), findsOneWidget, reason: t);
    }
    // Advanced is collapsed by default.
    expect(find.text('Tags to include'), findsNothing);
    await tester.tap(find.text('Advanced'));
    await tester.pumpAndSettle();
    expect(find.text('Tags to include'), findsOneWidget);
    expect(find.text('Uploader'), findsOneWidget);
  });
}
