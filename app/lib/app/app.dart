import 'package:app/app/config/product.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:app/core/bridge/engine.dart';
import 'package:app/app/bootstrap/startup_error_screen.dart';
import 'package:app/app/localization.dart';
import 'package:app/app/navigation/router.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/features/preferences/presentation/state/preferences_state.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

final routerProvider = Provider<GoRouter>((ref) {
  final router = buildRouter();
  ref.onDispose(router.dispose);
  return router;
});

/// Locale chosen in settings; null follows the system (fallback English).
Locale? localeFromPreference(String? tag) {
  if (tag == null || tag.isEmpty) return null;
  final parts = tag.split(RegExp('[-_]'));
  return Locale(parts.first, parts.length > 1 ? parts[1] : null);
}

ThemeMode themeModeOf(ThemePreference? p) => switch (p) {
  ThemePreference.light => ThemeMode.light,
  ThemePreference.dark => ThemeMode.dark,
  _ => ThemeMode.system,
};

class App extends ConsumerWidget {
  const App({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final core = ref.watch(engineProvider);
    final prefs = ref.watch(preferencesProvider).value;
    final common = (
      theme: AppTheme.light(),
      darkTheme: AppTheme.dark(),
      themeMode: themeModeOf(prefs?.theme),
      locale: localeFromPreference(prefs?.locale),
    );
    if (core.hasError) {
      return MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: common.theme,
        darkTheme: common.darkTheme,
        themeMode: common.themeMode,
        localizationsDelegates: appLocalizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        builder: AppTheme.builder,
        home: StartupErrorScreen(onRetry: () => ref.invalidate(engineProvider)),
      );
    }
    return MaterialApp.router(
      debugShowCheckedModeBanner: false,
      title: Product.name,
      theme: common.theme,
      darkTheme: common.darkTheme,
      themeMode: common.themeMode,
      themeAnimationDuration: AppTheme.themeAnimationDuration,
      themeAnimationCurve: AppTheme.themeAnimationCurve,
      locale: common.locale,
      localizationsDelegates: appLocalizationsDelegates,
      supportedLocales: AppLocalizations.supportedLocales,
      localeListResolutionCallback: _resolveLocale,
      builder: AppTheme.builder,
      routerConfig: ref.watch(routerProvider),
    );
  }

  /// First supported system language (any region), else English.
  static Locale _resolveLocale(
    List<Locale>? locales,
    Iterable<Locale> supported,
  ) {
    for (final l in locales ?? const <Locale>[]) {
      for (final s in supported) {
        if (s.languageCode == l.languageCode) {
          return Locale(l.languageCode, l.countryCode);
        }
      }
    }
    return const Locale('en');
  }
}
