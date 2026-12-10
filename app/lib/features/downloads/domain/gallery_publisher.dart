/// Shared device gallery (Android MediaStore). Files are published byte-for-byte.
abstract interface class GalleryPublisher {
  Future<PublishResult> publishImage({
    required String tempPath,
    required String displayName,
    required String mime,
  });
  Future<bool> exists(String contentUri);

  /// Opens the file in an external viewer; false when no app can open it.
  Future<bool> open(String contentUri, {String? mime});
}

/// Result of publishing a verified download to the shared gallery.
sealed class PublishResult {
  const PublishResult();
}

class Published extends PublishResult {
  const Published(this.contentUri);
  final String contentUri;
}

class PublishFailed extends PublishResult {
  const PublishFailed({required this.insufficientSpace});
  final bool insufficientSpace;
}
