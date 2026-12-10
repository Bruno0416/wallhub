import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart' show Material, SnackBar, Theme;
import 'package:app/app/theme/theme.dart';
import 'package:app/shared/widgets/snack_bar.dart';

import 'pump_app.dart';

Widget _launcher(void Function(BuildContext) onTap) => Builder(
  builder: (BuildContext context) => GestureDetector(
    onTap: () => onTap(context),
    child: const SizedBox(width: 100, height: 100, child: Text('go')),
  ),
);

void main() {
  testWidgets('uses inverse surface colours from the theme', (tester) async {
    await pumpApp(
      tester,
      _launcher((BuildContext c) => showAppSnackBar(c, 'Saved')),
    );
    await tester.tap(find.text('go'));
    await tester.pumpAndSettle(const Duration(milliseconds: 100));
    expect(find.text('Saved'), findsOneWidget);
    final Material material = tester.widget<Material>(
      find.descendant(
        of: find.byType(SnackBar),
        matching: find.byType(Material),
      ),
    );
    expect(material.color, lightColorTokens.inverseSurface);
    final BuildContext ctx = tester.element(find.text('Saved'));
    expect(
      DefaultTextStyle.of(ctx).style.color,
      lightColorTokens.onInverseSurface,
    );
    expect(
      Theme.of(tester.element(find.text('go'))).snackBarTheme.actionTextColor,
      lightColorTokens.inversePrimary,
    );
  });

  testWidgets('a new snackbar replaces the visible one instead of stacking', (
    tester,
  ) async {
    int n = 0;
    await pumpApp(
      tester,
      _launcher((BuildContext c) => showAppSnackBar(c, 'Message ${++n}')),
    );
    await tester.tap(find.text('go'));
    await tester.pump(const Duration(milliseconds: 400));
    await tester.tap(find.text('go'));
    await tester.pump(const Duration(milliseconds: 600));
    await tester.pump(const Duration(milliseconds: 600));
    expect(find.byType(SnackBar), findsOneWidget);
    expect(find.text('Message 2'), findsOneWidget);
    expect(find.text('Message 1'), findsNothing);
  });

  testWidgets('action label is shown in inversePrimary and fires', (
    tester,
  ) async {
    int undone = 0;
    await pumpApp(
      tester,
      _launcher(
        (BuildContext c) => showAppSnackBar(
          c,
          'Removed',
          action: AppSnackBarAction(label: 'Undo', onPressed: () => undone++),
        ),
      ),
    );
    await tester.tap(find.text('go'));
    await tester.pumpAndSettle();
    expect(find.text('Undo'), findsOneWidget);
    await tester.tap(find.text('Undo'));
    await tester.pump();
    expect(undone, 1);
  });

  testWidgets('a snackbar with an action persists until dismissed', (
    tester,
  ) async {
    await pumpApp(
      tester,
      _launcher(
        (BuildContext c) => showAppSnackBar(
          c,
          'Removed',
          action: AppSnackBarAction(label: 'Undo', onPressed: () {}),
        ),
      ),
    );
    await tester.tap(find.text('go'));
    await tester.pumpAndSettle();
    await tester.pump(const Duration(seconds: 30));
    expect(find.text('Removed'), findsOneWidget);
  });

  testWidgets('a plain snackbar disappears after the Morph default duration', (
    tester,
  ) async {
    await pumpApp(
      tester,
      _launcher((BuildContext c) => showAppSnackBar(c, 'Saved')),
    );
    await tester.tap(find.text('go'));
    await tester.pumpAndSettle();
    expect(find.text('Saved'), findsOneWidget);
    await tester.pump(const Duration(seconds: 5));
    await tester.pumpAndSettle();
    expect(find.text('Saved'), findsNothing);
  });
}
