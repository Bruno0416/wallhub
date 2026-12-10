import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/shared/formatting/wallpaper_formatting.dart';
import 'package:app/features/wallpaper_details/presentation/state/details_labels.dart';
import 'package:app/features/wallpaper_details/presentation/widgets/chrome_scrim.dart';
import 'package:app/features/wallpaper_details/presentation/state/wallpaper_details_state.dart';
import 'package:app/features/wallpaper_details/presentation/widgets/download_button.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/features/library/presentation/state/favorites_state.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Bottom panel over the wallpaper: provider, title, metadata and the actions (download first).
class DetailsPanel extends ConsumerWidget {
  const DetailsPanel({
    required this.summary,
    required this.onToggleFavourite,
    required this.onAddToCollection,
    required this.onShowInfo,
    super.key,
  });

  final WallpaperSummary summary;
  final VoidCallback onToggleFavourite;
  final VoidCallback onAddToCollection;
  final VoidCallback onShowInfo;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final theme = MorphTheme.of(context);
    final extra = ExtraColorRoles.of(context);
    final locale = Localizations.localeOf(context).toString();
    final providerName = ref.watch(
      providerNameProvider(summary.key.providerId),
    );
    final tags = ref.watch(
      wallpaperDetailsProvider(summary.key).select((d) => d.value?.tags),
    );
    final uploader = ref.watch(
      wallpaperDetailsProvider(summary.key).select((d) => d.value?.uploader),
    );
    final isFavourite = ref.watch(isFavoriteProvider(summary.key));
    final bottom = MediaQuery.viewPaddingOf(context).bottom;
    final largeText = MediaQuery.textScalerOf(context).scale(1) > 1.3;
    const margin = SpacingTokens.screenMarginCompact;

    final iconButtons = [
      MorphIconButton.tonal(
        size: MorphIconButtonSize.md,
        isSelected: isFavourite,
        icon: Icon(AppIcons.favorite.regular),
        selectedIcon: Icon(AppIcons.favorite.filled),
        tooltip: isFavourite
            ? l10n.detailFavouriteRemove
            : l10n.detailFavouriteAdd,
        semanticLabel: isFavourite
            ? l10n.detailFavouriteRemove
            : l10n.detailFavouriteAdd,
        onPressed: onToggleFavourite,
      ),
      MorphIconButton.tonal(
        size: MorphIconButtonSize.md,
        icon: Icon(AppIcons.folder.regular),
        tooltip: l10n.detailCollectionAdd,
        semanticLabel: l10n.detailCollectionAdd,
        onPressed: onAddToCollection,
      ),
      MorphIconButton.tonal(
        size: MorphIconButtonSize.md,
        icon: Icon(AppIcons.info.regular),
        tooltip: l10n.detailInfo,
        semanticLabel: l10n.detailInfo,
        onPressed: onShowInfo,
      ),
    ];

    return DecoratedBox(
      decoration: imageScrimDecoration(context, top: false),
      child: Padding(
        padding: EdgeInsets.fromLTRB(
          margin,
          SpacingTokens.space64,
          margin,
          bottom + SpacingTokens.space16,
        ),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              providerName,
              style: theme.typeScale.labelLarge.copyWith(color: extra.onImage),
            ),
            const SizedBox(height: SpacingTokens.space4),
            Semantics(
              header: true,
              child: Text(
                detailTitle(l10n, summary, tags),
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: theme.typeScale.headlineSmall.copyWith(
                  color: extra.onImage,
                ),
              ),
            ),
            const SizedBox(height: SpacingTokens.space4),
            Text(
              metadataLine(summary, locale),
              maxLines: 2,
              overflow: TextOverflow.ellipsis,
              style: theme.typeScale.bodyMedium.copyWith(color: extra.onImage),
            ),
            if (uploader != null && uploader.isNotEmpty)
              Text(
                l10n.detailUploadedBy(uploader),
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: theme.typeScale.bodySmall.copyWith(color: extra.onImage),
              ),
            const SizedBox(height: SpacingTokens.space16),
            if (largeText) ...[
              DownloadButton(summary: summary),
              const SizedBox(height: SpacingTokens.space8),
              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: iconButtons,
              ),
            ] else
              Row(
                children: [
                  Expanded(child: DownloadButton(summary: summary)),
                  for (final button in iconButtons) ...[
                    const SizedBox(width: SpacingTokens.space8),
                    button,
                  ],
                ],
              ),
          ],
        ),
      ),
    );
  }
}
