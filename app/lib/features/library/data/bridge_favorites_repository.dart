import 'package:app/core/bridge/generated/api/library.dart' as bridge;
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/library/domain/favorites_repository.dart';

class BridgeFavoritesRepository implements FavoritesRepository {
  const BridgeFavoritesRepository();

  @override
  Future<bool> setFavorite(
    WallpaperSummary summary, {
    required bool favorite,
  }) => bridge.favoriteSet(summary: summary, favorite: favorite);

  @override
  Future<List<WallpaperKey>> keys() => bridge.favoriteKeys();

  @override
  Future<List<LibraryItem>> list({
    required LibrarySort sort,
    required int offset,
    required int limit,
  }) => bridge.favoritesList(sort: sort, offset: offset, limit: limit);
}
