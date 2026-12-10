import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Bumped after any library write (favourites, collection membership, collection edits);
/// library lists watch it to reload.
///
/// It lives in `shared/state` rather than in a feature because it is written by `library`
/// (favourites) and `collections`, and read by the list notifiers shared by both. Owning it in
/// either feature would make that feature depend on the other and create a dependency cycle.
class LibraryRevision extends Notifier<int> {
  @override
  int build() => 0;

  void bump() => state++;
}

final libraryRevisionProvider = NotifierProvider<LibraryRevision, int>(
  LibraryRevision.new,
);
