import 'package:app/app/navigation/router.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/library/presentation/state/favorites_list_state.dart';
import 'package:app/shared/widgets/library/library_items_view.dart';
import 'package:app/shared/widgets/library/library_tile.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/snack_bar.dart';
import 'package:app/shared/widgets/state_message.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// Favourites: every favourite of every provider, newest or oldest first.
class FavoritesTab extends ConsumerWidget {
  const FavoritesTab({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final list = ref.watch(favoritesListProvider);
    final notifier = ref.read(favoritesListProvider.notifier);
    return LibraryItemsView(
      storageKey: 'library-favorites',
      list: list,
      onLoadMore: notifier.loadMore,
      onRefresh: notifier.reload,
      onRetry: notifier.retry,
      errorTitle: l10n.libraryLoadErrorTitle,
      header: _SortChips(
        sort: list.sort,
        onChanged: (sort) => notifier.setSort(sort),
      ),
      empty: StateMessage(
        icon: AppIcons.favorite,
        title: l10n.libraryFavoritesEmptyTitle,
        body: l10n.libraryFavoritesEmptyBody,
        actionLabel: l10n.libraryFavoritesEmptyAction,
        onAction: () => context.go(Routes.explore),
      ),
      itemBuilder: (context, item, radius) => LibraryTile(
        summary: item.summary,
        radius: radius,
        actionIcon: AppIcons.favorite,
        actionTooltip: l10n.libraryRemoveFavoriteTooltip,
        onOpen: () => context.push(Routes.wallpaper, extra: item.summary),
        onAction: () => _remove(context, ref, item.summary),
      ),
    );
  }

  Future<void> _remove(
    BuildContext context,
    WidgetRef ref,
    WallpaperSummary summary,
  ) async {
    final l10n = AppLocalizations.of(context);
    final notifier = ref.read(favoritesListProvider.notifier);
    try {
      await notifier.remove(summary);
    } catch (e) {
      if (context.mounted) showAppSnackBar(context, errorText(l10n, e));
      return;
    }
    if (!context.mounted) return;
    showAppSnackBar(
      context,
      l10n.libraryFavoriteRemoved,
      action: AppSnackBarAction(
        label: l10n.libraryUndo,
        onPressed: () => _undo(context, ref, summary),
      ),
    );
  }

  Future<void> _undo(
    BuildContext context,
    WidgetRef ref,
    WallpaperSummary summary,
  ) async {
    try {
      await ref.read(favoritesListProvider.notifier).restore(summary);
    } catch (e) {
      if (context.mounted) {
        showAppSnackBar(context, errorText(AppLocalizations.of(context), e));
      }
    }
  }
}

class _SortChips extends StatelessWidget {
  const _SortChips({required this.sort, required this.onChanged});

  final LibrarySort sort;
  final ValueChanged<LibrarySort> onChanged;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return Padding(
      padding: const EdgeInsets.fromLTRB(
        SpacingTokens.screenMarginCompact,
        SpacingTokens.space4,
        SpacingTokens.screenMarginCompact,
        SpacingTokens.space12,
      ),
      child: MorphChipGroup(
        groupLabel: l10n.librarySortLabel,
        child: Wrap(
          spacing: SpacingTokens.space8,
          runSpacing: SpacingTokens.space8,
          children: [
            MorphChip.filter(
              label: l10n.librarySortNewest,
              selected: sort == LibrarySort.newestFirst,
              onPressed: () => onChanged(LibrarySort.newestFirst),
            ),
            MorphChip.filter(
              label: l10n.librarySortOldest,
              selected: sort == LibrarySort.oldestFirst,
              onPressed: () => onChanged(LibrarySort.oldestFirst),
            ),
          ],
        ),
      ),
    );
  }
}
