import 'package:app/core/bridge/generated/api/mirror.dart';

/// User collections (engine "folders"): many-to-many with wallpapers.
abstract interface class CollectionsRepository {
  Future<List<Folder>> list();

  /// Fails with ErrorKind.invalidInput (empty/too long) or ErrorKind.alreadyExists.
  Future<Folder> create(String name);
  Future<Folder> rename(int collectionId, String name);
  Future<void> delete(int collectionId);
  Future<List<LibraryItem>> items(
    int collectionId, {
    required LibrarySort sort,
    required int offset,
    required int limit,
  });
  Future<void> add(int collectionId, WallpaperSummary summary);
  Future<void> remove(int collectionId, WallpaperKey key);

  /// Ids of the collections that contain [key].
  Future<Set<int>> containing(WallpaperKey key);
}
