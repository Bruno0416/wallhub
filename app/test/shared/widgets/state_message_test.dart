import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart' show ThemeMode;
import 'package:app/app/theme/theme.dart';
import 'package:app/shared/widgets/state_message.dart';
import 'package:app/shared/widgets/app_icons.dart';

import 'pump_app.dart';

void main() {
  testWidgets('shows title and body, no action by default', (tester) async {
    await pumpApp(
      tester,
      const StateMessage(title: 'Nothing here', body: 'Try another search.'),
    );
    expect(find.text('Nothing here'), findsOneWidget);
    expect(find.text('Try another search.'), findsOneWidget);
    expect(find.text('Retry'), findsNothing);
  });

  testWidgets('action button calls onAction', (tester) async {
    int taps = 0;
    await pumpApp(
      tester,
      StateMessage(
        kind: StateMessageKind.error,
        title: 'Could not load',
        actionLabel: 'Retry',
        onAction: () => taps++,
      ),
    );
    await tester.tap(find.text('Retry'));
    await tester.pump();
    expect(taps, 1);
  });

  testWidgets('action is hidden unless both label and callback exist', (
    tester,
  ) async {
    await pumpApp(
      tester,
      const StateMessage(title: 'Offline', actionLabel: 'Retry'),
    );
    expect(find.text('Retry'), findsNothing);
  });

  testWidgets('each kind picks its own default icon', (tester) async {
    for (final StateMessageKind kind in StateMessageKind.values) {
      await pumpApp(tester, StateMessage(kind: kind, title: kind.name));
      final Icon icon = tester.widget<Icon>(find.byType(Icon));
      final AppIcon expected = switch (kind) {
        StateMessageKind.empty => AppIcons.search,
        StateMessageKind.error => AppIcons.error,
        StateMessageKind.offline => AppIcons.wifiOff,
        StateMessageKind.rateLimited => AppIcons.warning,
      };
      expect(icon.icon, expected.regular, reason: kind.name);
    }
  });

  testWidgets('icon override wins and colours come from the scheme', (
    tester,
  ) async {
    await pumpApp(
      tester,
      StateMessage(
        kind: StateMessageKind.error,
        icon: AppIcons.warning,
        title: 'x',
      ),
    );
    final Icon icon = tester.widget<Icon>(find.byType(Icon));
    expect(icon.icon, AppIcons.warning.regular);
    expect(icon.color, lightColorTokens.error);

    await pumpApp(
      tester,
      const StateMessage(title: 'x'),
      themeMode: ThemeMode.dark,
    );
    await tester.pumpAndSettle();
    expect(
      tester.widget<Icon>(find.byType(Icon)).color,
      darkColorTokens.onSurfaceVariant,
    );
    final Text title = tester.widget<Text>(find.text('x'));
    expect(title.style!.color, darkColorTokens.onSurface);
  });

  testWidgets('survives 200 percent text scale in a small viewport', (
    tester,
  ) async {
    await pumpApp(
      tester,
      StateMessage(
        title: 'A fairly long title that needs to wrap on small screens',
        body: 'And an equally long explanation of what to do next, wrapping.',
        actionLabel: 'Retry',
        onAction: () {},
      ),
      textScale: 2.0,
      size: const Size(320, 480),
    );
    expect(tester.takeException(), isNull);
    expect(find.text('Retry'), findsOneWidget);
  });
}
