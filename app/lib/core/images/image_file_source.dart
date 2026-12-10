import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Local file for a remote image, fetched and cached by the engine (thumbnails, previews).
abstract interface class ImageFileSource {
  Future<String> file({
    required String providerId,
    required String url,
    required ImageKind kind,
  });
  Future<CacheStats> stats();
  Future<void> clear();
}

/// Bound in the composition root; overridden with fakes in tests.
final imageFileSourceProvider = Provider<ImageFileSource>(
  (ref) => throw UnimplementedError('bound in app/bootstrap/dependencies.dart'),
);
