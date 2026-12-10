import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/bridge/generated/api/providers.dart' as bridge;
import 'package:app/core/images/image_file_source.dart';

class BridgeImageFileSource implements ImageFileSource {
  const BridgeImageFileSource();

  @override
  Future<String> file({
    required String providerId,
    required String url,
    required ImageKind kind,
  }) => bridge.imageFile(providerId: providerId, url: url, kind: kind);

  @override
  Future<CacheStats> stats() => bridge.cacheStats();

  @override
  Future<void> clear() => bridge.cacheClear();
}
