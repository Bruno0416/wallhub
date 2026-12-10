import 'package:app/core/bridge/generated/api/mirror.dart';

abstract interface class SearchHistoryRepository {
  Future<void> add(String providerId, String text);
  Future<List<SearchHistoryEntry>> list(String providerId, {int limit = 20});
  Future<void> delete(int id);
  Future<void> clear();
}
