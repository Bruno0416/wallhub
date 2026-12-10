import 'package:app/app/navigation/router.dart';
import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/images/image_file_source.dart';
import 'package:app/features/colors/domain/color_matcher.dart';
import 'package:app/features/colors/presentation/screens/color_picker_screen.dart';
import 'package:app/features/colors/presentation/state/color_matcher_provider.dart';
import 'package:app/features/feed/domain/feed_repository.dart';
import 'package:app/features/feed/presentation/state/feed_state.dart';
import 'package:app/features/providers/domain/provider_repository.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/features/search/domain/search_history_repository.dart';
import 'package:app/features/search/presentation/screens/search_screen.dart';
import 'package:app/features/search/presentation/state/search_history_provider.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show Scaffold;

import '../../helpers/fake_images.dart';
import '../../helpers/pump_router_app.dart';
import '../../helpers/fake_rust.dart';

/// Records every query opened on a feed and answers pages from a script.
class FakeFeedRepository implements FeedRepository {
  /// (context, query) per `open`.
  final List<(String, SearchQuery)> opened = [];
  int nextPageCalls = 0;

  /// Outcome per `nextPage` call: a list of items (one page), or a [BridgeError]. Repeats the last.
  List<Object> pages = [const <WallpaperSummary>[]];

  @override
  Future<FeedHandle> open({
    required String providerId,
    required String context,
    required SearchQuery query,
  }) async {
    opened.add((context, query));
    return FeedHandle(
      feedId: BigInt.from(opened.length),
      generation: BigInt.from(opened.length),
    );
  }

  @override
  Future<FeedPage> nextPage({
    required BigInt feedId,
    required BigInt generation,
  }) async {
    final i = nextPageCalls < pages.length ? nextPageCalls : pages.length - 1;
    nextPageCalls++;
    final outcome = pages[i];
    if (outcome is BridgeError) throw outcome;
    final items = outcome as List<WallpaperSummary>;
    return FeedPage(
      generation: generation,
      items: items,
      page: nextPageCalls,
      endReached: i == pages.length - 1,
    );
  }

  @override
  Future<void> close(BigInt feedId) async {}
}

class FakeSearchHistory implements SearchHistoryRepository {
  FakeSearchHistory([List<String> texts = const []]) {
    for (final t in texts) {
      _entries.add(
        SearchHistoryEntry(
          id: _nextId++,
          providerId: 'wallhaven',
          text: t,
          usedAt: 0,
        ),
      );
    }
  }

  final List<SearchHistoryEntry> _entries = [];
  int _nextId = 1;
  final List<String> added = [];
  bool cleared = false;

  @override
  Future<void> add(String providerId, String text) async => added.add(text);

  @override
  Future<List<SearchHistoryEntry>> list(
    String providerId, {
    int limit = 20,
  }) async => List.of(_entries);

  @override
  Future<void> delete(int id) async => _entries.removeWhere((e) => e.id == id);

  @override
  Future<void> clear() async {
    cleared = true;
    _entries.clear();
  }
}

/// Palette matching by RGB distance (the real one is OKLab in the engine).
class FakeColorMatcher implements ColorMatcher {
  @override
  int? parseHex(String input) {
    var t = input.trim().replaceFirst('#', '');
    if (t.length == 3) t = t.split('').map((c) => '$c$c').join();
    if (t.length != 6) return null;
    return int.tryParse(t, radix: 16);
  }

  @override
  String formatHex(int rgb) =>
      '#${rgb.toRadixString(16).padLeft(6, '0').toUpperCase()}';

  @override
  ColorMatch? nearest(List<int> palette, int rgb) {
    if (palette.isEmpty) return null;
    int d(int a, int b) {
      final dr = ((a >> 16) & 255) - ((b >> 16) & 255);
      final dg = ((a >> 8) & 255) - ((b >> 8) & 255);
      final db = (a & 255) - (b & 255);
      return dr * dr + dg * dg + db * db;
    }

    var best = palette.first;
    for (final c in palette) {
      if (d(c, rgb) < d(best, rgb)) best = c;
    }
    final dist = d(best, rgb);
    return ColorMatch(
      requested: rgb,
      matched: best,
      distance: dist.toDouble(),
      quality: dist == 0
          ? ColorMatchQuality.exact
          : dist < 3000
          ? ColorMatchQuality.close
          : dist < 20000
          ? ColorMatchQuality.approximate
          : ColorMatchQuality.distant,
    );
  }
}

class FakeProviderRepository implements ProviderRepository {
  FakeProviderRepository({this.hasCredential = false, this.enabled});

  final bool hasCredential;
  final List<ContentRating>? enabled;

  @override
  Future<List<ProviderInfo>> list() async => [
    wallhavenInfo(hasCredential: hasCredential),
  ];

  @override
  Future<ProviderSettings> settings(String providerId) async =>
      ProviderSettings(
        providerId: providerId,
        enabledRatings:
            enabled ??
            [
              ContentRating.safe,
              ContentRating.sketchy,
              if (hasCredential) ContentRating.restricted,
            ],
      );

  @override
  Future<void> saveSettings(ProviderSettings settings) async {}

  @override
  Future<void> applyCredential(String providerId, String? secret) async {}

  @override
  Future<bool> validateCredential(String providerId, String secret) async =>
      true;
}

/// Everything a search/colours widget test needs.
class SearchHarness {
  SearchHarness({FakeSearchHistory? history, FakeProviderRepository? providers})
    : history = history ?? FakeSearchHistory(),
      providers = providers ?? FakeProviderRepository();

  final feed = FakeFeedRepository();
  final FakeSearchHistory history;
  final FakeProviderRepository providers;
  final matcher = FakeColorMatcher();
  final images = FakeImageSource();

  /// Picker result of the last `/colour-picker` visit (null when backed out).
  int? pickerResult;

  /// Composition-root test bindings with this harness's fakes replacing the bridge ones. Riverpod
  /// refuses two overrides of one provider, so later entries win by provider identity.
  List<Override> get overrides => testDependencies(
    replacing: [
      feedRepositoryProvider.overrideWithValue(feed),
      searchHistoryRepositoryProvider.overrideWithValue(history),
      colorMatcherProvider.overrideWithValue(matcher),
      providerRepositoryProvider.overrideWithValue(providers),
      imageFileSourceProvider.overrideWithValue(images),
    ],
  );
}

/// Pumps a home page with a button that pushes [Routes.search] (and the colour picker), so a
/// test can check what `pop` does to the previous screen.
Future<GoRouter> pumpSearchApp(
  WidgetTester tester,
  SearchHarness h, {
  String initial = '/',
  Widget? home,
  double textScale = 1.0,
  Size size = const Size(400, 900),
}) async {
  final router = GoRouter(
    initialLocation: initial,
    routes: [
      GoRoute(
        path: '/',
        builder: (context, state) => home ?? const Scaffold(body: Text('home')),
      ),
      GoRoute(
        path: Routes.search,
        builder: (context, state) => const SearchScreen(),
      ),
      GoRoute(
        path: Routes.colorPicker,
        builder: (context, state) =>
            ColorPickerScreen(initialColor: state.extra as int?),
      ),
      GoRoute(
        path: Routes.wallpaper,
        builder: (context, state) =>
            const Scaffold(body: Text('wallpaper-route')),
      ),
      GoRoute(
        path: '/settings/provider/:id',
        builder: (context, state) =>
            const Scaffold(body: Text('provider-settings-route')),
      ),
    ],
  );
  await pumpRouterApp(
    tester,
    router,
    overrides: h.overrides,
    locale: const Locale('en'),
    textScale: textScale,
    size: size,
  );
  return router;
}
