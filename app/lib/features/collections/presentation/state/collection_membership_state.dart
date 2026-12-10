import 'package:app/core/bridge/engine.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/collections/presentation/state/collections_state.dart';
import 'package:app/shared/state/library_revision.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Collections together with the ones that contain one wallpaper, for the "Add to collection"
/// sheet.
class CollectionMembership {
  const CollectionMembership({
    required this.collections,
    required this.memberOf,
  });

  final List<Folder> collections;
  final Set<int> memberOf;

  CollectionMembership copyWith({
    List<Folder>? collections,
    Set<int>? memberOf,
  }) => CollectionMembership(
    collections: collections ?? this.collections,
    memberOf: memberOf ?? this.memberOf,
  );
}

class CollectionMembershipNotifier extends AsyncNotifier<CollectionMembership> {
  CollectionMembershipNotifier(this.key);

  final WallpaperKey key;

  @override
  Future<CollectionMembership> build() async {
    await ref.watch(engineProvider.future);
    final repository = ref.read(collectionsRepositoryProvider);
    final collections = await repository.list();
    final containing = await repository.containing(key);
    return CollectionMembership(collections: collections, memberOf: containing);
  }

  /// Adds or removes the wallpaper from [collection]. Optimistic; rolls back and rethrows on
  /// failure. Returns true when the wallpaper is now in the collection.
  Future<bool> toggle(Folder collection, WallpaperSummary summary) async {
    final current = state.requireValue;
    final id = collection.id.toInt();
    final add = !current.memberOf.contains(id);
    state = AsyncData(_apply(current, collection, add));
    final repository = ref.read(collectionsRepositoryProvider);
    try {
      if (add) {
        await repository.add(id, summary);
      } else {
        await repository.remove(id, key);
      }
    } catch (e) {
      state = AsyncData(current);
      rethrow;
    }
    ref.read(libraryRevisionProvider.notifier).bump();
    return add;
  }

  /// Creates a collection and puts the wallpaper in it. Throws the engine's error on a duplicate
  /// or invalid name, without changing the state.
  Future<Folder> createAndAdd(String name, WallpaperSummary summary) async {
    final repository = ref.read(collectionsRepositoryProvider);
    final created = await repository.create(name);
    ref.read(libraryRevisionProvider.notifier).bump();
    final current = state.requireValue;
    state = AsyncData(
      _apply(
        current.copyWith(collections: [created, ...current.collections]),
        created,
        true,
      ),
    );
    try {
      await repository.add(created.id.toInt(), summary);
    } catch (e) {
      // The collection exists but is empty.
      state = AsyncData(_apply(state.requireValue, created, false));
      rethrow;
    }
    ref.read(libraryRevisionProvider.notifier).bump();
    return created;
  }

  /// Local view of a membership change (the item count shown in the list).
  static CollectionMembership _apply(
    CollectionMembership m,
    Folder collection,
    bool add,
  ) {
    final id = collection.id.toInt();
    return CollectionMembership(
      collections: [
        for (final c in m.collections)
          if (c.id == collection.id)
            Folder(
              id: c.id,
              name: c.name,
              itemCount: (c.itemCount + (add ? 1 : -1)).clamp(0, 1 << 30),
              coverThumbs: c.coverThumbs,
              createdAt: c.createdAt,
              updatedAt: c.updatedAt,
            )
          else
            c,
      ],
      memberOf: add ? {...m.memberOf, id} : ({...m.memberOf}..remove(id)),
    );
  }
}

final collectionMembershipProvider = AsyncNotifierProvider.autoDispose
    .family<CollectionMembershipNotifier, CollectionMembership, WallpaperKey>(
      CollectionMembershipNotifier.new,
      retry: (_, _) => null,
    );
