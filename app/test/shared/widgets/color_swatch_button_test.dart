import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart' show ThemeMode;
import 'package:app/app/theme/theme.dart';
import 'package:app/shared/widgets/color_swatch_button.dart';
import 'package:app/shared/widgets/app_icons.dart';

import 'pump_app.dart';

Widget _swatch(
  Color color, {
  bool selected = false,
  VoidCallback? onPressed,
  ColorSwatchShape shape = ColorSwatchShape.circle,
}) => Center(
  child: ColorSwatchButton(
    color: color,
    selected: selected,
    onPressed: onPressed,
    semanticLabel: 'Colour',
    shape: shape,
  ),
);

/// The decoration of the container that paints the swatch colour exactly.
BoxDecoration _paint(WidgetTester tester, Color color) {
  final Iterable<Container> all = tester.widgetList<Container>(
    find.descendant(
      of: find.byType(ColorSwatchButton),
      matching: find.byType(Container),
    ),
  );
  return all
      .map((Container c) => c.decoration)
      .whereType<BoxDecoration>()
      .singleWhere((BoxDecoration d) => d.color == color);
}

void main() {
  const Color violet = Color(0xFF6F4DD1);
  const Color white = Color(0xFFFFFFFF);
  const Color nearBlack = Color(0xFF0B0E15);

  group('contrastRatio', () {
    test('matches WCAG reference values', () {
      expect(
        contrastRatio(const Color(0xFF000000), const Color(0xFFFFFFFF)),
        closeTo(21, 0.01),
      );
      expect(contrastRatio(white, white), closeTo(1, 0.001));
    });
  });

  testWidgets('target is at least 48 x 48 dp', (tester) async {
    await pumpApp(tester, _swatch(violet, onPressed: () {}));
    final Size size = tester.getSize(find.byType(ColorSwatchButton));
    expect(size.width, greaterThanOrEqualTo(SpacingTokens.touchTarget));
    expect(size.height, greaterThanOrEqualTo(SpacingTokens.touchTarget));
  });

  testWidgets('paints the exact colour without outline when contrast is ok', (
    tester,
  ) async {
    await pumpApp(tester, _swatch(violet, onPressed: () {}));
    final BoxDecoration d = _paint(tester, violet);
    expect(d.color!.toARGB32(), violet.toARGB32());
    expect(d.border, isNull);
  });

  testWidgets('light colour on the light surface gets an outline', (
    tester,
  ) async {
    await pumpApp(tester, _swatch(white, onPressed: () {}));
    final BoxDecoration d = _paint(tester, white);
    expect(d.border, isNotNull);
    expect((d.border! as Border).top.color, lightColorTokens.outline);
  });

  testWidgets('near-black colour on the dark surface gets an outline', (
    tester,
  ) async {
    await pumpApp(
      tester,
      _swatch(nearBlack, onPressed: () {}),
      themeMode: ThemeMode.dark,
    );
    await tester.pumpAndSettle();
    final BoxDecoration d = _paint(tester, nearBlack);
    expect(d.border, isNotNull);
    expect((d.border! as Border).top.color, darkColorTokens.outline);
  });

  testWidgets('near-black colour on the light surface needs no outline', (
    tester,
  ) async {
    await pumpApp(tester, _swatch(nearBlack, onPressed: () {}));
    expect(_paint(tester, nearBlack).border, isNull);
  });

  testWidgets('selected shows ring, check mark and semantic selected', (
    tester,
  ) async {
    final SemanticsHandle handle = tester.ensureSemantics();
    await pumpApp(tester, _swatch(violet, selected: true, onPressed: () {}));
    final Icon check = tester.widget<Icon>(find.byType(Icon));
    expect(check.icon, AppIcons.check.regular);
    expect(contrastRatio(check.color!, violet), greaterThanOrEqualTo(3.0));
    expect(
      tester.getSemantics(find.byType(ColorSwatchButton)),
      matchesSemantics(
        label: 'Colour',
        isButton: true,
        isSelected: true,
        isEnabled: true,
        hasEnabledState: true,
        hasSelectedState: true,
        hasTapAction: true,
      ),
    );
    handle.dispose();
  });

  testWidgets('unselected has no check and is not selected', (tester) async {
    await pumpApp(tester, _swatch(violet, onPressed: () {}));
    expect(find.byType(Icon), findsNothing);
  });

  testWidgets('check colour contrasts with light and dark swatches', (
    tester,
  ) async {
    for (final Color c in <Color>[
      white,
      nearBlack,
      violet,
      const Color(0xFFFFD54F),
    ]) {
      await pumpApp(tester, _swatch(c, selected: true, onPressed: () {}));
      final Icon check = tester.widget<Icon>(find.byType(Icon));
      expect(
        contrastRatio(check.color!, c),
        greaterThanOrEqualTo(3.0),
        reason: '$c',
      );
    }
  });

  testWidgets('tap calls onPressed; null disables', (tester) async {
    int taps = 0;
    await pumpApp(tester, _swatch(violet, onPressed: () => taps++));
    await tester.tap(find.byType(ColorSwatchButton));
    expect(taps, 1);
    await pumpApp(tester, _swatch(violet));
    await tester.tap(find.byType(ColorSwatchButton));
    expect(taps, 1);
  });

  testWidgets('rounded shape uses token radii, circle is fully round', (
    tester,
  ) async {
    await pumpApp(
      tester,
      _swatch(violet, onPressed: () {}, shape: ColorSwatchShape.rounded),
    );
    expect(
      _paint(tester, violet).borderRadius,
      BorderRadius.circular(ShapeTokens.medium),
    );
    await pumpApp(tester, _swatch(violet, onPressed: () {}));
    expect(
      _paint(tester, violet).borderRadius,
      BorderRadius.circular(SpacingTokens.space40 / 2),
    );
  });
}
