import 'dart:typed_data';

import 'package:app/app/bootstrap/dependencies.dart';
import 'package:app/core/bridge/engine.dart';
import 'package:app/features/providers/domain/credential_store.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:app/core/bridge/generated/api/core.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/bridge/generated/frb_generated.dart';

/// Base fake of the generated bridge API. Unimplemented calls throw, so a test only overrides
/// what it exercises. Install with [installFakeRust]. Widget tests still run the real Dart
/// notifiers; only the Rust side is replaced.
class FakeRustLibApi extends Fake implements RustLibApi {
  @override
  Future<CoreInfo> crateApiCoreInitCore({
    required CoreConfigDto config,
  }) async => const CoreInfo(schemaVersion: 1, interruptedDownloads: 0);

  @override
  Future<List<ProviderInfo>> crateApiProvidersListProviders() async => [
    wallhavenInfo(),
  ];

  @override
  Future<Preferences> crateApiCoreGetPreferences() async => const Preferences(
    theme: ThemePreference.system,
    density: GridDensity.comfortable,
    searchHistoryEnabled: true,
    duplicatePolicy: DuplicatePolicy.skip,
  );

  @override
  Future<void> crateApiCoreSetPreferences({
    required Preferences preferences,
  }) async {}

  @override
  Future<List<WallpaperKey>> crateApiLibraryFavoriteKeys() async => const [];
}

/// Composition-root bindings for widget tests: real bridge-backed repositories talking to the
/// installed [FakeRustLibApi], an already-started engine and in-memory credentials.
///
/// [replacing] swaps individual bindings for feature fakes. Riverpod refuses two overrides of one
/// provider, so a later entry replaces the earlier one for the same provider.
List<Override> testDependencies({List<Override> replacing = const []}) {
  final byProvider = <Object, Override>{};
  for (final o in [
    ...bridgeRepositories(),
    engineProvider.overrideWith(
      (ref) async => const CoreInfo(schemaVersion: 1, interruptedDownloads: 0),
    ),
    credentialStoreProvider.overrideWithValue(MemoryCredentialStore()),
    ...replacing,
  ]) {
    // ignore: invalid_use_of_visible_for_testing_member
    byProvider[o.origin] = o;
  }
  return byProvider.values.toList();
}

class MemoryCredentialStore implements CredentialStore {
  final values = <String, String>{};

  @override
  Future<String?> read(String providerId) async => values[providerId];

  @override
  Future<void> write(String providerId, String secret) async =>
      values[providerId] = secret;

  @override
  Future<void> delete(String providerId) async => values.remove(providerId);
}

/// Installs [api] as the bridge implementation; safe to call from every `setUp`.
void installFakeRust(FakeRustLibApi api) {
  if (RustLib.instance.initialized) RustLib.dispose();
  RustLib.initMock(api: api);
}

const _palette = [
  0x660000,
  0x990000,
  0xcc0000,
  0xcc3333,
  0xea4c88,
  0x993399,
  0x663399,
  0x333399,
  0x0066cc,
  0x0099cc,
  0x66cccc,
  0x77cc33,
  0x669900,
  0x336600,
  0x666600,
  0x999900,
  0xcccc33,
  0xffff00,
  0xffcc33,
  0xff9900,
  0xff6600,
  0xcc6633,
  0x996633,
  0x663300,
  0x000000,
  0x999999,
  0xcccccc,
  0xffffff,
  0x424153,
];

ProviderInfo wallhavenInfo({bool hasCredential = false}) => ProviderInfo(
  hasCredential: hasCredential,
  descriptor: ProviderDescriptor(
    id: 'wallhaven',
    displayName: 'Wallhaven',
    websiteUrl: 'https://wallhaven.cc',
    auth: AuthMode.optionalApiKey,
    capabilities: Capabilities(
      textSearch: true,
      tagFilters: true,
      uploaderFilter: true,
      tagIdFilter: true,
      similar: true,
      fileTypes: [FileType.png, FileType.jpeg],
      categories: [
        WallpaperCategory.general,
        WallpaperCategory.anime,
        WallpaperCategory.people,
      ],
      defaultCategories: [
        WallpaperCategory.general,
        WallpaperCategory.anime,
        WallpaperCategory.people,
      ],
      ratings: [
        RatingCapability(rating: ContentRating.safe, requiresAuth: false),
        RatingCapability(rating: ContentRating.sketchy, requiresAuth: false),
        RatingCapability(rating: ContentRating.restricted, requiresAuth: true),
      ],
      sorts: [
        SortKey.dateAdded,
        SortKey.relevance,
        SortKey.random,
        SortKey.views,
        SortKey.favorites,
        SortKey.toplist,
      ],
      defaultSort: SortKey.dateAdded,
      sortOrder: true,
      timeRanges: [
        TimeRange.day,
        TimeRange.threeDays,
        TimeRange.week,
        TimeRange.month,
        TimeRange.threeMonths,
        TimeRange.sixMonths,
        TimeRange.year,
      ],
      defaultTimeRange: TimeRange.month,
      seededRandom: true,
      minResolution: true,
      exactResolutions: true,
      ratios: true,
      orientation: FilterSupport.localRefinement,
      colorPalette: Uint32List.fromList(_palette),
      fitScreen: FilterSupport.localRefinement,
      pagination: PaginationKind.page,
      pageSize: 24,
    ),
  ),
);

/// Deterministic sample wallpaper `i` (no network; URLs never fetched in widget tests).
WallpaperSummary sampleSummary(int i, {int width = 1440, int height = 3200}) =>
    WallpaperSummary(
      key: WallpaperKey(providerId: 'wallhaven', externalId: 'w$i'),
      width: width,
      height: height,
      fileSize: BigInt.from(1500000 + i),
      mime: 'image/jpeg',
      category: WallpaperCategory.general,
      rating: ContentRating.safe,
      thumbUrl: 'https://th.wallhaven.cc/small/w$i.jpg',
      previewUrl: 'https://th.wallhaven.cc/lg/w$i.jpg',
      originalUrl: 'https://w.wallhaven.cc/full/w$i.jpg',
      pageUrl: 'https://wallhaven.cc/w/w$i',
      colors: Uint32List.fromList(const [0x424153, 0x0066cc]),
      favorites: BigInt.from(10 + i),
      views: BigInt.from(100 + i),
      createdAt: 1765000000000 + i,
    );
