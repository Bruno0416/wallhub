import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/wallpaper/wallpaper.dart';
import 'package:flutter/widgets.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// Height of the text area under the cover mosaic, which grows with the text scale.
double collectionCardInfoHeight(BuildContext context) {
  final scaler = MediaQuery.textScalerOf(context);
  return scaler.scale(20) + scaler.scale(16) + SpacingTokens.space16;
}

/// One collection: a 2 x 2 mosaic of up to four covers, the name and the item count.
/// Tap opens it; the overflow button and a long press offer rename and delete.
class CollectionCard extends StatelessWidget {
  const CollectionCard({
    required this.collection,
    required this.onOpen,
    required this.onOptions,
    super.key,
  });

  final Folder collection;
  final VoidCallback onOpen;
  final VoidCallback onOptions;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = MorphTheme.of(context);
    final count = collection.itemCount;
    return MorphCard(
      type: MorphCardType.filled,
      padding: EdgeInsets.zero,
      onPressed: onOpen,
      onLongPress: onOptions,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Padding(
            padding: const EdgeInsets.all(SpacingTokens.space8),
            child: ExcludeSemantics(
              child: AspectRatio(
                aspectRatio: 1,
                child: _Mosaic(covers: collection.coverThumbs),
              ),
            ),
          ),
          Row(
            children: [
              Expanded(
                child: Padding(
                  padding: const EdgeInsetsDirectional.only(
                    start: SpacingTokens.space12,
                    bottom: SpacingTokens.space8,
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        collection.name,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: theme.typeScale.titleSmall.copyWith(
                          color: theme.colorScheme.onSurface,
                        ),
                      ),
                      Text(
                        l10n.collectionsItemCount(count),
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: theme.typeScale.bodySmall.copyWith(
                          color: theme.colorScheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ),
              ),
              MorphIconButton.standard(
                icon: Icon(AppIcons.more.regular),
                tooltip: l10n.collectionsOptionsTooltip(collection.name),
                onPressed: onOptions,
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _Mosaic extends StatelessWidget {
  const _Mosaic({required this.covers});

  final List<CoverThumb> covers;

  @override
  Widget build(BuildContext context) {
    final colors = MorphTheme.of(context).colorScheme;
    Widget cell(int i) => ClipRRect(
      borderRadius: BorderRadius.circular(ShapeTokens.small),
      child: i < covers.length
          ? WallpaperImage(providerId: covers[i].providerId, url: covers[i].url)
          : ColoredBox(color: colors.surfaceContainerHigh),
    );
    const gap = SpacingTokens.space4;
    return Column(
      children: [
        Expanded(
          child: Row(
            children: [
              Expanded(child: cell(0)),
              const SizedBox(width: gap),
              Expanded(child: cell(1)),
            ],
          ),
        ),
        const SizedBox(height: gap),
        Expanded(
          child: Row(
            children: [
              Expanded(child: cell(2)),
              const SizedBox(width: gap),
              Expanded(child: cell(3)),
            ],
          ),
        ),
      ],
    );
  }
}
