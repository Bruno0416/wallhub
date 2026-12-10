import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/preferences/presentation/state/preferences_state.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/skeleton.dart';
import 'package:app/shared/widgets/wallpaper/wallpaper.dart';

/// Skeleton grid shown before the first page arrives; same metrics as the real grid.
class ExploreLoadingGrid extends ConsumerWidget {
  const ExploreLoadingGrid({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final density = ref.watch(preferencesProvider).value?.density;
    return LayoutBuilder(
      builder: (context, constraints) {
        final metrics = WallpaperGridMetrics.of(
          density ?? GridDensity.comfortable,
          constraints.maxWidth,
        );
        return SkeletonGrid(
          columns: metrics.columns,
          itemCount: metrics.columns * 3,
          gutter: metrics.gutter,
          radius: metrics.radius,
          aspectRatio: metrics.aspectRatio,
          padding: const EdgeInsets.all(SpacingTokens.screenMarginCompact),
          semanticLabel: l10n.feedLoading,
        );
      },
    );
  }
}
