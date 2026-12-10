import 'package:app/app/navigation/router.dart';
import 'package:app/features/search/presentation/state/search_state.dart';
import 'package:app/shared/widgets/color_swatch_button.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show Scaffold;
import 'package:morph_expressive/morph_expressive.dart';

import '../../helpers/fake_rust.dart';
import '../search/search_test_support.dart';

/// Home that opens the picker and shows what it returned.
class _Launcher extends StatefulWidget {
  const _Launcher({this.initial});

  final int? initial;

  @override
  State<_Launcher> createState() => _LauncherState();
}

class _LauncherState extends State<_Launcher> {
  String result = 'none';

  @override
  Widget build(BuildContext context) => Scaffold(
    body: Column(
      children: [
        Text('result:$result'),
        GestureDetector(
          onTap: () async {
            final picked = await context.push<int?>(
              Routes.colorPicker,
              extra: widget.initial,
            );
            setState(() => result = picked == null ? 'none' : '$picked');
          },
          child: const Text('open picker'),
        ),
      ],
    ),
  );
}

void main() {
  setUpAll(() => installFakeRust(FakeRustLibApi()));

  testWidgets('returns the chosen palette colour and touches no feed', (
    tester,
  ) async {
    final h = SearchHarness();
    await pumpSearchApp(tester, h, home: const _Launcher());
    await tester.pumpAndSettle();

    await tester.tap(find.text('open picker'));
    await tester.pumpAndSettle();
    expect(find.text('Choose a colour'), findsOneWidget);
    expect(find.byType(ColorSwatchButton), findsNWidgets(29));
    expect(
      tester.widget<MorphButton>(find.byType(MorphButton).last).onPressed,
      isNull,
      reason: 'nothing chosen yet',
    );

    await tester.tap(find.bySemanticsLabel('Pink, #EA4C88'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Use Pink, #EA4C88'));
    await tester.pumpAndSettle();

    expect(find.text('result:${0xEA4C88}'), findsOneWidget);
    expect(h.feed.opened, isEmpty);
    expect(h.feed.nextPageCalls, 0);
  });

  testWidgets('a custom HEX is mapped to the nearest palette colour', (
    tester,
  ) async {
    final h = SearchHarness();
    await pumpSearchApp(tester, h, home: const _Launcher());
    await tester.pumpAndSettle();
    await tester.tap(find.text('open picker'));
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(EditableText), 'EC679C');
    await tester.pumpAndSettle();
    expect(
      find.text('Requested #EC679C → Wallhaven filter #EA4C88'),
      findsOneWidget,
    );
    await tester.ensureVisible(find.text('Use this colour').first);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Use this colour').first);
    await tester.pumpAndSettle();
    expect(find.text('result:${0xEA4C88}'), findsOneWidget);
  });

  testWidgets('going back returns nothing', (tester) async {
    await pumpSearchApp(
      tester,
      SearchHarness(),
      home: const _Launcher(initial: 0xCC0000),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('open picker'));
    await tester.pumpAndSettle();
    expect(
      tester.getSemantics(find.bySemanticsLabel('Red, #CC0000')),
      isSemantics(isSelected: true),
      reason: 'the caller colour starts selected',
    );

    await tester.tap(find.bySemanticsLabel('Back'));
    await tester.pumpAndSettle();
    expect(find.text('result:none'), findsOneWidget);
  });

  testWidgets('Search: change colour sets it in the draft, remove clears it', (
    tester,
  ) async {
    final h = SearchHarness();
    final router = await pumpSearchApp(tester, h, size: const Size(400, 2600));
    await tester.pumpAndSettle();
    router.push(Routes.search);
    await tester.pumpAndSettle();

    expect(find.text('Any colour'), findsOneWidget);
    await tester.tap(find.text('Pick'));
    await tester.pumpAndSettle();
    await tester.tap(find.bySemanticsLabel('Pink, #EA4C88'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Use Pink, #EA4C88'));
    await tester.pumpAndSettle();

    expect(find.text('Pink, #EA4C88'), findsOneWidget);
    final container = ProviderScope.containerOf(
      tester.element(find.byType(Scaffold).first),
    );
    expect(container.read(searchDraftProvider).color, 0xEA4C88);
    expect(h.feed.opened, isEmpty, reason: 'the picker never opens a feed');

    await tester.tap(find.bySemanticsLabel('Remove colour'));
    await tester.pumpAndSettle();
    expect(container.read(searchDraftProvider).color, isNull);
    expect(find.text('Any colour'), findsOneWidget);
  });
}
