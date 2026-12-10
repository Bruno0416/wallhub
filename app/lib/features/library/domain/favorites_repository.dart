import 'package:app/core/bridge/generated/api/mirror.dart';

abstract interface class FavoritesRepository {
  /// Returns the resulting favourite state.
  Future<bool> setFavorite(WallpaperSummary summary, {required bool favorite});
  Future<List<WallpaperKey>> keys();
  Future<List<LibraryItem>> list({
    required LibrarySort sort,
    required int offset,
    required int limit,
  });
}
