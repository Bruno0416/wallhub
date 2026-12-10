import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:app/shared/widgets/skeleton.dart';

class DetailsTagsSection extends StatelessWidget {
  const DetailsTagsSection({
    required this.detail,
    required this.onRetry,
    required this.onTagSelected,
    super.key,
  });

  final AsyncValue<WallpaperDetail> detail;
  final VoidCallback onRetry;

  /// Null when the provider cannot filter by tag: the chips are then plain labels.
  final ValueChanged<String>? onTagSelected;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = MorphTheme.of(context);
    final Widget body = detail.when(
      loading: () => const Padding(
        padding: EdgeInsets.symmetric(horizontal: SpacingTokens.space16),
        child: Row(
          children: [
            SkeletonBox(width: 72, height: ComponentTokens.chipHeight),
            SizedBox(width: SpacingTokens.space8),
            SkeletonBox(width: 96, height: ComponentTokens.chipHeight),
            SizedBox(width: SpacingTokens.space8),
            SkeletonBox(width: 64, height: ComponentTokens.chipHeight),
          ],
        ),
      ),
      error: (error, _) => Padding(
        padding: const EdgeInsets.symmetric(
          horizontal: SpacingTokens.screenMarginCompact,
        ),
        child: Semantics(
          liveRegion: true,
          child: Row(
            children: [
              Expanded(
                child: Text(
                  '${l10n.detailMetadataError} ${errorText(l10n, error)}',
                  style: theme.typeScale.bodyMedium.copyWith(
                    color: theme.colorScheme.onSurfaceVariant,
                  ),
                ),
              ),
              MorphButton.text(
                onPressed: onRetry,
                child: Text(l10n.actionRetry),
              ),
            ],
          ),
        ),
      ),
      data: (data) => data.tags.isEmpty
          ? const SizedBox.shrink()
          : Padding(
              padding: const EdgeInsets.symmetric(
                horizontal: SpacingTokens.screenMarginCompact,
              ),
              child: Wrap(
                spacing: SpacingTokens.space8,
                runSpacing: SpacingTokens.space4,
                children: [
                  for (final tag in data.tags)
                    Semantics(
                      label: onTagSelected == null
                          ? tag.name
                          : l10n.detailTagSearch(tag.name),
                      excludeSemantics: true,
                      button: onTagSelected != null,
                      child: MorphChip.assist(
                        label: tag.name,
                        onPressed: onTagSelected == null
                            ? null
                            : () => onTagSelected!(tag.name),
                      ),
                    ),
                ],
              ),
            ),
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SectionHeader(title: l10n.detailTags),
        body,
      ],
    );
  }
}
