import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/shared/formatting/wallpaper_formatting.dart';
import 'package:app/features/wallpaper_details/presentation/state/details_labels.dart';
import 'package:app/features/wallpaper_details/presentation/state/wallpaper_details_state.dart';
import 'package:app/features/wallpaper_details/presentation/widgets/details_fit_section.dart';
import 'package:app/features/wallpaper_details/presentation/widgets/details_palette_section.dart';
import 'package:app/features/wallpaper_details/presentation/widgets/details_tags_section.dart';
import 'package:app/features/wallpaper_details/presentation/widgets/external_link.dart';
import 'package:app/features/wallpaper_details/presentation/widgets/similar_strip.dart';

/// Opens the expandable information sheet of a wallpaper.
Future<void> showDetailsInfoSheet(
  BuildContext context, {
  required WallpaperSummary summary,
  required ValueChanged<String> onTagSelected,
  required ValueChanged<WallpaperSummary> onOpenSimilar,
}) => MorphBottomSheet.show<void>(
  context,
  expandToFullScreen: true,
  fullScreenTitle: AppLocalizations.of(context).detailInfo,
  builder: (sheetContext) => DetailsInfoSheet(
    summary: summary,
    // Leaving for another screen closes the sheet first.
    onTagSelected: (tag) {
      Navigator.of(sheetContext).pop();
      onTagSelected(tag);
    },
    onOpenSimilar: (similar) {
      Navigator.of(sheetContext).pop();
      onOpenSimilar(similar);
    },
  ),
);

/// Secondary data of a wallpaper: metadata, tags, uploader, colours, fit on this screen and
/// similar wallpapers. Shows what the summary already holds right away; tags and uploader come
/// from the detail request and have their own loading and error state.
class DetailsInfoSheet extends ConsumerWidget {
  const DetailsInfoSheet({
    required this.summary,
    required this.onTagSelected,
    required this.onOpenSimilar,
    super.key,
  });

  final WallpaperSummary summary;
  final ValueChanged<String> onTagSelected;
  final ValueChanged<WallpaperSummary> onOpenSimilar;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final theme = MorphTheme.of(context);
    final locale = Localizations.localeOf(context).toString();
    final detail = ref.watch(wallpaperDetailsProvider(summary.key));
    final providerName = ref.watch(
      providerNameProvider(summary.key.providerId),
    );
    final caps = ref.watch(
      providerCapabilitiesProvider(summary.key.providerId),
    );
    final tags = detail.value?.tags;
    final uploader = detail.value?.uploader;
    final bottomInset = MediaQuery.viewPaddingOf(context).bottom;
    const margin = SpacingTokens.screenMarginCompact;

    return ListView(
      padding: EdgeInsets.only(bottom: bottomInset + SpacingTokens.space24),
      children: [
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: margin),
          child: Semantics(
            header: true,
            child: Text(
              detailTitle(l10n, summary, tags),
              style: theme.typeScale.titleLarge.copyWith(
                color: theme.colorScheme.onSurface,
              ),
            ),
          ),
        ),
        if (uploader != null && uploader.isNotEmpty)
          Padding(
            padding: const EdgeInsets.fromLTRB(
              margin,
              SpacingTokens.space4,
              margin,
              0,
            ),
            child: Text(
              l10n.detailUploadedBy(uploader),
              style: theme.typeScale.bodyMedium.copyWith(
                color: theme.colorScheme.onSurfaceVariant,
              ),
            ),
          ),
        const SizedBox(height: SpacingTokens.space8),
        _MetadataRows(
          summary: summary,
          providerName: providerName,
          locale: locale,
        ),
        DetailsTagsSection(
          detail: detail,
          onRetry: () => ref.invalidate(wallpaperDetailsProvider(summary.key)),
          onTagSelected: caps?.tagFilters == true ? onTagSelected : null,
        ),
        if (summary.colors.isNotEmpty)
          DetailsPaletteSection(colors: summary.colors),
        DetailsFitSection(summary: summary),
        if (caps?.similar == true)
          SimilarStrip(summary: summary, onOpen: onOpenSimilar),
      ],
    );
  }
}

class _MetadataRows extends StatelessWidget {
  const _MetadataRows({
    required this.summary,
    required this.providerName,
    required this.locale,
  });

  final WallpaperSummary summary;
  final String providerName;
  final String locale;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final ratio = aspectRatioLabel(summary.width, summary.height);
    final format = formatFromMime(summary.mime);
    final rows = <(String, String)>[
      (l10n.detailProvider, providerName),
      (l10n.detailResolution, '${summary.width} × ${summary.height}'),
      if (ratio != null) (l10n.detailAspectRatio, ratio),
      if (format != null) (l10n.detailFormat, format),
      if (summary.fileSize != null)
        (l10n.detailFileSize, formatBytes(summary.fileSize!.toInt(), locale)),
      if (summary.category != null)
        (l10n.detailCategory, categoryLabel(l10n, summary.category!)),
      (l10n.detailRating, ratingLabel(l10n, summary.rating)),
      if (summary.views != null)
        (l10n.detailViews, formatCount(summary.views!.toInt(), locale)),
      if (summary.favorites != null)
        (
          l10n.detailFavouritesCount,
          formatCount(summary.favorites!.toInt(), locale),
        ),
      if (summary.createdAt != null)
        (l10n.detailUploadedOn, formatDate(summary.createdAt!.toInt(), locale)),
    ];
    final source = summary.sourceUrl;
    return Column(
      children: [
        for (final (label, value) in rows) _InfoRow(label: label, value: value),
        if (source != null && source.isNotEmpty)
          _InfoRow(
            label: l10n.detailSource,
            value: source,
            onTap: () => openExternalUrl(context, source),
          ),
      ],
    );
  }
}

class _InfoRow extends StatelessWidget {
  const _InfoRow({required this.label, required this.value, this.onTap});

  final String label;
  final String value;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final theme = MorphTheme.of(context);
    final colors = theme.colorScheme;
    final row = ConstrainedBox(
      constraints: const BoxConstraints(minHeight: SpacingTokens.touchTarget),
      child: Padding(
        padding: const EdgeInsets.symmetric(
          horizontal: SpacingTokens.screenMarginCompact,
          vertical: SpacingTokens.space8,
        ),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Expanded(
              flex: 2,
              child: Text(
                label,
                style: theme.typeScale.bodyMedium.copyWith(
                  color: colors.onSurfaceVariant,
                ),
              ),
            ),
            const SizedBox(width: SpacingTokens.space16),
            Expanded(
              flex: 3,
              child: Text(
                value,
                textAlign: TextAlign.end,
                maxLines: 3,
                overflow: TextOverflow.ellipsis,
                style: theme.typeScale.bodyMedium.copyWith(
                  color: onTap == null ? colors.onSurface : colors.primary,
                ),
              ),
            ),
          ],
        ),
      ),
    );
    if (onTap == null) return Semantics(container: true, child: row);
    return Semantics(
      container: true,
      button: true,
      onTap: onTap,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: onTap,
        child: row,
      ),
    );
  }
}
