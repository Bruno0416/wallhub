import 'dart:async';

import 'package:app/app/navigation/router.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/images/image_file_source.dart';
import 'package:app/core/bridge/engine.dart';
import 'package:app/features/collections/presentation/state/collections_state.dart';
import 'package:app/features/downloads/presentation/state/downloads_state.dart';
import 'package:app/features/library/domain/favorites_repository.dart';

import '../collections/collections_test_support.dart';
import '../downloads/downloads_test_support.dart';
import '../../helpers/fake_images.dart';
import '../../helpers/pump_router_app.dart';
import '../../helpers/fake_rust.dart';

import 'package:app/features/providers/domain/provider_repository.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/features/search/domain/search_history_repository.dart';
import 'package:app/features/search/presentation/state/search_history_provider.dart';
import 'package:app/features/preferences/domain/preferences_repository.dart';
import 'package:app/features/preferences/presentation/state/preferences_state.dart';
import 'package:app/features/library/presentation/state/favorites_state.dart';
import 'package:flutter/widgets.dart';
import 'package:morph_expressive/morph_expressive.dart' show MorphIconButton;
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show Scaffold;

/// In-memory favourites in "added" order (oldest first); `list` honours sort, offset and limit.
class FakeFavorites implements FavoritesRepository {
  FakeFavorites([List<WallpaperSummary> initial = const []])
    : _items = [...initial];

  final List<WallpaperSummary> _items;
  final List<(int, int)> pages = [];
  Object? failList;
  Object? failSet;

  List<WallpaperSummary> get items => List.unmodifiable(_items);

  @override
  Future<List<WallpaperKey>> keys() async => [for (final s in _items) s.key];

  @override
  Future<bool> setFavorite(
    WallpaperSummary summary, {
    required bool favorite,
  }) async {
    if (failSet != null) throw failSet!;
    _items.removeWhere((s) => s.key == summary.key);
    if (favorite) _items.add(summary);
    return favorite;
  }

  @override
  Future<List<LibraryItem>> list({
    required LibrarySort sort,
    required int offset,
    required int limit,
  }) async {
    pages.add((offset, limit));
    if (failList != null) throw failList!;
    final ordered = sort == LibrarySort.newestFirst
        ? _items.reversed.toList()
        : _items;
    return [
      for (final s in ordered.skip(offset).take(limit))
        LibraryItem(summary: s, isFavorite: true, addedAt: 0),
    ];
  }
}

/// Pumps [home] under a router whose other routes show `route:<location>`, so navigation can be
/// asserted. Returns the router.
Future<GoRouter> pumpFeature(
  WidgetTester tester,
  Widget home, {
  required List<Override> overrides,
  Locale locale = const Locale('en'),
  double textScale = 1.0,
  Size size = const Size(400, 900),
  String initialLocation = '/',
}) async {
  Widget stub(GoRouterState state) => Center(
    child: Text('route:${state.uri}', textDirection: TextDirection.ltr),
  );
  final router = GoRouter(
    initialLocation: initialLocation,
    routes: [
      GoRoute(
        path: '/',
        builder: (context, state) => Scaffold(body: home),
      ),
      for (final path in [
        Routes.explore,
        Routes.wallpaper,
        Routes.library,
        Routes.settings,
        Routes.about,
        '/settings/provider/:id',
        '/library/collection/:id',
      ])
        GoRoute(path: path, builder: (context, state) => stub(state)),
    ],
  );
  await pumpRouterApp(
    tester,
    router,
    overrides: overrides,
    locale: locale,
    textScale: textScale,
    size: size,
  );
  return router;
}

/// Settles a pending frame sequence without waiting for endless animations.
Future<void> settle(WidgetTester tester) async {
  for (var i = 0; i < 6; i++) {
    await tester.pump(const Duration(milliseconds: 100));
  }
}

/// Preferences held in memory; every save is recorded.
class FakePreferences implements PreferencesRepository {
  FakePreferences([Preferences? initial])
    : current =
          initial ??
          const Preferences(
            theme: ThemePreference.system,
            density: GridDensity.comfortable,
            searchHistoryEnabled: true,
            duplicatePolicy: DuplicatePolicy.skip,
          );

  Preferences current;
  final List<Preferences> saved = [];
  Object? failSave;

  @override
  Future<Preferences> load() async => current;

  @override
  Future<void> save(Preferences preferences) async {
    if (failSave != null) throw failSave!;
    current = preferences;
    saved.add(preferences);
  }
}

/// Providers with scriptable key validation. [validation] is a bool (accepted or rejected) or an
/// error to throw.
class FakeProviders implements ProviderRepository {
  FakeProviders({this.hasCredential = false, List<ContentRating>? enabled})
    : enabled = enabled ?? [ContentRating.safe, ContentRating.sketchy];

  bool hasCredential;
  List<ContentRating> enabled;
  Object validation = true;

  /// When set, validation waits for it (to observe the "checking" state).
  Completer<void>? gate;
  final List<String> validated = [];
  final List<String?> applied = [];
  final List<List<ContentRating>> savedRatings = [];

  @override
  Future<List<ProviderInfo>> list() async => [
    wallhavenInfo(hasCredential: hasCredential),
  ];

  @override
  Future<ProviderSettings> settings(String providerId) async =>
      ProviderSettings(providerId: providerId, enabledRatings: [...enabled]);

  @override
  Future<void> saveSettings(ProviderSettings settings) async {
    enabled = [...settings.enabledRatings];
    savedRatings.add(enabled);
  }

  @override
  Future<void> applyCredential(String providerId, String? secret) async {
    applied.add(secret);
    hasCredential = secret != null;
  }

  @override
  Future<bool> validateCredential(String providerId, String secret) async {
    validated.add(secret);
    await gate?.future;
    final result = validation;
    if (result is bool) return result;
    throw result;
  }
}

class FakeHistory implements SearchHistoryRepository {
  int clearCalls = 0;

  @override
  Future<void> add(String providerId, String text) async {}

  @override
  Future<List<SearchHistoryEntry>> list(
    String providerId, {
    int limit = 20,
  }) async => const [];

  @override
  Future<void> delete(int id) async {}

  @override
  Future<void> clear() async => clearCalls++;
}

/// Every fake a library-area screen can need, with defaults; tests adjust fields before pumping.
class FeatureFakes {
  FeatureFakes({
    FakeFavorites? favorites,
    FakeCollections? collections,
    FakeDownloads? downloads,
    FakeGallery? gallery,
    FakeProviders? providers,
    FakePreferences? preferences,
  }) : favorites = favorites ?? FakeFavorites(),
       collections = collections ?? FakeCollections(),
       downloads = downloads ?? FakeDownloads(),
       gallery = gallery ?? FakeGallery(),
       providers = providers ?? FakeProviders(),
       preferences = preferences ?? FakePreferences();

  final FakeFavorites favorites;
  final FakeCollections collections;
  final FakeDownloads downloads;
  final FakeGallery gallery;
  final FakeProviders providers;
  final FakePreferences preferences;
  final images = FakeImageSource();
  final history = FakeHistory();
  final credentials = MemoryCredentialStore();

  List<Override> get overrides => [
    engineProvider.overrideWith(
      (ref) async => const CoreInfo(schemaVersion: 1, interruptedDownloads: 0),
    ),
    credentialStoreProvider.overrideWithValue(credentials),
    imageFileSourceProvider.overrideWithValue(images),
    favoritesRepositoryProvider.overrideWithValue(favorites),
    collectionsRepositoryProvider.overrideWithValue(collections),
    downloadsRepositoryProvider.overrideWithValue(downloads),
    galleryPublisherProvider.overrideWithValue(gallery),
    providerRepositoryProvider.overrideWithValue(providers),
    preferencesRepositoryProvider.overrideWithValue(preferences),
    searchHistoryRepositoryProvider.overrideWithValue(history),
  ];
}

/// The first widget that carries [label] as its semantic label or tooltip: a `Semantics` node or
/// a Morph icon button. Works without enabling the semantics tree.
Finder byLabel(Pattern label) {
  bool matches(String? text) =>
      text != null &&
      (label is RegExp ? label.hasMatch(text) : text == label.toString());
  return find
      .byWidgetPredicate(
        (w) =>
            (w is Semantics && matches(w.properties.label)) ||
            (w is MorphIconButton &&
                (matches(w.tooltip) || matches(w.semanticLabel))),
      )
      .first;
}
