import 'package:app/app/navigation/app_shell.dart';
import 'package:app/app/navigation/router.dart';
import 'package:app/features/providers/presentation/widgets/provider_drawer.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show Scaffold, ScaffoldState;

import '../../helpers/fake_rust.dart';
import '../../helpers/pump_router_app.dart';

/// A destination with state that only survives while its branch is kept alive.
class _Page extends StatefulWidget {
  const _Page(this.name);

  final String name;

  @override
  State<_Page> createState() => _PageState();
}

class _PageState extends State<_Page> {
  int taps = 0;

  @override
  Widget build(BuildContext context) => GestureDetector(
    onTap: () => setState(() => taps++),
    behavior: HitTestBehavior.opaque,
    child: Center(
      child: Text('${widget.name}:$taps', textDirection: TextDirection.ltr),
    ),
  );
}

GoRouter _router() => GoRouter(
  initialLocation: Routes.explore,
  routes: [
    StatefulShellRoute.indexedStack(
      builder: (context, state, shell) => AppShell(navigationShell: shell),
      branches: [
        for (final (path, name) in [
          (Routes.explore, 'explore'),
          (Routes.library, 'library'),
          (Routes.colors, 'colors'),
        ])
          StatefulShellBranch(
            routes: [
              GoRoute(path: path, builder: (context, state) => _Page(name)),
            ],
          ),
      ],
    ),
  ],
);

Future<GoRouter> _pump(WidgetTester tester) async {
  final router = _router();
  await pumpRouterApp(tester, router, overrides: testDependencies());
  await tester.pumpAndSettle();
  return router;
}

void main() {
  setUpAll(() => installFakeRust(FakeRustLibApi()));

  testWidgets('shows three destinations and starts on Explore', (tester) async {
    await _pump(tester);
    expect(find.text('Explore'), findsOneWidget);
    expect(find.text('Library'), findsOneWidget);
    expect(find.text('Colours'), findsOneWidget);
    expect(find.text('explore:0'), findsOneWidget);
  });

  testWidgets('switching destinations preserves each branch state', (
    tester,
  ) async {
    final router = await _pump(tester);

    await tester.tap(find.text('explore:0'));
    await tester.pump();
    await tester.tap(find.text('explore:1'));
    await tester.pump();
    expect(find.text('explore:2'), findsOneWidget);

    await tester.tap(find.text('Library'));
    await tester.pumpAndSettle();
    expect(router.state.uri.path, Routes.library);
    expect(find.text('library:0'), findsOneWidget);
    await tester.tap(find.text('library:0'));
    await tester.pump();

    await tester.tap(find.text('Colours'));
    await tester.pumpAndSettle();
    expect(router.state.uri.path, Routes.colors);
    expect(find.text('colors:0'), findsOneWidget);

    await tester.tap(find.text('Explore'));
    await tester.pumpAndSettle();
    expect(router.state.uri.path, Routes.explore);
    expect(find.text('explore:2'), findsOneWidget);

    await tester.tap(find.text('Library'));
    await tester.pumpAndSettle();
    expect(find.text('library:1'), findsOneWidget);
  });

  for (final (label, path) in [
    ('Library', Routes.library),
    ('Colours', Routes.colors),
  ]) {
    testWidgets('back from $label returns to Explore', (tester) async {
      final router = await _pump(tester);
      await tester.tap(find.text(label));
      await tester.pumpAndSettle();
      expect(router.state.uri.path, path);

      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      expect(router.state.uri.path, Routes.explore);
      expect(find.text('explore:0'), findsOneWidget);
    });
  }

  testWidgets('the provider drawer opens from Explore', (tester) async {
    await _pump(tester);
    expect(find.byType(ProviderDrawer), findsNothing);

    tester.state<ScaffoldState>(find.byType(Scaffold)).openDrawer();
    await tester.pumpAndSettle();
    expect(find.byType(ProviderDrawer), findsOneWidget);
  });

  testWidgets('back with the drawer open closes it and stays in the app', (
    tester,
  ) async {
    final router = await _pump(tester);
    bool shellCanPop() => tester
        .widget<PopScope<Object?>>(
          find
              .descendant(
                of: find.byType(AppShell),
                matching: find.byWidgetPredicate((w) => w is PopScope),
              )
              .first,
        )
        .canPop;
    tester.state<ScaffoldState>(find.byType(Scaffold)).openDrawer();
    await tester.pumpAndSettle();
    // With predictive back the system leaves the app whenever the shell reports canPop.
    expect(shellCanPop(), isFalse);

    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(find.byType(ProviderDrawer), findsNothing);
    expect(router.state.uri.path, Routes.explore);
    expect(shellCanPop(), isTrue);
  });
}
