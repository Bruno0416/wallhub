import 'package:app/app/navigation/router.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/collections/presentation/state/collection_items_state.dart';
import 'package:app/features/collections/presentation/state/collections_list_state.dart';
import 'package:app/features/collections/presentation/widgets/collection_actions.dart';
import 'package:app/shared/widgets/library/library_items_view.dart';
import 'package:app/shared/widgets/library/library_tile.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/snack_bar.dart';
import 'package:app/shared/widgets/state_message.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show Scaffold;
import 'package:morph_expressive/morph_expressive.dart';

/// The wallpapers of one collection, with rename, delete and remove-from-collection.
class CollectionScreen extends ConsumerWidget {
  const CollectionScreen({required this.collectionId, super.key});

  final int collectionId;

  Folder? _find(List<Folder>? all) {
    for (final c in all ?? const <Folder>[]) {
      if (c.id.toInt() == collectionId) return c;
    }
    return null;
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final all = ref.watch(collectionsListProvider);
    final collection = _find(all.value);
    final missing = all.hasValue && collection == null;
    final list = ref.watch(collectionItemsProvider(collectionId));
    final notifier = ref.read(collectionItemsProvider(collectionId).notifier);

    return Scaffold(
      appBar: MorphAppBar.top(
        titleText: collection?.name ?? '',
        leading: MorphIconButton.standard(
          icon: Icon(AppIcons.back.regular),
          tooltip: l10n.actionBack,
          onPressed: () => _leave(context),
        ),
        actions: [
          if (collection != null) ...[
            MorphIconButton.standard(
              icon: Icon(AppIcons.edit.regular),
              tooltip: l10n.actionRename,
              onPressed: () => renameCollection(context, ref, collection),
            ),
            MorphIconButton.standard(
              icon: Icon(AppIcons.delete.regular),
              tooltip: l10n.actionDelete,
              onPressed: () async {
                final deleted = await deleteCollection(
                  context,
                  ref,
                  collection,
                );
                if (deleted && context.mounted) _leave(context);
              },
            ),
          ],
        ],
      ),
      body: missing
          ? StateMessage(
              icon: AppIcons.folder,
              title: l10n.collectionNotFoundTitle,
              actionLabel: l10n.actionBack,
              onAction: () => _leave(context),
            )
          : LibraryItemsView(
              list: list,
              onLoadMore: notifier.loadMore,
              onRefresh: notifier.reload,
              onRetry: notifier.retry,
              errorTitle: l10n.collectionLoadErrorTitle,
              empty: StateMessage(
                icon: AppIcons.folder,
                title: l10n.collectionEmptyTitle,
                body: l10n.collectionEmptyBody,
              ),
              itemBuilder: (context, item, radius) => LibraryTile(
                summary: item.summary,
                radius: radius,
                actionIcon: AppIcons.close,
                actionSelected: false,
                actionTooltip: l10n.collectionRemoveItemTooltip,
                onOpen: () =>
                    context.push(Routes.wallpaper, extra: item.summary),
                onAction: () => _remove(context, ref, item.summary),
              ),
            ),
    );
  }

  void _leave(BuildContext context) {
    if (context.canPop()) {
      context.pop();
    } else {
      context.go(Routes.libraryTab(LibraryTab.collections));
    }
  }

  Future<void> _remove(
    BuildContext context,
    WidgetRef ref,
    WallpaperSummary summary,
  ) async {
    final l10n = AppLocalizations.of(context);
    final notifier = ref.read(collectionItemsProvider(collectionId).notifier);
    try {
      await notifier.remove(summary);
    } catch (e) {
      if (context.mounted) showAppSnackBar(context, errorText(l10n, e));
      return;
    }
    if (!context.mounted) return;
    showAppSnackBar(
      context,
      l10n.collectionItemRemoved,
      action: AppSnackBarAction(
        label: l10n.libraryUndo,
        onPressed: () async {
          try {
            await notifier.restore(summary);
          } catch (e) {
            if (context.mounted) showAppSnackBar(context, errorText(l10n, e));
          }
        },
      ),
    );
  }
}
