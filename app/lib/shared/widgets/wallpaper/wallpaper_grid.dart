import 'package:flutter/widgets.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/shared/widgets/wallpaper/wallpaper_tile.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Columns, gutter, corner radius and cell ratio of the wallpaper grid for a density and width.
/// One ratio per density so a tile never changes size when its image arrives.
class WallpaperGridMetrics {
  const WallpaperGridMetrics({
    required this.columns,
    required this.gutter,
    required this.radius,
    required this.aspectRatio,
  });

  factory WallpaperGridMetrics.of(GridDensity density, double width) {
    final windowClass = width >= ComponentTokens.breakpointExpanded
        ? 2
        : width >= ComponentTokens.breakpointMedium
        ? 1
        : 0;
    return switch (density) {
      GridDensity.comfortable => WallpaperGridMetrics(
        columns: const [
          GridTokens.compactComfortable,
          GridTokens.mediumComfortable,
          GridTokens.expandedComfortable,
        ][windowClass],
        gutter: SpacingTokens.gridGutterComfortable,
        radius: ShapeTokens.thumbnailComfortable,
        aspectRatio: 9 / 16,
      ),
      GridDensity.compact => WallpaperGridMetrics(
        columns: const [
          GridTokens.compactCompact,
          GridTokens.mediumCompact,
          GridTokens.expandedCompact,
        ][windowClass],
        gutter: SpacingTokens.gridGutterCompact,
        radius: ShapeTokens.thumbnailCompact,
        aspectRatio: 9 / 16,
      ),
      GridDensity.large => WallpaperGridMetrics(
        columns: const [1, 2, 3][windowClass],
        gutter: SpacingTokens.gridGutterComfortable,
        radius: ShapeTokens.thumbnailComfortable,
        aspectRatio: 4 / 5,
      ),
    };
  }

  final int columns;
  final double gutter;
  final double radius;
  final double aspectRatio;
}

/// Sliver grid of [WallpaperTile]s with stable keys (a tile keeps its state when items are
/// appended). Provider-agnostic: it only renders summaries.
class SliverWallpaperGrid extends StatelessWidget {
  const SliverWallpaperGrid({
    required this.items,
    required this.onOpen,
    required this.density,
    this.padding = const EdgeInsets.symmetric(
      horizontal: SpacingTokens.screenMarginCompact,
    ),
    this.showFavorite = true,
    super.key,
  });

  final List<WallpaperSummary> items;
  final ValueChanged<WallpaperSummary> onOpen;
  final GridDensity density;
  final EdgeInsetsGeometry padding;
  final bool showFavorite;

  @override
  Widget build(BuildContext context) {
    return SliverPadding(
      padding: padding,
      sliver: SliverLayoutBuilder(
        builder: (context, constraints) {
          final metrics = WallpaperGridMetrics.of(
            density,
            constraints.crossAxisExtent,
          );
          return SliverGrid(
            gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
              crossAxisCount: metrics.columns,
              mainAxisSpacing: metrics.gutter,
              crossAxisSpacing: metrics.gutter,
              childAspectRatio: metrics.aspectRatio,
            ),
            delegate: SliverChildBuilderDelegate((context, index) {
              final item = items[index];
              return RepaintBoundary(
                key: ValueKey(item.key),
                child: WallpaperTile(
                  summary: item,
                  radius: metrics.radius,
                  showFavorite: showFavorite,
                  onTap: () => onOpen(item),
                ),
              );
            }, childCount: items.length),
          );
        },
      ),
    );
  }
}
