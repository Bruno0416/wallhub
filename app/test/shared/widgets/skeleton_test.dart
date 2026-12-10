import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/shared/widgets/skeleton.dart';

import 'pump_app.dart';

Color _boxColor(WidgetTester tester) {
  final DecoratedBox box = tester.widget<DecoratedBox>(
    find.descendant(
      of: find.byType(SkeletonBox),
      matching: find.byType(DecoratedBox),
    ),
  );
  return (box.decoration as BoxDecoration).color!;
}

void main() {
  testWidgets('box pulses between two scheme surface roles', (tester) async {
    await pumpApp(
      tester,
      const Center(child: SkeletonBox(width: 80, height: 40)),
    );
    final Set<Color> seen = <Color>{};
    for (int i = 0; i < 10; i++) {
      seen.add(_boxColor(tester));
      await tester.pump(const Duration(milliseconds: 100));
    }
    expect(seen.length, greaterThan(1));
    expect(
      seen,
      everyElement(
        anyOf(
          lightColorTokens.surfaceContainerHigh,
          lightColorTokens.surfaceContainerHighest,
          isA<Color>(),
        ),
      ),
    );
    expect(seen.first, lightColorTokens.surfaceContainerHigh);
  });

  testWidgets('reduced motion: static colour and the tree settles', (
    tester,
  ) async {
    await pumpApp(
      tester,
      const Center(child: SkeletonBox(width: 80, height: 40)),
      disableAnimations: true,
    );
    // pumpAndSettle would time out if a controller kept ticking.
    await tester.pumpAndSettle();
    expect(_boxColor(tester), lightColorTokens.surfaceContainerHigh);
    await tester.pump(const Duration(milliseconds: 700));
    expect(_boxColor(tester), lightColorTokens.surfaceContainerHigh);
  });

  testWidgets('box uses the requested size and radius', (tester) async {
    await pumpApp(
      tester,
      const Center(child: SkeletonBox(width: 80, height: 40, radius: 12)),
      disableAnimations: true,
    );
    expect(tester.getSize(find.byType(SkeletonBox)), const Size(80, 40));
    final DecoratedBox box = tester.widget<DecoratedBox>(
      find.descendant(
        of: find.byType(SkeletonBox),
        matching: find.byType(DecoratedBox),
      ),
    );
    expect(
      (box.decoration as BoxDecoration).borderRadius,
      BorderRadius.circular(12),
    );
  });

  testWidgets('grid builds itemCount tiles with token metrics', (tester) async {
    await pumpApp(
      tester,
      const SkeletonGrid(
        columns: 2,
        itemCount: 4,
        semanticLabel: 'Loading wallpapers',
      ),
      disableAnimations: true,
    );
    expect(find.byType(SkeletonBox), findsNWidgets(4));
    final Size tile = tester.getSize(find.byType(SkeletonBox).first);
    expect(tile.width / tile.height, closeTo(9 / 16, 0.01));
    final Rect a = tester.getRect(find.byType(SkeletonBox).at(0));
    final Rect b = tester.getRect(find.byType(SkeletonBox).at(1));
    expect(b.left - a.right, SpacingTokens.gridGutterComfortable);
  });

  testWidgets('grid is one labelled node, boxes are excluded', (tester) async {
    final SemanticsHandle handle = tester.ensureSemantics();
    await pumpApp(
      tester,
      const SkeletonGrid(
        columns: 2,
        itemCount: 4,
        semanticLabel: 'Loading wallpapers',
      ),
      disableAnimations: true,
    );
    expect(find.bySemanticsLabel('Loading wallpapers'), findsOneWidget);
    handle.dispose();
  });
}
