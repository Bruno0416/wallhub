import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:app/core/images/image_file_source.dart';
import 'package:material_ui/material_ui.dart'
    show InkWell, Material, MaterialType;
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/wallpaper/cached_image_provider.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// A wallpaper image from the Rust cache: surface-coloured placeholder while loading, fade-in,
/// decode at the displayed pixel width, and a tap-to-retry state when loading fails.
///
/// Fills its parent; the parent decides the size and clipping.
class WallpaperImage extends ConsumerStatefulWidget {
  const WallpaperImage({
    required this.providerId,
    required this.url,
    this.kind = ImageKind.thumbnail,
    this.fit = BoxFit.cover,
    this.foreground,
    super.key,
  });

  final String providerId;
  final String url;
  final ImageKind kind;
  final BoxFit fit;

  /// Drawn above the image (for example a tap ripple) but below the retry button of a failed
  /// image, so the retry target stays reachable.
  final Widget? foreground;

  @override
  ConsumerState<WallpaperImage> createState() => _WallpaperImageState();
}

class _WallpaperImageState extends ConsumerState<WallpaperImage> {
  int _attempt = 0;

  @override
  Widget build(BuildContext context) {
    final colors = MorphTheme.of(context).colorScheme;
    final dpr = MediaQuery.devicePixelRatioOf(context);
    return ColoredBox(
      color: colors.surfaceContainerHigh,
      child: LayoutBuilder(
        builder: (context, constraints) {
          // Quantised so small layout changes do not decode the image again.
          final cacheWidth = constraints.hasBoundedWidth
              ? ((constraints.maxWidth * dpr) / 64).ceil() * 64
              : null;
          final provider = CachedImageProvider(
            source: ref.read(imageFileSourceProvider),
            providerId: widget.providerId,
            url: widget.url,
            kind: widget.kind,
            cacheWidth: cacheWidth,
          );
          return Image(
            key: ValueKey(_attempt),
            image: provider,
            fit: widget.fit,
            width: double.infinity,
            height: double.infinity,
            gaplessPlayback: true,
            excludeFromSemantics: true,
            frameBuilder: (context, child, frame, wasSynchronouslyLoaded) {
              final shown = wasSynchronouslyLoaded
                  ? child
                  : AnimatedOpacity(
                      opacity: frame == null ? 0 : 1,
                      duration: AppTheme.durationOf(
                        context,
                        MotionDurations.short4,
                      ),
                      curve: MotionEasings.standard,
                      child: child,
                    );
              return Stack(
                fit: StackFit.expand,
                children: [shown, ?widget.foreground],
              );
            },
            errorBuilder: (context, error, stack) => Stack(
              fit: StackFit.expand,
              children: [
                ?widget.foreground,
                _ImageError(onRetry: () => _retry(provider)),
              ],
            ),
          );
        },
      ),
    );
  }

  void _retry(CachedImageProvider provider) {
    provider.forget();
    PaintingBinding.instance.imageCache.evict(provider);
    setState(() => _attempt++);
  }
}

class _ImageError extends StatelessWidget {
  const _ImageError({required this.onRetry});

  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final colors = MorphTheme.of(context).colorScheme;
    return Center(
      child: Semantics(
        button: true,
        label: l10n.wallpaperImageRetry,
        excludeSemantics: true,
        child: SizedBox.square(
          dimension: SpacingTokens.touchTarget,
          child: Material(
            type: MaterialType.transparency,
            child: InkWell(
              onTap: onRetry,
              customBorder: const CircleBorder(),
              child: Center(
                child: Icon(
                  AppIcons.refresh.regular,
                  size: IconSizeTokens.medium,
                  color: colors.onSurfaceVariant,
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
