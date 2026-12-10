import 'package:app/app/config/product.dart';
import 'package:app/core/bridge/engine.dart';
import 'package:app/core/bridge/generated/api/core.dart' as bridge;
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/images/bridge_image_file_source.dart';
import 'package:app/core/images/image_file_source.dart';
import 'package:app/features/collections/data/bridge_collections_repository.dart';
import 'package:app/features/collections/presentation/state/collections_state.dart';
import 'package:app/features/colors/data/bridge_color_matcher.dart';
import 'package:app/features/colors/presentation/state/color_matcher_provider.dart';
import 'package:app/features/downloads/data/bridge_downloads_repository.dart';
import 'package:app/features/downloads/data/datasources/media_store_data_source.dart';
import 'package:app/features/downloads/presentation/state/downloads_state.dart';
import 'package:app/features/feed/data/bridge_feed_repository.dart';
import 'package:app/features/feed/presentation/state/feed_state.dart';
import 'package:app/features/library/data/bridge_favorites_repository.dart';
import 'package:app/features/library/presentation/state/favorites_state.dart';
import 'package:app/features/providers/data/bridge_provider_repository.dart';
import 'package:app/features/providers/data/secure_credential_store.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/features/search/data/bridge_search_history_repository.dart';
import 'package:app/features/search/presentation/state/search_history_provider.dart';
import 'package:app/features/preferences/data/bridge_preferences_repository.dart';
import 'package:app/features/preferences/presentation/state/preferences_state.dart';
import 'package:app/features/wallpaper_details/data/bridge_wallpaper_details_repository.dart';
import 'package:app/features/wallpaper_details/presentation/state/wallpaper_details_state.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:package_info_plus/package_info_plus.dart';
import 'package:path_provider/path_provider.dart';

/// Base URL of the local fixture server for smoke tests (`--dart-define=FIXTURE_BASE_URL=...`).
/// The engine ignores overrides in release builds, so this cannot redirect a production app.
const _fixtureUrl = String.fromEnvironment('FIXTURE_BASE_URL');

final packageInfoProvider = FutureProvider<PackageInfo>(
  (ref) => PackageInfo.fromPlatform(),
);

/// Composition root: binds every domain contract to its engine-backed implementation.
List<Override> appDependencies() => [
  engineProvider.overrideWith(_startEngine),
  credentialStoreProvider.overrideWithValue(SecureCredentialStore()),
  ...bridgeRepositories(),
];

/// Engine-backed repositories only (no engine start, no platform credential store). Widget tests
/// combine these with a fake bridge API, a started engine and in-memory credentials.
List<Override> bridgeRepositories() => [
  imageFileSourceProvider.overrideWithValue(const BridgeImageFileSource()),
  feedRepositoryProvider.overrideWithValue(const BridgeFeedRepository()),
  providerRepositoryProvider.overrideWithValue(
    const BridgeProviderRepository(),
  ),
  preferencesRepositoryProvider.overrideWithValue(
    const BridgePreferencesRepository(),
  ),
  favoritesRepositoryProvider.overrideWithValue(
    const BridgeFavoritesRepository(),
  ),
  collectionsRepositoryProvider.overrideWithValue(
    const BridgeCollectionsRepository(),
  ),
  downloadsRepositoryProvider.overrideWithValue(
    const BridgeDownloadsRepository(),
  ),
  galleryPublisherProvider.overrideWithValue(const MediaStoreDataSource()),
  searchHistoryRepositoryProvider.overrideWithValue(
    const BridgeSearchHistoryRepository(),
  ),
  colorMatcherProvider.overrideWithValue(const BridgeColorMatcher()),
  wallpaperDetailsRepositoryProvider.overrideWithValue(
    const BridgeWallpaperDetailsRepository(),
  ),
];

/// Starts the engine once (idempotent across hot restarts) and loads stored credentials.
Future<CoreInfo> _startEngine(Ref ref) async {
  final support = await getApplicationSupportDirectory();
  final cache = await getApplicationCacheDirectory();
  final info = await ref.watch(packageInfoProvider.future);
  final core = await bridge.initCore(
    config: bridge.CoreConfigDto(
      dataDir: support.path,
      cacheDir: cache.path,
      userAgent: '${Product.name}/${info.version} (Android)',
      debugBaseUrls: [
        if (_fixtureUrl.isNotEmpty)
          bridge.BaseUrlOverride(providerId: 'wallhaven', baseUrl: _fixtureUrl),
      ],
    ),
  );
  final credentials = ref.read(credentialStoreProvider);
  final providers = ref.read(providerRepositoryProvider);
  for (final provider in await providers.list()) {
    final secret = await credentials.read(provider.descriptor.id);
    if (secret != null && secret.isNotEmpty) {
      await providers.applyCredential(provider.descriptor.id, secret);
    }
  }
  return core;
}
