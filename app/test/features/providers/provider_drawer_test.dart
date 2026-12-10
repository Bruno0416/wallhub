import 'package:app/features/providers/presentation/widgets/provider_drawer.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart' show ScaffoldState;

import '../../helpers/fake_rust.dart';
import '../../shared/widgets/wallpaper/test_app.dart';

void main() {
  setUp(() => installFakeRust(FakeRustLibApi()));

  Future<GlobalKey<ScaffoldState>> openDrawer(WidgetTester tester) async {
    final key = GlobalKey<ScaffoldState>();
    await pumpApp(
      tester,
      const SizedBox.shrink(),
      drawer: const ProviderDrawer(),
      scaffoldKey: key,
    );
    key.currentState!.openDrawer();
    await tester.pumpAndSettle();
    return key;
  }

  testWidgets('lists provider with status, library and app sections', (
    tester,
  ) async {
    await openDrawer(tester);
    expect(find.text('Providers'), findsOneWidget);
    expect(find.text('Wallhaven'), findsOneWidget);
    expect(find.text('Ready · API key optional'), findsOneWidget);
    for (final label in [
      'Favourites',
      'Collections',
      'Downloads',
      'Settings',
      'About and licences',
    ]) {
      expect(find.text(label), findsOneWidget);
    }
  });

  testWidgets('library shortcut navigates to the library tab and closes', (
    tester,
  ) async {
    final key = await openDrawer(tester);
    await tester.tap(find.text('Downloads'));
    await tester.pumpAndSettle();
    expect(find.text('route:/library?tab=downloads'), findsOneWidget);
    expect(key.currentState?.isDrawerOpen ?? false, isFalse);
  });

  testWidgets('provider settings gear opens that provider settings', (
    tester,
  ) async {
    await openDrawer(tester);
    await tester.tap(find.byIcon(AppIcons.settings.regular).first);
    await tester.pumpAndSettle();
    expect(find.text('route:/settings/provider/wallhaven'), findsOneWidget);
  });

  testWidgets('settings and about navigate', (tester) async {
    await openDrawer(tester);
    await tester.tap(find.text('About and licences'));
    await tester.pumpAndSettle();
    expect(find.text('route:/settings/about'), findsOneWidget);
  });
}
