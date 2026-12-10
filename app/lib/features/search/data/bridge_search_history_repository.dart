import 'package:app/core/bridge/generated/api/library.dart' as bridge;
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/search/domain/search_history_repository.dart';

class BridgeSearchHistoryRepository implements SearchHistoryRepository {
  const BridgeSearchHistoryRepository();

  @override
  Future<void> add(String providerId, String text) =>
      bridge.historyAdd(providerId: providerId, text: text);

  @override
  Future<List<SearchHistoryEntry>> list(String providerId, {int limit = 20}) =>
      bridge.historyList(providerId: providerId, limit: limit);

  @override
  Future<void> delete(int id) => bridge.historyDelete(id: id);

  @override
  Future<void> clear() => bridge.historyClear();
}
