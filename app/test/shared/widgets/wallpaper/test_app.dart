import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show Scaffold, ScaffoldState;
import 'package:app/core/images/image_file_source.dart';
import 'package:app/features/feed/domain/feed_repository.dart';
import 'package:app/features/feed/presentation/state/feed_state.dart';
import 'package:app/features/library/domain/favorites_repository.dart';
import 'package:app/features/library/presentation/state/favorites_state.dart';

import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

import '../../../helpers/fake_rust.dart';
import '../../../helpers/pump_router_app.dart';

/// Fake engine for the wallpaper UI: records opened queries and scripted pages, serves images
/// and favourites. Bind with [overrides].
class FakeEngine
    implements FeedRepository, FavoritesRepository, ImageFileSource {
  final List<SearchQuery> opened = [];
  int nextPageCalls = 0;
  int imageFileCalls = 0;
  final List<bool> favoriteCalls = [];

  /// Scripted outcome per `nextPage` call: a [FeedPage] or a [BridgeError] (the last repeats).
  List<Object> pages = [];

  /// Result of `file`: a path, or null to fail with a BridgeError.
  String? imagePath;

  List<Override> get overrides => [
    feedRepositoryProvider.overrideWithValue(this),
    favoritesRepositoryProvider.overrideWithValue(this),
    imageFileSourceProvider.overrideWithValue(this),
  ];

  @override
  Future<FeedHandle> open({
    required String providerId,
    required String context,
    required SearchQuery query,
  }) async {
    opened.add(query);
    return FeedHandle(
      feedId: BigInt.one,
      generation: BigInt.from(opened.length),
    );
  }

  @override
  Future<FeedPage> nextPage({
    required BigInt feedId,
    required BigInt generation,
  }) async {
    final index = nextPageCalls < pages.length
        ? nextPageCalls
        : pages.length - 1;
    nextPageCalls++;
    final outcome = pages[index];
    if (outcome is BridgeError) throw outcome;
    final page = outcome as FeedPage;
    return FeedPage(
      generation: generation,
      items: page.items,
      page: page.page,
      lastPage: page.lastPage,
      total: page.total,
      endReached: page.endReached,
      refinement: page.refinement,
    );
  }

  @override
  Future<void> close(BigInt feedId) async {}

  @override
  Future<String> file({
    required String providerId,
    required String url,
    required ImageKind kind,
  }) async {
    imageFileCalls++;
    final path = imagePath;
    if (path == null) throw const BridgeError(kind: ErrorKind.offline);
    return path;
  }

  @override
  Future<CacheStats> stats() => throw UnimplementedError();

  @override
  Future<void> clear() async {}

  @override
  Future<bool> setFavorite(
    WallpaperSummary summary, {
    required bool favorite,
  }) async {
    favoriteCalls.add(favorite);
    return favorite;
  }

  @override
  Future<List<WallpaperKey>> keys() async => const [];

  @override
  Future<List<LibraryItem>> list({
    required LibrarySort sort,
    required int offset,
    required int limit,
  }) async => const [];
}

FeedPage pageOf(
  int count, {
  int start = 0,
  bool end = false,
  RefinementStatus? refinement,
}) => FeedPage(
  generation: BigInt.zero,
  items: [for (var i = start; i < start + count; i++) sampleSummary(i)],
  page: 1,
  endReached: end,
  refinement: refinement,
);

/// Pumps [child] under a real router so navigation can be asserted: `/` shows [child] inside a
/// Scaffold (like the shell) and every other [stubs] path shows its own marker text.
Future<GoRouter> pumpApp(
  WidgetTester tester,
  Widget child, {
  Widget? drawer,
  GlobalKey<ScaffoldState>? scaffoldKey,
  Locale? locale,
  List<String> stubs = const [
    '/search',
    '/wallpaper',
    '/library',
    '/settings',
    '/settings/about',
    '/settings/provider/wallhaven',
  ],
  FakeEngine? engine,
  List<Override> overrides = const [],
  double textScale = 1.0,
  Size size = const Size(400, 800),
}) async {
  final router = GoRouter(
    routes: [
      GoRoute(
        path: '/',
        builder: (context, state) =>
            Scaffold(key: scaffoldKey, drawer: drawer, body: child),
      ),
      for (final path in stubs)
        GoRoute(
          path: path,
          builder: (context, state) => Scaffold(
            body: Text('route:${state.uri}', textDirection: TextDirection.ltr),
          ),
        ),
    ],
  );
  // Repositories this suite does not fake are bridge-backed on the installed fake API; the
  // fakes of [engine] replace feed, favourites and images (one scope: Riverpod resolves a
  // provider's dependencies in its own container, so nested scopes would not reach them).
  await pumpRouterApp(
    tester,
    router,
    overrides: testDependencies(
      replacing: [...(engine ?? FakeEngine()).overrides, ...overrides],
    ),
    locale: locale ?? const Locale('en'),
    textScale: textScale,
    size: size,
  );
  return router;
}
