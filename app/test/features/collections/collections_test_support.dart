import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/collections/domain/collections_repository.dart';

/// In-memory collections. Names are validated like the engine: empty is `invalidInput`,
/// a case-insensitive duplicate is `alreadyExists`.
class FakeCollections implements CollectionsRepository {
  FakeCollections({List<(String, List<WallpaperSummary>)> initial = const []}) {
    for (final (name, items) in initial) {
      final id = _nextId++;
      _names[id] = name;
      _items[id] = [...items];
    }
  }

  int _nextId = 1;
  final Map<int, String> _names = {};
  final Map<int, List<WallpaperSummary>> _items = {};
  final List<(int, int)> pages = [];
  final List<String> deleted = [];

  List<WallpaperSummary> itemsOf(int id) => List.unmodifiable(_items[id]!);
  Iterable<String> get names => _names.values;

  Folder _folder(int id) {
    final items = _items[id]!;
    return Folder(
      id: id,
      name: _names[id]!,
      itemCount: items.length,
      coverThumbs: [
        for (final s in items.reversed.take(4))
          CoverThumb(providerId: s.key.providerId, url: s.thumbUrl),
      ],
      createdAt: id,
      updatedAt: id,
    );
  }

  void _validate(String name, {int? except}) {
    final trimmed = name.trim();
    if (trimmed.isEmpty) throw const BridgeError(kind: ErrorKind.invalidInput);
    for (final e in _names.entries) {
      if (e.key != except && e.value.toLowerCase() == trimmed.toLowerCase()) {
        throw const BridgeError(kind: ErrorKind.alreadyExists);
      }
    }
  }

  @override
  Future<List<Folder>> list() async => [
    for (final id in _names.keys) _folder(id),
  ];

  @override
  Future<Folder> create(String name) async {
    _validate(name);
    final id = _nextId++;
    _names[id] = name.trim();
    _items[id] = [];
    return _folder(id);
  }

  @override
  Future<Folder> rename(int collectionId, String name) async {
    _validate(name, except: collectionId);
    _names[collectionId] = name.trim();
    return _folder(collectionId);
  }

  @override
  Future<void> delete(int collectionId) async {
    deleted.add(_names.remove(collectionId)!);
    _items.remove(collectionId);
  }

  @override
  Future<List<LibraryItem>> items(
    int collectionId, {
    required LibrarySort sort,
    required int offset,
    required int limit,
  }) async {
    pages.add((offset, limit));
    final all = _items[collectionId] ?? [];
    final ordered = sort == LibrarySort.newestFirst
        ? all.reversed.toList()
        : all;
    return [
      for (final s in ordered.skip(offset).take(limit))
        LibraryItem(summary: s, isFavorite: false, addedAt: 0),
    ];
  }

  @override
  Future<void> add(int collectionId, WallpaperSummary summary) async {
    final list = _items[collectionId]!;
    if (!list.any((s) => s.key == summary.key)) list.add(summary);
  }

  @override
  Future<void> remove(int collectionId, WallpaperKey key) async =>
      _items[collectionId]?.removeWhere((s) => s.key == key);

  @override
  Future<Set<int>> containing(WallpaperKey key) async => {
    for (final e in _items.entries)
      if (e.value.any((s) => s.key == key)) e.key,
  };
}
