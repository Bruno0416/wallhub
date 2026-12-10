import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:app/core/bridge/engine.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/feed/domain/feed_repository.dart';

final feedRepositoryProvider = Provider<FeedRepository>(
  (ref) => throw UnimplementedError('bound in app/bootstrap/dependencies.dart'),
);

/// Identity of an independent feed: one per provider and screen context (ADR-0003, ADR-0017).
typedef FeedKey = ({String providerId, String context});

enum FeedLoad { idle, loading, error }

/// Presentation state of one feed. Items, cursor, seed and dedup live in the Rust session; this
/// mirrors what is on screen.
class FeedState {
  const FeedState({
    required this.query,
    this.items = const [],
    this.load = FeedLoad.idle,
    this.error,
    this.endReached = false,
    this.refinement,
    this.total,
    this.initialised = false,
  });

  final SearchQuery query;
  final List<WallpaperSummary> items;
  final FeedLoad load;
  final BridgeError? error;
  final bool endReached;
  final RefinementStatus? refinement;
  final int? total;

  /// False until the first page request finished (success or error).
  final bool initialised;

  bool get isInitialLoading => !initialised && load == FeedLoad.loading;
  bool get hasInitialError => items.isEmpty && load == FeedLoad.error;
  bool get isEmptyResult =>
      initialised && items.isEmpty && endReached && load == FeedLoad.idle;
  bool get canLoadMore =>
      !endReached &&
      load == FeedLoad.idle &&
      !(refinement?.budgetExhausted ?? false);

  FeedState copyWith({
    SearchQuery? query,
    List<WallpaperSummary>? items,
    FeedLoad? load,
    BridgeError? Function()? error,
    bool? endReached,
    RefinementStatus? Function()? refinement,
    int? Function()? total,
    bool? initialised,
  }) => FeedState(
    query: query ?? this.query,
    items: items ?? this.items,
    load: load ?? this.load,
    error: error != null ? error() : this.error,
    endReached: endReached ?? this.endReached,
    refinement: refinement != null ? refinement() : this.refinement,
    total: total != null ? total() : this.total,
    initialised: initialised ?? this.initialised,
  );
}

/// Default query for a provider: its own defaults, safe content only.
SearchQuery defaultQuery(Capabilities? caps) => SearchQuery(
  text: '',
  requiredTags: const [],
  excludedTags: const [],
  categories: caps?.defaultCategories ?? const [],
  ratings: const [ContentRating.safe],
  sort: caps?.defaultSort ?? SortKey.dateAdded,
  order: SortOrder.descending,
  timeRange: null,
  exactResolutions: const [],
  ratios: const [],
  orientation: OrientationFilter.any,
);

class FeedNotifier extends Notifier<FeedState> {
  FeedNotifier(this.key);

  final FeedKey key;
  FeedHandle? _handle;
  bool _requestInFlight = false;

  @override
  FeedState build() {
    // A credential change invalidates Rust sessions of the provider; reopen with the same query.
    ref.listen(credentialRevisionProvider, (_, _) {
      if (_handle != null) open(state.query);
    });
    final repo = ref.read(feedRepositoryProvider);
    ref.onDispose(() {
      final h = _handle;
      if (h != null) repo.close(h.feedId).ignore();
    });
    final caps = ref.read(activeProviderProvider)?.descriptor.capabilities;
    return FeedState(query: defaultQuery(caps));
  }

  /// Applies a query as one logical operation: replaces the Rust session (new generation, old
  /// requests cancelled) and loads the first page.
  Future<void> open(SearchQuery query) async {
    final FeedHandle handle;
    try {
      await ref.read(engineProvider.future);
      handle = await ref
          .read(feedRepositoryProvider)
          .open(providerId: key.providerId, context: key.context, query: query);
    } catch (e) {
      // Invalid query, missing credential or engine failure: show it like a first-page error.
      _handle = null;
      state = FeedState(
        query: query,
        load: FeedLoad.error,
        error: e is BridgeError
            ? e
            : const BridgeError(kind: ErrorKind.unexpected),
        initialised: true,
      );
      return;
    }
    _handle = handle;
    _requestInFlight = false;
    state = FeedState(query: query, load: FeedLoad.idle);
    await loadMore();
  }

  /// Opens with the current query if nothing was opened yet.
  Future<void> ensureOpen() async {
    if (_handle == null) await open(state.query);
  }

  Future<void> refresh() => open(state.query);

  /// Loads the next page. A failure keeps visible items; [retry] loads the same page again.
  Future<void> loadMore({bool continueRefinement = false}) async {
    final handle = _handle;
    if (handle == null || _requestInFlight || state.endReached) return;
    if (!continueRefinement &&
        (state.refinement?.budgetExhausted ?? false) &&
        state.initialised) {
      return;
    }
    _requestInFlight = true;
    state = state.copyWith(load: FeedLoad.loading, error: () => null);
    try {
      final page = await ref
          .read(feedRepositoryProvider)
          .nextPage(feedId: handle.feedId, generation: handle.generation);
      if (!identical(_handle, handle) || page.generation != handle.generation) {
        return; // stale
      }
      state = state.copyWith(
        items: [...state.items, ...page.items],
        load: FeedLoad.idle,
        endReached: page.endReached,
        refinement: () => page.refinement,
        total: () => page.total?.toInt(),
        initialised: true,
      );
    } catch (e) {
      if (!identical(_handle, handle) || isCancelled(e)) {
        return; // superseded: no error shown
      }
      state = state.copyWith(
        load: FeedLoad.error,
        error: () => e is BridgeError
            ? e
            : const BridgeError(kind: ErrorKind.unexpected),
        initialised: true,
      );
    } finally {
      if (identical(_handle, handle)) _requestInFlight = false;
    }
  }

  Future<void> retry() =>
      _handle == null ? open(state.query) : loadMore(continueRefinement: true);
}

final feedProvider = NotifierProvider.family<FeedNotifier, FeedState, FeedKey>(
  FeedNotifier.new,
);
