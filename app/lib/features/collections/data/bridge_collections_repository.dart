import 'package:app/core/bridge/generated/api/library.dart' as bridge;
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/collections/domain/collections_repository.dart';

class BridgeCollectionsRepository implements CollectionsRepository {
  const BridgeCollectionsRepository();

  @override
  Future<List<Folder>> list() => bridge.foldersList();

  @override
  Future<Folder> create(String name) => bridge.folderCreate(name: name);

  @override
  Future<Folder> rename(int collectionId, String name) =>
      bridge.folderRename(folderId: collectionId, name: name);

  @override
  Future<void> delete(int collectionId) =>
      bridge.folderDelete(folderId: collectionId);

  @override
  Future<List<LibraryItem>> items(
    int collectionId, {
    required LibrarySort sort,
    required int offset,
    required int limit,
  }) => bridge.folderItems(
    folderId: collectionId,
    sort: sort,
    offset: offset,
    limit: limit,
  );

  @override
  Future<void> add(int collectionId, WallpaperSummary summary) =>
      bridge.folderAdd(folderId: collectionId, summary: summary);

  @override
  Future<void> remove(int collectionId, WallpaperKey key) =>
      bridge.folderRemove(folderId: collectionId, key: key);

  @override
  Future<Set<int>> containing(WallpaperKey key) async => {
    for (final id in await bridge.foldersContaining(key: key)) id.toInt(),
  };
}
