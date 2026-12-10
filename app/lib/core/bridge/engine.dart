import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Completes once the engine has started (storage open, credentials loaded). Every feature
/// awaits it before using a repository. Bound in app/bootstrap/dependencies.dart.
final engineProvider = FutureProvider<CoreInfo>(
  (ref) => throw UnimplementedError('bound in app/bootstrap/dependencies.dart'),
);
