import 'dart:async';
import 'dart:ui' as ui;

import 'package:flutter/foundation.dart';
import 'package:flutter/painting.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/images/image_file_source.dart';

/// Image whose bytes live in the engine's image cache.
///
/// Resolves the cached file path through an [ImageFileSource] (downloads on a miss) and
/// decodes the file at [cacheWidth] pixels, so grids never decode full-size images. The resolved
/// path is remembered per (provider, url, kind) so rebuilds and scrolling back never ask Rust
/// again; failed lookups are not remembered, so a retry asks again.
@immutable
class CachedImageProvider extends ImageProvider<CachedImageProvider> {
  const CachedImageProvider({
    required this.source,
    required this.providerId,
    required this.url,
    this.kind = ImageKind.thumbnail,
    this.cacheWidth,
  });

  /// Where cached files come from (the Rust image cache in production, a fake in tests).
  final ImageFileSource source;
  final String providerId;
  final String url;
  final ImageKind kind;

  /// Target decode width in physical pixels (null decodes at intrinsic size).
  final int? cacheWidth;

  static final Map<(String, String, ImageKind), String> _paths = {};
  static final Map<(String, String, ImageKind), Future<String>> _pending = {};

  /// Forgets every resolved path (tests, cache clearing).
  @visibleForTesting
  static void debugReset() {
    _paths.clear();
    _pending.clear();
  }

  /// Forgets the resolved path of one image so the next load asks Rust again.
  void forget() => _paths.remove((providerId, url, kind));

  Future<String> _resolvePath() {
    final key = (providerId, url, kind);
    final known = _paths[key];
    if (known != null) return Future.value(known);
    return _pending[key] ??= source
        .file(providerId: providerId, url: url, kind: kind)
        .then((path) {
          _paths[key] = path;
          return path;
        })
        .whenComplete(() {
          _pending.remove(key);
        });
  }

  @override
  Future<CachedImageProvider> obtainKey(ImageConfiguration configuration) =>
      SynchronousFuture<CachedImageProvider>(this);

  @override
  ImageStreamCompleter loadImage(
    CachedImageProvider key,
    ImageDecoderCallback decode,
  ) {
    return MultiFrameImageStreamCompleter(
      codec: _load(key, decode),
      scale: 1.0,
      debugLabel: '${key.providerId}:${key.url}',
    );
  }

  Future<ui.Codec> _load(
    CachedImageProvider key,
    ImageDecoderCallback decode,
  ) async {
    final path = await key._resolvePath();
    final buffer = await ui.ImmutableBuffer.fromFilePath(path);
    final width = key.cacheWidth;
    return decode(
      buffer,
      getTargetSize: width == null
          ? null
          : (intrinsicWidth, intrinsicHeight) => ui.TargetImageSize(
              width: width < intrinsicWidth ? width : null,
            ),
    );
  }

  @override
  bool operator ==(Object other) =>
      other is CachedImageProvider &&
      other.providerId == providerId &&
      other.url == url &&
      other.kind == kind &&
      other.cacheWidth == cacheWidth;

  @override
  int get hashCode => Object.hash(providerId, url, kind, cacheWidth);

  @override
  String toString() =>
      'CachedImageProvider($providerId, $url, $kind, $cacheWidth)';
}
