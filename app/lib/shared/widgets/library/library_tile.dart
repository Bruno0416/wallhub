import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/wallpaper/wallpaper.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// A wallpaper of the local library: the shared tile plus the provider of origin and one
/// round action (remove from favourites, remove from collection) in the top corner.
class LibraryTile extends ConsumerWidget {
  const LibraryTile({
    required this.summary,
    required this.radius,
    required this.onOpen,
    required this.actionIcon,
    required this.actionTooltip,
    required this.onAction,
    this.actionSelected = true,
    super.key,
  });

  final WallpaperSummary summary;
  final double radius;
  final VoidCallback onOpen;
  final AppIcon actionIcon;
  final String actionTooltip;
  final VoidCallback onAction;

  /// Draws the filled glyph (a favourite that is on).
  final bool actionSelected;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final extra = ExtraColorRoles.of(context);
    final provider = ref.watch(providerNameProvider(summary.key.providerId));
    return Stack(
      fit: StackFit.expand,
      children: [
        WallpaperTile(
          summary: summary,
          radius: radius,
          showFavorite: false,
          onTap: onOpen,
        ),
        PositionedDirectional(
          start: SpacingTokens.space8,
          bottom: SpacingTokens.space8,
          end: SpacingTokens.space8,
          child: Align(
            alignment: AlignmentDirectional.bottomStart,
            // The tile's own semantics already name the provider.
            child: ExcludeSemantics(
              child: DecoratedBox(
                decoration: BoxDecoration(
                  color: extra.imageScrim.withValues(
                    alpha: OpacityTokens.badgeBackdrop,
                  ),
                  borderRadius: BorderRadius.circular(ShapeTokens.full),
                ),
                child: Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: SpacingTokens.space8,
                    vertical: SpacingTokens.space4,
                  ),
                  child: Text(
                    provider,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: MorphTheme.of(context).typeScale.labelSmall
                        .copyWith(color: extra.onImage),
                  ),
                ),
              ),
            ),
          ),
        ),
        PositionedDirectional(
          top: 0,
          end: 0,
          child: Semantics(
            button: true,
            label: actionTooltip,
            excludeSemantics: true,
            child: GestureDetector(
              behavior: HitTestBehavior.opaque,
              onTap: onAction,
              child: SizedBox(
                width: SpacingTokens.touchTarget,
                height: SpacingTokens.touchTarget,
                child: Center(
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      shape: BoxShape.circle,
                      color: extra.imageScrim.withValues(
                        alpha: OpacityTokens.badgeBackdrop,
                      ),
                    ),
                    child: SizedBox.square(
                      dimension: ComponentTokens.thumbnailBadgeSize + 8,
                      child: Icon(
                        actionIcon.resolve(selected: actionSelected),
                        size: IconSizeTokens.small,
                        color: extra.onImage,
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ],
    );
  }
}
