import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/library/presentation/state/favorites_state.dart';
import 'package:app/shared/state/library_list_state.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// The favourites tab: favourites paged from the library, newest or oldest first.
class FavoritesListNotifier extends LibraryListNotifier {
  @override
  Future<List<LibraryItem>> fetch({
    required LibrarySort sort,
    required int offset,
    required int limit,
  }) => ref
      .read(favoritesRepositoryProvider)
      .list(sort: sort, offset: offset, limit: limit);

  /// Removes a favourite: hides it at once, then writes. Rolls the list back if writing fails.
  Future<void> remove(WallpaperSummary summary) async {
    removeLocal(summary.key);
    try {
      await _setFavorite(summary, favorite: false);
    } catch (_) {
      await reload();
      rethrow;
    }
  }

  /// Puts a removed favourite back (undo).
  Future<void> restore(WallpaperSummary summary) =>
      _setFavorite(summary, favorite: true);

  Future<void> _setFavorite(
    WallpaperSummary summary, {
    required bool favorite,
  }) async {
    // The shared favourites set must be loaded before toggling, or the toggle would invert.
    final keys = await ref.read(favoritesProvider.future);
    if (keys.contains(summary.key) != favorite) {
      await ref.read(favoritesProvider.notifier).toggle(summary);
    }
  }
}

final favoritesListProvider =
    NotifierProvider<FavoritesListNotifier, LibraryList>(
      FavoritesListNotifier.new,
    );
