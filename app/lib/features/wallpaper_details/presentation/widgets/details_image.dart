import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/images/image_file_source.dart';
import 'package:app/shared/widgets/wallpaper/cached_image_provider.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// A cached provider image decoded at a bounded width, fading in once its first frame is ready.
/// While loading, or when it fails, nothing is drawn: the caller layers it over a background and
/// presents failures through [onFailed]. The viewer never decodes a full-resolution original.
class DetailsImage extends ConsumerWidget {
  const DetailsImage({
    required this.providerId,
    required this.url,
    required this.kind,
    required this.cacheWidth,
    this.onLoaded,
    this.onFailed,
    super.key,
  });

  final String providerId;
  final String url;
  final ImageKind kind;

  /// Decode width in physical pixels.
  final int cacheWidth;

  /// Called once, after the first frame was produced.
  final VoidCallback? onLoaded;

  /// Called when the file could not be fetched or decoded.
  final VoidCallback? onFailed;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final provider = CachedImageProvider(
      source: ref.read(imageFileSourceProvider),
      providerId: providerId,
      url: url,
      kind: kind,
      cacheWidth: cacheWidth,
    );
    return Image(
      image: provider,
      fit: BoxFit.contain,
      width: double.infinity,
      height: double.infinity,
      gaplessPlayback: true,
      filterQuality: FilterQuality.medium,
      excludeFromSemantics: true,
      frameBuilder: (context, child, frame, wasSynchronouslyLoaded) {
        if (frame != null) {
          WidgetsBinding.instance.addPostFrameCallback((_) => onLoaded?.call());
        }
        if (wasSynchronouslyLoaded) return child;
        return AnimatedOpacity(
          opacity: frame == null ? 0 : 1,
          duration: AppTheme.durationOf(context, MotionDurations.short4),
          curve: MotionEasings.standard,
          child: child,
        );
      },
      errorBuilder: (context, error, stack) {
        WidgetsBinding.instance.addPostFrameCallback((_) => onFailed?.call());
        return const SizedBox.expand();
      },
    );
  }
}
