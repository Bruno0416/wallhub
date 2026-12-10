import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:app/features/search/presentation/state/search_history_provider.dart';
import 'package:app/features/feed/presentation/state/feed_state.dart';
import 'package:app/features/preferences/presentation/state/preferences_state.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Feed context the Search screen applies to (the Explore feed of the active provider).
const exploreContext = 'explore';

/// How many recent searches the screen lists.
const recentSearchLimit = 8;

/// The query being edited on the Search screen. It starts as a copy of the Explore feed's
/// applied query and never touches a feed until [apply] (nothing is requested while editing).
/// Auto-disposed: leaving the screen without applying discards it.
class SearchDraftNotifier extends Notifier<SearchQuery> {
  @override
  SearchQuery build() {
    final id = ref.read(activeProviderIdProvider);
    return ref
        .read(feedProvider((providerId: id, context: exploreContext)))
        .query;
  }

  void update(SearchQuery Function(SearchQuery current) change) =>
      state = change(state);

  void replace(SearchQuery query) => state = query;

  /// One logical operation: remember the text (when history is on), then open the Explore feed
  /// with [query]. The feed load continues after this returns, so the screen can pop at once.
  Future<void> apply(SearchQuery query) async {
    final id = ref.read(activeProviderIdProvider);
    final text = query.text.trim();
    final historyOn = await ref
        .read(preferencesProvider.future)
        .then((p) => p.searchHistoryEnabled, onError: (_) => false);
    if (text.isNotEmpty && historyOn) {
      try {
        await ref.read(searchHistoryRepositoryProvider).add(id, text);
      } catch (e) {
        // History is a convenience; a failure must not block the search itself.
        debugPrint('search history not saved: ${e.runtimeType}');
      }
    }
    final feed = ref.read(
      feedProvider((providerId: id, context: exploreContext)).notifier,
    );
    unawaited(
      feed.open(query).catchError((Object e) {
        debugPrint('explore feed could not open: ${e.runtimeType}');
      }),
    );
  }
}

final searchDraftProvider =
    NotifierProvider.autoDispose<SearchDraftNotifier, SearchQuery>(
      SearchDraftNotifier.new,
    );

/// Recent searches of the active provider, newest first.
final recentSearchesProvider =
    FutureProvider.autoDispose<List<SearchHistoryEntry>>((ref) async {
      final id = ref.watch(activeProviderIdProvider);
      return ref
          .watch(searchHistoryRepositoryProvider)
          .list(id, limit: recentSearchLimit);
    });

Future<void> deleteRecentSearch(WidgetRef ref, int id) async {
  await ref.read(searchHistoryRepositoryProvider).delete(id);
  ref.invalidate(recentSearchesProvider);
}

Future<void> clearRecentSearches(WidgetRef ref) async {
  await ref.read(searchHistoryRepositoryProvider).clear();
  ref.invalidate(recentSearchesProvider);
}
