import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/bridge/generated/api/providers.dart' as bridge;
import 'package:app/core/bridge/generated/api/tools.dart' as bridge;
import 'package:app/features/wallpaper_details/domain/wallpaper_details_repository.dart';

class BridgeWallpaperDetailsRepository implements WallpaperDetailsRepository {
  const BridgeWallpaperDetailsRepository();

  @override
  Future<WallpaperDetail> detail(WallpaperKey key) => bridge.wallpaperDetail(
    providerId: key.providerId,
    externalId: key.externalId,
  );

  @override
  FitResult? evaluateFit(int width, int height, ScreenSpec screen) => bridge
      .fitEvaluate(imageWidth: width, imageHeight: height, screen: screen);
}
