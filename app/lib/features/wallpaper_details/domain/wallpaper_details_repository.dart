import 'package:app/core/bridge/generated/api/mirror.dart';

abstract interface class WallpaperDetailsRepository {
  /// Full metadata (tags, uploader) for [key].
  Future<WallpaperDetail> detail(WallpaperKey key);

  /// Crop/upscale needed to cover [screen]; null for degenerate sizes.
  FitResult? evaluateFit(int width, int height, ScreenSpec screen);
}
