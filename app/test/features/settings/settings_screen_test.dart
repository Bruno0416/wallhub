import 'package:app/app/config/product.dart';
import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/settings/presentation/screens/settings_screen.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:morph_expressive/morph_expressive.dart';

import '../library/library_test_support.dart';

void main() {
  late FeatureFakes fakes;

  setUp(() => fakes = FeatureFakes());

  Future<void> pump(
    WidgetTester tester, {
    Locale locale = const Locale('en'),
    double textScale = 1.0,
  }) async {
    await pumpFeature(
      tester,
      const SettingsScreen(),
      overrides: fakes.overrides,
      locale: locale,
      textScale: textScale,
      size: const Size(400, 4000),
    );
    await settle(tester);
  }

  Preferences lastSaved() => fakes.preferences.saved.last;

  testWidgets('shows every section', (tester) async {
    await pump(tester);
    for (final title in [
      'Appearance',
      'Language',
      'Providers',
      'Search',
      'Downloads',
      'Storage',
      'Privacy',
      'About',
    ]) {
      expect(find.text(title), findsWidgets, reason: title);
    }
  });

  testWidgets('theme change is persisted through the preferences repository', (
    tester,
  ) async {
    await pump(tester);
    await tester.tap(find.text('Dark'));
    await settle(tester);
    expect(lastSaved().theme, ThemePreference.dark);
    expect(fakes.preferences.current.theme, ThemePreference.dark);
    await tester.tap(find.text('Light'));
    await settle(tester);
    expect(lastSaved().theme, ThemePreference.light);
  });

  testWidgets('grid density is persisted', (tester) async {
    await pump(tester);
    await tester.tap(find.text('Compact'));
    await settle(tester);
    expect(lastSaved().density, GridDensity.compact);
  });

  testWidgets(
    'language: system default, English and Español map to the locale',
    (tester) async {
      await pump(tester);
      await tester.tap(find.text('Español'));
      await settle(tester);
      expect(lastSaved().locale, 'es');
      await tester.tap(find.text('English'));
      await settle(tester);
      expect(lastSaved().locale, 'en');
      // "System default" appears under Theme and Language; the last one is the language row.
      await tester.tap(find.text('System default').last);
      await settle(tester);
      expect(lastSaved().locale, isNull);
      expect(lastSaved().theme, ThemePreference.system);
    },
  );

  testWidgets('a failed save keeps the previous value and says so', (
    tester,
  ) async {
    await pump(tester);
    fakes.preferences.failSave = const BridgeError(
      kind: ErrorKind.databaseFailure,
    );
    await tester.tap(find.text('Dark'));
    await settle(tester);
    expect(find.text("Local data couldn't be read or saved."), findsOneWidget);
    expect(fakes.preferences.current.theme, ThemePreference.system);
  });

  testWidgets('search history can be turned off', (tester) async {
    await pump(tester);
    await tester.tap(find.text('Save search history'));
    await settle(tester);
    expect(lastSaved().searchHistoryEnabled, isFalse);
  });

  testWidgets('clearing history asks for confirmation', (tester) async {
    await pump(tester);
    await tester.tap(find.text('Clear search history').first);
    await settle(tester);
    expect(find.text('Clear search history?'), findsOneWidget);
    await tester.tap(find.text('Cancel'));
    await settle(tester);
    expect(fakes.history.clearCalls, 0);

    await tester.tap(find.text('Clear search history').first);
    await settle(tester);
    await tester.tap(find.widgetWithText(MorphButton, 'Clear'));
    await settle(tester);
    expect(fakes.history.clearCalls, 1);
    expect(find.text('Search history cleared'), findsOneWidget);
  });

  testWidgets('privacy section links to the same history action', (
    tester,
  ) async {
    await pump(tester);
    expect(find.textContaining('No tracking'), findsOneWidget);
    expect(
      find.textContaining('stored encrypted on this device'),
      findsOneWidget,
    );
    expect(find.text('Clear search history'), findsNWidgets(2));
  });

  testWidgets(
    'duplicate policy is persisted and the destination is read-only',
    (tester) async {
      await pump(tester);
      expect(find.text('Pictures/${Product.name}'), findsOneWidget);
      await tester.tap(find.text('Keep both copies'));
      await settle(tester);
      expect(lastSaved().duplicatePolicy, DuplicatePolicy.keepBoth);
    },
  );

  testWidgets('storage shows the cache size and clears it after confirming', (
    tester,
  ) async {
    await pump(tester);
    expect(find.text('3.0 MB of 500 MB'), findsOneWidget);
    await tester.tap(find.text('Clear image cache'));
    await settle(tester);
    await tester.tap(find.text('Cancel'));
    await settle(tester);
    expect(fakes.images.clearCalls, 0);

    await tester.tap(find.text('Clear image cache'));
    await settle(tester);
    await tester.tap(find.widgetWithText(MorphButton, 'Clear'));
    await settle(tester);
    expect(fakes.images.clearCalls, 1);
    expect(find.text('Image cache cleared'), findsOneWidget);
  });

  testWidgets('providers list opens provider settings', (tester) async {
    await pump(tester);
    expect(find.text('No API key'), findsOneWidget);
    await tester.tap(find.text('Wallhaven'));
    await settle(tester);
    expect(find.text('route:/settings/provider/wallhaven'), findsOneWidget);
  });

  testWidgets('provider row shows when a key was added', (tester) async {
    fakes.providers.hasCredential = true;
    await pump(tester);
    expect(find.text('API key added'), findsOneWidget);
  });

  testWidgets('about opens the About screen', (tester) async {
    await pump(tester);
    await tester.tap(find.text('About ${Product.name}'));
    await settle(tester);
    expect(find.text('route:/settings/about'), findsOneWidget);
  });

  testWidgets('Spanish at 200% text scale does not overflow', (tester) async {
    await pump(tester, locale: const Locale('es'), textScale: 2.0);
    expect(find.text('Ajustes'), findsOneWidget);
    expect(find.text('Idioma'), findsWidgets);
    // Only Flutter's debug note about a delegate lacking `es` may be reported.
    expect(
      '${tester.takeException() ?? 'Warning: This application'}',
      startsWith('Warning: This application'),
    );
  });
}
