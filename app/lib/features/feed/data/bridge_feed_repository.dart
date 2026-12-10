import 'package:app/core/bridge/generated/api/feed.dart' as bridge;
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/feed/domain/feed_repository.dart';

class BridgeFeedRepository implements FeedRepository {
  const BridgeFeedRepository();

  @override
  Future<FeedHandle> open({
    required String providerId,
    required String context,
    required SearchQuery query,
  }) => bridge.feedOpen(providerId: providerId, context: context, query: query);

  @override
  Future<FeedPage> nextPage({
    required BigInt feedId,
    required BigInt generation,
  }) => bridge.feedNextPage(feedId: feedId, generation: generation);

  @override
  Future<void> close(BigInt feedId) => bridge.feedClose(feedId: feedId);
}
