import 'dart:async';

import 'package:app/core/bridge/engine.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/shared/state/library_revision.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

enum LibraryListLoad { idle, loading, error }

/// A paged, sortable list of library items (favourites or the items of one collection).
class LibraryList {
  const LibraryList({
    this.items = const [],
    this.sort = LibrarySort.newestFirst,
    this.load = LibraryListLoad.loading,
    this.error,
    this.endReached = false,
    this.initialised = false,
  });

  final List<LibraryItem> items;
  final LibrarySort sort;
  final LibraryListLoad load;
  final Object? error;
  final bool endReached;

  /// True once the first page (or the first failure) has arrived.
  final bool initialised;

  bool get isEmpty => initialised && items.isEmpty && error == null;
  bool get hasInitialError => items.isEmpty && error != null;
  bool get canLoadMore =>
      initialised && load == LibraryListLoad.idle && !endReached;

  LibraryList copyWith({
    List<LibraryItem>? items,
    LibrarySort? sort,
    LibraryListLoad? load,
    Object? Function()? error,
    bool? endReached,
    bool? initialised,
  }) => LibraryList(
    items: items ?? this.items,
    sort: sort ?? this.sort,
    load: load ?? this.load,
    error: error != null ? error() : this.error,
    endReached: endReached ?? this.endReached,
    initialised: initialised ?? this.initialised,
  );
}

/// Offset/limit paging over a library source. Reloads (keeping the loaded depth, so the scroll
/// position survives) whenever [libraryRevisionProvider] changes.
abstract class LibraryListNotifier extends Notifier<LibraryList> {
  static const pageSize = 30;

  int _generation = 0;

  /// One page from the repository.
  Future<List<LibraryItem>> fetch({
    required LibrarySort sort,
    required int offset,
    required int limit,
  });

  @override
  LibraryList build() {
    ref.listen(libraryRevisionProvider, (_, _) => unawaited(reload()));
    Future.microtask(() {
      if (ref.mounted) unawaited(_loadFrom(0, pageSize, replace: true));
    });
    return const LibraryList();
  }

  Future<void> loadMore() async {
    if (!state.canLoadMore) return;
    await _loadFrom(state.items.length, pageSize, replace: false);
  }

  /// Fetches again from the start, as deep as already loaded.
  Future<void> reload() {
    final depth = state.items.length;
    return _loadFrom(0, depth < pageSize ? pageSize : depth, replace: true);
  }

  /// Retries after a failure: the first page again when nothing loaded, else the next page.
  Future<void> retry() =>
      state.items.isEmpty ? _loadFrom(0, pageSize, replace: true) : loadMore();

  Future<void> setSort(LibrarySort sort) {
    if (sort == state.sort) return Future.value();
    state = LibraryList(sort: sort);
    return _loadFrom(0, pageSize, replace: true);
  }

  /// Hides one item right away (the repository write follows or has happened).
  void removeLocal(WallpaperKey key) {
    state = state.copyWith(
      items: [
        for (final item in state.items)
          if (item.summary.key != key) item,
      ],
    );
  }

  Future<void> _loadFrom(int offset, int limit, {required bool replace}) async {
    final generation = replace ? ++_generation : _generation;
    state = state.copyWith(load: LibraryListLoad.loading, error: () => null);
    final sort = state.sort;
    try {
      await ref.read(engineProvider.future);
      final page = await fetch(sort: sort, offset: offset, limit: limit);
      if (!ref.mounted || generation != _generation || sort != state.sort) {
        return;
      }
      state = state.copyWith(
        items: replace ? page : [...state.items, ...page],
        load: LibraryListLoad.idle,
        endReached: page.length < limit,
        initialised: true,
      );
    } catch (e) {
      if (!ref.mounted || generation != _generation) return;
      state = state.copyWith(
        load: LibraryListLoad.error,
        error: () => e,
        initialised: true,
      );
    }
  }
}
