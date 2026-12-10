import 'package:app/features/search/domain/search_history_repository.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Bound in the composition root; overridden with fakes in tests.
final searchHistoryRepositoryProvider = Provider<SearchHistoryRepository>(
  (ref) => throw UnimplementedError('bound in app/bootstrap/dependencies.dart'),
);
