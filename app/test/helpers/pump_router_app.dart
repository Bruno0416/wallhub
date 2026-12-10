import 'package:app/app/localization.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show MaterialApp, ThemeMode;

import 'fake_images.dart';

/// Pumps [router] inside a `ProviderScope` and a `MaterialApp.router` wired like the real app:
/// the app themes, the shared [appLocalizationsDelegates], and `AppTheme.builder`.
///
/// Also sets a 1.0 pixel-ratio test view of [size], disposes [router] after the test and clears
/// the static image caches so tests do not leak resolved image paths into each other.
Future<void> pumpRouterApp(
  WidgetTester tester,
  GoRouter router, {
  List<Override> overrides = const [],
  Locale locale = const Locale('en'),
  double textScale = 1.0,
  Size size = const Size(400, 900),
}) async {
  tester.view.physicalSize = size;
  tester.view.devicePixelRatio = 1.0;
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);
  addTearDown(router.dispose);
  resetImageCaches();
  await tester.pumpWidget(
    ProviderScope(
      overrides: overrides,
      child: MaterialApp.router(
        routerConfig: router,
        theme: AppTheme.light(),
        darkTheme: AppTheme.dark(),
        themeMode: ThemeMode.light,
        locale: locale,
        localizationsDelegates: appLocalizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        builder: (context, child) => MediaQuery(
          data: MediaQuery.of(context)
              .copyWith(textScaler: TextScaler.linear(textScale)),
          child: AppTheme.builder(context, child),
        ),
      ),
    ),
  );
}
