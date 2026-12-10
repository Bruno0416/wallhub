import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/core/display/device_screen.dart';
import 'package:app/features/wallpaper_details/presentation/state/details_labels.dart';
import 'package:app/features/wallpaper_details/presentation/state/wallpaper_details_state.dart';
import 'package:app/shared/widgets/section_header.dart';

class DetailsFitSection extends ConsumerWidget {
  const DetailsFitSection({required this.summary, super.key});

  final WallpaperSummary summary;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final theme = MorphTheme.of(context);
    final result = ref
        .read(wallpaperDetailsRepositoryProvider)
        .evaluateFit(summary.width, summary.height, deviceScreen(context));
    if (result == null) return const SizedBox.shrink();
    final percent = (result.cropFraction * 100).round();
    final style = theme.typeScale.bodyMedium.copyWith(
      color: theme.colorScheme.onSurfaceVariant,
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SectionHeader(title: l10n.detailFitTitle),
        Padding(
          padding: const EdgeInsets.symmetric(
            horizontal: SpacingTokens.screenMarginCompact,
          ),
          child: Semantics(
            container: true,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  fitClassLabel(l10n, result.class_),
                  style: theme.typeScale.titleMedium.copyWith(
                    color: theme.colorScheme.onSurface,
                  ),
                ),
                const SizedBox(height: SpacingTokens.space4),
                Text(
                  percent <= 0
                      ? l10n.detailFitNoCrop
                      : l10n.detailFitCrop(percent),
                  style: style,
                ),
                if (result.requiresUpscaling) ...[
                  const SizedBox(height: SpacingTokens.space4),
                  Text(l10n.detailFitUpscale, style: style),
                ],
              ],
            ),
          ),
        ),
      ],
    );
  }
}
