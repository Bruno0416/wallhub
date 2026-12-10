import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:app/core/bridge/engine.dart';
import 'package:app/features/library/domain/favorites_repository.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/shared/state/library_revision.dart';

final favoritesRepositoryProvider = Provider<FavoritesRepository>(
  (ref) => throw UnimplementedError('bound in app/bootstrap/dependencies.dart'),
);

/// Keys of all favourites, shared by every screen so the heart state is always in sync.
class FavoritesNotifier extends AsyncNotifier<Set<WallpaperKey>> {
  @override
  Future<Set<WallpaperKey>> build() async {
    await ref.watch(engineProvider.future);
    return (await ref.read(favoritesRepositoryProvider).keys()).toSet();
  }

  /// Optimistic toggle with rollback on failure. Returns the new state.
  Future<bool> toggle(WallpaperSummary summary) async {
    final current = state.value ?? <WallpaperKey>{};
    final makeFavorite = !current.contains(summary.key);
    state = AsyncData(
      makeFavorite
          ? {...current, summary.key}
          : ({...current}..remove(summary.key)),
    );
    try {
      final result = await ref
          .read(favoritesRepositoryProvider)
          .setFavorite(summary, favorite: makeFavorite);
      ref.read(libraryRevisionProvider.notifier).bump();
      return result;
    } catch (e) {
      state = AsyncData(current);
      rethrow;
    }
  }
}

final favoritesProvider =
    AsyncNotifierProvider<FavoritesNotifier, Set<WallpaperKey>>(
      FavoritesNotifier.new,
    );

/// Whether one wallpaper is a favourite (rebuilds only that tile).
final isFavoriteProvider = Provider.family<bool, WallpaperKey>(
  (ref, key) => ref.watch(
    favoritesProvider.select((s) => s.value?.contains(key) ?? false),
  ),
);
