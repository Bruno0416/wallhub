import 'dart:async';

import 'package:app/shared/widgets/wallpaper/cached_image_provider.dart';
import 'package:flutter/painting.dart';

import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/images/image_file_source.dart';

/// Images never load in widget tests: tiles show their failure state. Cache size is scriptable.
class FakeImageSource implements ImageFileSource {
  CacheStats cache = CacheStats(
    imageBytes: BigInt.from(3 * 1024 * 1024),
    imageFiles: BigInt.from(12),
    limitBytes: BigInt.from(500 * 1024 * 1024),
  );
  int clearCalls = 0;

  /// Images stay loading forever (a failed image turns the tile tap into "retry").
  bool pending = false;

  @override
  Future<String> file({
    required String providerId,
    required String url,
    required ImageKind kind,
  }) async {
    if (pending) return Completer<String>().future;
    throw const BridgeError(kind: ErrorKind.connectionFailure);
  }

  @override
  Future<CacheStats> stats() async => cache;

  @override
  Future<void> clear() async => clearCalls++;
}

/// Forgets cached images and resolved paths so tests do not leak into each other (the image
/// cache keys ignore the injected source).
void resetImageCaches() {
  CachedImageProvider.debugReset();
  PaintingBinding.instance.imageCache
    ..clear()
    ..clearLiveImages();
}
