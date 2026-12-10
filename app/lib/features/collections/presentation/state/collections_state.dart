import 'package:app/features/collections/domain/collections_repository.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Bound in the composition root; overridden with fakes in tests.
final collectionsRepositoryProvider = Provider<CollectionsRepository>(
  (ref) => throw UnimplementedError('bound in app/bootstrap/dependencies.dart'),
);
