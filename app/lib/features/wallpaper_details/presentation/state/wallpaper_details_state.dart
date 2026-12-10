import 'package:app/core/bridge/engine.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/feed/presentation/state/feed_state.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/features/feed/domain/search_query_copy.dart';
import 'package:app/features/wallpaper_details/domain/wallpaper_details_repository.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Bound in the composition root; overridden with fakes in tests.
final wallpaperDetailsRepositoryProvider = Provider<WallpaperDetailsRepository>(
  (ref) => throw UnimplementedError('bound in app/bootstrap/dependencies.dart'),
);

/// Secondary metadata of one wallpaper (tags, uploader). The summary stays on screen when this
/// fails; the UI offers a retry through `ref.invalidate`.
final wallpaperDetailsProvider = FutureProvider.autoDispose
    .family<WallpaperDetail, WallpaperKey>(
      (ref, key) async {
        await ref.watch(engineProvider.future);
        return ref.read(wallpaperDetailsRepositoryProvider).detail(key);
      },
      // Failures are shown with a manual retry; no silent background retries.
      retry: (_, _) => null,
    );

/// Capabilities of the provider a wallpaper came from (null until the catalogue loads).
final providerCapabilitiesProvider = Provider.family<Capabilities?, String>((
  ref,
  providerId,
) {
  final catalog = ref.watch(providerCatalogProvider).value;
  if (catalog == null) return null;
  for (final info in catalog) {
    if (info.descriptor.id == providerId) return info.descriptor.capabilities;
  }
  return null;
});

/// Display name of a provider (falls back to the id until the catalogue loads).
final providerNameProvider = Provider.family<String, String>((ref, providerId) {
  final catalog = ref.watch(providerCatalogProvider).value;
  if (catalog != null) {
    for (final info in catalog) {
      if (info.descriptor.id == providerId) return info.descriptor.displayName;
    }
  }
  return providerId;
});

/// Feed key of the "similar wallpapers" feed of one wallpaper.
FeedKey similarFeedKey(WallpaperKey key) =>
    (providerId: key.providerId, context: 'similar:${key.externalId}');

/// Query for "more like this".
SearchQuery similarQuery(Capabilities? caps, WallpaperKey key) =>
    defaultQuery(caps).copyWith(similarTo: () => key.externalId);

/// Replaces the text and tags of [base] with a single required tag. Keeps the user's other
/// filters of the Explore feed.
SearchQuery tagQuery(SearchQuery base, String tag) => base.copyWith(
  text: '',
  requiredTags: [tag],
  uploader: () => null,
  tagId: () => null,
  similarTo: () => null,
);
