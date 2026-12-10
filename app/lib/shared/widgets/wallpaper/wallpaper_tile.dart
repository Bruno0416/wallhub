import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart'
    show InkWell, Material, MaterialType;
import 'package:app/app/theme/theme.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/library/presentation/state/favorites_state.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/snack_bar.dart';
import 'package:app/shared/widgets/wallpaper/wallpaper_image.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Display name of a provider from the catalogue (falls back to the id until it loads).
final providerNameProvider = Provider.family<String, String>((ref, id) {
  final catalog = ref.watch(providerCatalogProvider).value;
  for (final p in catalog ?? const <ProviderInfo>[]) {
    if (p.descriptor.id == id) return p.descriptor.displayName;
  }
  return id;
});

/// One wallpaper cell: image filling its parent (the grid fixes the aspect ratio, so nothing
/// shifts while images load), theme radius, favourite heart on a scrim, accessible label made of
/// resolution and provider (no invented titles).
class WallpaperTile extends ConsumerWidget {
  const WallpaperTile({
    required this.summary,
    required this.onTap,
    this.showFavorite = true,
    this.radius = ShapeTokens.thumbnailComfortable,
    super.key,
  });

  final WallpaperSummary summary;
  final VoidCallback onTap;
  final bool showFavorite;
  final double radius;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final provider = ref.watch(providerNameProvider(summary.key.providerId));
    final label = l10n.wallpaperTileLabel(
      summary.width,
      summary.height,
      provider,
    );
    final shape = BorderRadius.circular(radius);
    return ClipRRect(
      borderRadius: shape,
      child: Stack(
        fit: StackFit.expand,
        children: [
          Semantics(
            button: true,
            label: label,
            container: true,
            child: WallpaperImage(
              providerId: summary.key.providerId,
              url: summary.thumbUrl,
              foreground: Material(
                type: MaterialType.transparency,
                child: InkWell(onTap: onTap, borderRadius: shape),
              ),
            ),
          ),
          if (showFavorite)
            PositionedDirectional(
              top: 0,
              end: 0,
              child: _FavoriteButton(summary: summary),
            ),
        ],
      ),
    );
  }
}

class _FavoriteButton extends ConsumerWidget {
  const _FavoriteButton({required this.summary});

  final WallpaperSummary summary;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final extra = ExtraColorRoles.of(context);
    final isFavorite = ref.watch(isFavoriteProvider(summary.key));
    return Semantics(
      button: true,
      toggled: isFavorite,
      label: isFavorite
          ? l10n.wallpaperFavoriteRemove
          : l10n.wallpaperFavoriteAdd,
      excludeSemantics: true,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: () => _toggle(context, ref),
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
                  AppIcons.favorite.resolve(selected: isFavorite),
                  size: IconSizeTokens.small,
                  color: extra.onImage,
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }

  Future<void> _toggle(BuildContext context, WidgetRef ref) async {
    final l10n = AppLocalizations.of(context);
    try {
      await ref.read(favoritesProvider.notifier).toggle(summary);
    } catch (e) {
      if (context.mounted) {
        showAppSnackBar(context, errorText(l10n, e));
      }
    }
  }
}
