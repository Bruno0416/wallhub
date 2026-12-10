import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:morph_expressive/morph_expressive.dart';

import '../../helpers/fake_rust.dart';
import 'details_test_support.dart';

Future<void> openSheet(WidgetTester tester) async {
  await tester.tap(iconButton('Add to collection'));
  await tester.pumpAndSettle();
}

void main() {
  final summary = sampleSummary(1);

  testWidgets('lists collections with a check on the ones that contain it', (
    tester,
  ) async {
    final h = DetailsHarness();
    h.collections.member.add(1);
    await pumpDetails(tester, h, summary);
    await openSheet(tester);
    expect(find.text('New collection'), findsOneWidget);
    expect(find.text('Nature'), findsOneWidget);
    expect(find.text('3 wallpapers'), findsOneWidget);
    expect(find.text('Empty'), findsOneWidget);
  });

  testWidgets('tapping a collection adds, tapping again removes', (
    tester,
  ) async {
    final h = DetailsHarness();
    await pumpDetails(tester, h, summary);
    await openSheet(tester);

    await tester.tap(find.text('Dark'));
    await tester.pumpAndSettle();
    expect(h.collections.calls, ['add:2']);
    expect(h.collections.member, {2});
    expect(find.text('Added to Dark'), findsOneWidget);
    expect(find.text('1 wallpaper'), findsOneWidget);

    await tester.tap(find.text('Dark'));
    await tester.pumpAndSettle();
    expect(h.collections.calls, ['add:2', 'remove:2']);
    expect(h.collections.member, isEmpty);
    expect(find.text('Removed from Dark'), findsOneWidget);
    expect(find.text('Added to Dark'), findsNothing);
  });

  testWidgets('a failed toggle rolls back and reports the error', (
    tester,
  ) async {
    final h = DetailsHarness();
    h.collections.failWith = const BridgeError(kind: ErrorKind.databaseFailure);
    await pumpDetails(tester, h, summary);
    await openSheet(tester);
    await tester.tap(find.text('Dark'));
    await tester.pumpAndSettle();
    expect(find.text('Empty'), findsOneWidget); // count back to 0
    expect(find.textContaining('Local data'), findsOneWidget);
    expect(h.collections.member, isEmpty);
  });

  group('new collection', () {
    Future<void> openDialog(WidgetTester tester) async {
      await tester.tap(find.text('New collection'));
      await tester.pumpAndSettle();
    }

    testWidgets('rejects an empty name inline', (tester) async {
      final h = DetailsHarness();
      await pumpDetails(tester, h, summary);
      await openSheet(tester);
      await openDialog(tester);
      await tester.tap(find.text('Create'));
      await tester.pumpAndSettle();
      expect(find.text('Enter a name.'), findsOneWidget);
      expect(h.collections.calls, isEmpty);
    });

    testWidgets('rejects a duplicate name inline', (tester) async {
      final h = DetailsHarness();
      await pumpDetails(tester, h, summary);
      await openSheet(tester);
      await openDialog(tester);
      await tester.enterText(find.byType(MorphTextField), 'nature');
      await tester.tap(find.text('Create'));
      await tester.pumpAndSettle();
      expect(
        find.text('A collection with this name already exists.'),
        findsOneWidget,
      );
      expect(h.collections.calls, isEmpty);
    });

    testWidgets('shows the engine error for a duplicate it detects', (
      tester,
    ) async {
      // The list the sheet knows is stale: another device created the name meanwhile.
      final h = DetailsHarness();
      await pumpDetails(tester, h, summary);
      await openSheet(tester);
      h.collections.folders.add(FakeCollections.folder(9, 'Fresh'));
      await openDialog(tester);
      await tester.enterText(find.byType(MorphTextField), 'Fresh');
      await tester.tap(find.text('Create'));
      await tester.pumpAndSettle();
      expect(
        find.text('A collection with this name already exists.'),
        findsOneWidget,
      );
    });

    testWidgets('creates the collection and adds the wallpaper to it', (
      tester,
    ) async {
      final h = DetailsHarness();
      await pumpDetails(tester, h, summary);
      await openSheet(tester);
      await openDialog(tester);
      await tester.enterText(find.byType(MorphTextField), '  Fresh ');
      await tester.tap(find.text('Create'));
      await tester.pumpAndSettle();
      expect(h.collections.calls, ['create:Fresh', 'add:100']);
      expect(h.collections.member, {100});
      expect(find.text('Added to Fresh'), findsOneWidget);
      expect(find.text('Fresh'), findsOneWidget); // listed in the sheet
    });
  });
}
