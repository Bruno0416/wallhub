import 'package:app/app/navigation/router.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/collections/presentation/state/collections_list_state.dart';
import 'package:app/features/collections/presentation/widgets/collection_name_dialog.dart';
import 'package:app/shared/widgets/confirm_dialog.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/snack_bar.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// What the options sheet of a collection can do.
enum CollectionAction { rename, delete }

/// Opens the rename/delete choices of [collection] and runs the one picked.
Future<void> showCollectionOptions(
  BuildContext context,
  WidgetRef ref,
  Folder collection,
) async {
  final l10n = AppLocalizations.of(context);
  final action = await MorphBottomSheet.show<CollectionAction>(
    context,
    builder: (sheetContext) => Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        MorphListItem(
          headline: l10n.actionRename,
          leading: Icon(AppIcons.edit.regular),
          onTap: () => Navigator.of(sheetContext).pop(CollectionAction.rename),
        ),
        MorphListItem(
          headline: l10n.actionDelete,
          leading: Icon(AppIcons.delete.regular),
          onTap: () => Navigator.of(sheetContext).pop(CollectionAction.delete),
        ),
      ],
    ),
  );
  if (action == null || !context.mounted) return;
  switch (action) {
    case CollectionAction.rename:
      await renameCollection(context, ref, collection);
    case CollectionAction.delete:
      await deleteCollection(context, ref, collection);
  }
}

Future<void> createCollection(BuildContext context, WidgetRef ref) {
  final l10n = AppLocalizations.of(context);
  return showCollectionNameDialog(
    context,
    title: l10n.collectionsCreateTitle,
    confirmLabel: l10n.actionCreate,
    onSubmit: (name) async {
      await ref.read(collectionsListProvider.notifier).create(name);
    },
  );
}

/// Renames [collection]. Returns true when the new name was saved.
Future<bool> renameCollection(
  BuildContext context,
  WidgetRef ref,
  Folder collection,
) {
  final l10n = AppLocalizations.of(context);
  return showCollectionNameDialog(
    context,
    title: l10n.collectionsRenameTitle,
    confirmLabel: l10n.actionSave,
    initialName: collection.name,
    onSubmit: (name) => ref
        .read(collectionsListProvider.notifier)
        .rename(collection.id.toInt(), name),
  );
}

/// Asks, then deletes [collection]. Returns true when it was deleted.
Future<bool> deleteCollection(
  BuildContext context,
  WidgetRef ref,
  Folder collection,
) async {
  final l10n = AppLocalizations.of(context);
  final confirmed = await showConfirmDialog(
    context,
    title: l10n.collectionsDeleteTitle,
    body: l10n.collectionsDeleteBody(collection.name),
    confirmLabel: l10n.actionDelete,
  );
  if (!confirmed || !context.mounted) return false;
  try {
    await ref
        .read(collectionsListProvider.notifier)
        .delete(collection.id.toInt());
  } catch (e) {
    if (context.mounted) showAppSnackBar(context, errorText(l10n, e));
    return false;
  }
  if (context.mounted) showAppSnackBar(context, l10n.collectionsDeleted);
  return true;
}

/// Opens the collection screen.
void openCollection(BuildContext context, Folder collection) =>
    context.push(Routes.collection(collection.id.toInt()));
