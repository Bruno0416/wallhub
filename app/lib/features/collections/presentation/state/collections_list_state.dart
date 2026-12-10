import 'package:app/core/bridge/engine.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/collections/presentation/state/collections_state.dart';
import 'package:app/shared/state/library_revision.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// All collections with their item counts and cover thumbnails; reloads after any library write.
class CollectionsListNotifier extends AsyncNotifier<List<Folder>> {
  @override
  Future<List<Folder>> build() async {
    ref.watch(libraryRevisionProvider);
    await ref.watch(engineProvider.future);
    return ref.read(collectionsRepositoryProvider).list();
  }

  /// Throws the engine's error for an empty, too long or duplicate name.
  Future<Folder> create(String name) async {
    final created = await ref.read(collectionsRepositoryProvider).create(name);
    ref.read(libraryRevisionProvider.notifier).bump();
    return created;
  }

  Future<void> rename(int collectionId, String name) async {
    await ref.read(collectionsRepositoryProvider).rename(collectionId, name);
    ref.read(libraryRevisionProvider.notifier).bump();
  }

  Future<void> delete(int collectionId) async {
    await ref.read(collectionsRepositoryProvider).delete(collectionId);
    ref.read(libraryRevisionProvider.notifier).bump();
  }
}

final collectionsListProvider =
    AsyncNotifierProvider<CollectionsListNotifier, List<Folder>>(
      CollectionsListNotifier.new,
    );
