import 'package:app/core/bridge/generated/api/mirror.dart';

/// Paged remote feeds. Pagination state lives in the engine; callers hold a handle.
abstract interface class FeedRepository {
  /// Opens (or replaces) the feed for (provider, context); older generations become stale.
  Future<FeedHandle> open({
    required String providerId,
    required String context,
    required SearchQuery query,
  });

  /// Next page of [feedId] for [generation]; a stale generation fails with ErrorKind.cancelled.
  Future<FeedPage> nextPage({
    required BigInt feedId,
    required BigInt generation,
  });

  Future<void> close(BigInt feedId);
}
