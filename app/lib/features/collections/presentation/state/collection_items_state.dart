import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/collections/presentation/state/collections_state.dart';
import 'package:app/shared/state/library_revision.dart';
import 'package:app/shared/state/library_list_state.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// The wallpapers of one collection, paged.
class CollectionItemsNotifier extends LibraryListNotifier {
  CollectionItemsNotifier(this.collectionId);

  final int collectionId;

  @override
  Future<List<LibraryItem>> fetch({
    required LibrarySort sort,
    required int offset,
    required int limit,
  }) => ref
      .read(collectionsRepositoryProvider)
      .items(collectionId, sort: sort, offset: offset, limit: limit);

  /// Removes a wallpaper from the collection: hides it at once, then writes.
  Future<void> remove(WallpaperSummary summary) async {
    removeLocal(summary.key);
    try {
      await ref
          .read(collectionsRepositoryProvider)
          .remove(collectionId, summary.key);
      ref.read(libraryRevisionProvider.notifier).bump();
    } catch (_) {
      await reload();
      rethrow;
    }
  }

  /// Puts a removed wallpaper back (undo).
  Future<void> restore(WallpaperSummary summary) async {
    await ref.read(collectionsRepositoryProvider).add(collectionId, summary);
    ref.read(libraryRevisionProvider.notifier).bump();
  }
}

final collectionItemsProvider =
    NotifierProvider.family<CollectionItemsNotifier, LibraryList, int>(
      CollectionItemsNotifier.new,
    );
