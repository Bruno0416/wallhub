import 'dart:math' as math;

import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/features/wallpaper_details/presentation/widgets/details_image.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/state_message.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

const double _maxZoom = 5;

/// Zoom of a double tap when the image already fits the viewport almost exactly.
const double _minDoubleTapZoom = 2.5;

/// The wallpaper, edge to edge: fits the viewport without distortion, pinch to zoom, pan, double
/// tap toggles fit/fill, single tap calls [onTap] (show/hide the chrome).
///
/// It shows the cached thumbnail at once and cross-fades to the preview. The viewing image is the
/// provider's preview, decoded at most at twice the screen size in pixels; the original is never
/// decoded here, however large it is.
class DetailsViewer extends ConsumerStatefulWidget {
  const DetailsViewer({
    required this.summary,
    required this.onTap,
    required this.semanticLabel,
    super.key,
  });

  final WallpaperSummary summary;
  final VoidCallback onTap;
  final String semanticLabel;

  @override
  ConsumerState<DetailsViewer> createState() => _DetailsViewerState();
}

class _DetailsViewerState extends ConsumerState<DetailsViewer>
    with SingleTickerProviderStateMixin {
  final TransformationController _transform = TransformationController();
  late final AnimationController _zoomAnimation = AnimationController(
    vsync: this,
  );
  Offset _doubleTapAt = Offset.zero;

  @override
  void dispose() {
    _zoomAnimation.dispose();
    _transform.dispose();
    super.dispose();
  }

  int _attempt = 0;
  bool _previewLoaded = false;
  bool _previewFailed = false;
  bool _thumbFailed = false;

  void _retry() => setState(() {
    _attempt++;
    _previewLoaded = false;
    _previewFailed = false;
    _thumbFailed = false;
  });

  /// Scale at which the image covers the viewport (relative to the fitted size).
  double _fillScale(Size viewport) {
    final imageAspect = widget.summary.width / widget.summary.height;
    final viewAspect = viewport.width / viewport.height;
    final fill = math.max(viewAspect / imageAspect, imageAspect / viewAspect);
    return fill < 1.5 ? _minDoubleTapZoom : math.min(fill, _maxZoom);
  }

  void _onDoubleTap(Size viewport) {
    final current = _transform.value;
    final scale = current.getMaxScaleOnAxis();
    final double targetScale;
    final Offset targetOffset;
    if (scale > 1.05) {
      targetScale = 1;
      targetOffset = Offset.zero;
    } else {
      targetScale = _fillScale(viewport);
      // Keeps the tapped point fixed on screen.
      targetOffset = _doubleTapAt * (1 - targetScale);
    }
    _animateTo(
      fromScale: scale,
      fromOffset: Offset(current.entry(0, 3), current.entry(1, 3)),
      toScale: targetScale,
      toOffset: targetOffset,
    );
  }

  void _animateTo({
    required double fromScale,
    required Offset fromOffset,
    required double toScale,
    required Offset toOffset,
  }) {
    Matrix4 matrixFor(double scale, Offset offset) => Matrix4.identity()
      ..setEntry(0, 0, scale)
      ..setEntry(1, 1, scale)
      ..setEntry(0, 3, offset.dx)
      ..setEntry(1, 3, offset.dy);

    _zoomAnimation.stop();
    final duration = AppTheme.durationOf(context, MotionDurations.medium2);
    if (duration == Duration.zero) {
      _transform.value = matrixFor(toScale, toOffset);
      return;
    }
    final curve = CurvedAnimation(
      parent: _zoomAnimation,
      curve: MotionEasings.standard,
    );
    void tick() {
      final t = curve.value;
      _transform.value = matrixFor(
        fromScale + (toScale - fromScale) * t,
        Offset.lerp(fromOffset, toOffset, t)!,
      );
    }

    _zoomAnimation
      ..duration = duration
      ..addListener(tick);
    _zoomAnimation.forward(from: 0).whenComplete(() {
      _zoomAnimation.removeListener(tick);
      curve.dispose();
    });
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final media = MediaQuery.of(context);
    final pixels = media.size * media.devicePixelRatio * 2;
    final imageAspect = widget.summary.width / widget.summary.height;
    final viewAspect = media.size.width / media.size.height;
    // Decode width such that the fitted image is at most twice the screen in pixels; very tall
    // images are bound by the screen height instead.
    final int cacheWidth = imageAspect < viewAspect
        ? (pixels.height * imageAspect).round()
        : pixels.width.round();
    final providerId = widget.summary.key.providerId;
    final failed = _previewFailed && _thumbFailed;

    return LayoutBuilder(
      builder: (context, constraints) {
        final viewport = constraints.biggest;
        return GestureDetector(
          behavior: HitTestBehavior.opaque,
          onTap: widget.onTap,
          onDoubleTapDown: (d) => _doubleTapAt = d.localPosition,
          onDoubleTap: () => _onDoubleTap(viewport),
          child: Stack(
            fit: StackFit.expand,
            children: [
              InteractiveViewer(
                transformationController: _transform,
                minScale: 1,
                maxScale: _maxZoom,
                child: Semantics(
                  image: true,
                  label: widget.semanticLabel,
                  child: ExcludeSemantics(
                    child: Stack(
                      key: ValueKey(_attempt),
                      fit: StackFit.expand,
                      children: [
                        // Thumbnail first (usually cached by the grid), preview over it.
                        DetailsImage(
                          providerId: providerId,
                          url: widget.summary.thumbUrl,
                          kind: ImageKind.thumbnail,
                          cacheWidth: cacheWidth,
                          onFailed: () {
                            if (!_thumbFailed) {
                              setState(() => _thumbFailed = true);
                            }
                          },
                        ),
                        DetailsImage(
                          providerId: providerId,
                          url: widget.summary.previewUrl,
                          kind: ImageKind.preview,
                          cacheWidth: cacheWidth,
                          onLoaded: () {
                            if (!_previewLoaded) {
                              setState(() => _previewLoaded = true);
                            }
                          },
                          onFailed: () {
                            if (!_previewFailed) {
                              setState(() => _previewFailed = true);
                            }
                          },
                        ),
                      ],
                    ),
                  ),
                ),
              ),
              if (!_previewLoaded && !_previewFailed)
                Positioned(
                  left: 0,
                  right: 0,
                  top: 0,
                  child: IgnorePointer(
                    child: MorphProgressIndicator.linear(
                      semanticsLabel: l10n.detailImageLoading,
                    ),
                  ),
                ),
              if (failed)
                Center(
                  // The viewer background is dark in both themes; the message sits on a themed
                  // surface so its text keeps its contrast.
                  child: Padding(
                    padding: const EdgeInsets.all(SpacingTokens.space24),
                    child: DecoratedBox(
                      decoration: BoxDecoration(
                        color: MorphTheme.of(context)
                            .colorScheme
                            .surfaceContainerHigh,
                        borderRadius: BorderRadius.circular(
                          ShapeTokens.extraLarge,
                        ),
                      ),
                      child: StateMessage(
                        kind: StateMessageKind.error,
                        title: l10n.detailImageError,
                        actionLabel: l10n.actionRetry,
                        onAction: _retry,
                      ),
                    ),
                  ),
                ),
            ],
          ),
        );
      },
    );
  }
}
