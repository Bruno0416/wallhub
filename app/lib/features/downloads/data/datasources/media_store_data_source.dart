import 'package:app/features/downloads/domain/gallery_publisher.dart';
import 'package:flutter/services.dart';

/// Kotlin MediaStore adapter (android/app/src/main/kotlin/.../MediaStoreAdapter.kt). The target
/// folder (`Pictures/<product name>`) is chosen on the Android side from the launcher label.
class MediaStoreDataSource implements GalleryPublisher {
  const MediaStoreDataSource();

  static const _channel = MethodChannel('media_store');

  @override
  Future<PublishResult> publishImage({
    required String tempPath,
    required String displayName,
    required String mime,
  }) async {
    try {
      final uri = await _channel.invokeMethod<String>('publishImage', {
        'tempPath': tempPath,
        'displayName': displayName,
        'mime': mime,
      });
      if (uri == null) return const PublishFailed(insufficientSpace: false);
      return Published(uri);
    } on PlatformException catch (e) {
      return PublishFailed(insufficientSpace: e.code == 'insufficient_space');
    }
  }

  @override
  Future<bool> exists(String contentUri) async =>
      await _channel.invokeMethod<bool>('exists', {'uri': contentUri}) ?? false;

  @override
  Future<bool> open(String contentUri, {String? mime}) async =>
      await _channel.invokeMethod<bool>('open', {
        'uri': contentUri,
        'mime': mime,
      }) ??
      false;
}
