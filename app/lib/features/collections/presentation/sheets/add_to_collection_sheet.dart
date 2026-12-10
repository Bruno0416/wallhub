import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/features/collections/presentation/state/collection_membership_state.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/shared/widgets/state_message.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/snack_bar.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Opens the "Add to collection" bottom sheet for [summary].
Future<void> showAddToCollectionSheet(
  BuildContext context,
  WallpaperSummary summary,
) => MorphBottomSheet.show<void>(
  context,
  builder: (_) => AddToCollectionSheet(summary: summary),
);

/// Lists the collections with a check mark on the ones that contain the wallpaper. Tapping a row
/// toggles membership; "New collection" asks for a name and adds the wallpaper to it.
class AddToCollectionSheet extends ConsumerWidget {
  const AddToCollectionSheet({required this.summary, super.key});

  final WallpaperSummary summary;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final theme = MorphTheme.of(context);
    final membership = ref.watch(collectionMembershipProvider(summary.key));
    final bottomInset = MediaQuery.viewPaddingOf(context).bottom;

    Future<void> toggle(Folder folder) async {
      try {
        final added = await ref
            .read(collectionMembershipProvider(summary.key).notifier)
            .toggle(folder, summary);
        if (!context.mounted) return;
        showAppSnackBar(
          context,
          added
              ? l10n.detailCollectionAdded(folder.name)
              : l10n.detailCollectionRemoved(folder.name),
        );
      } catch (e) {
        if (!context.mounted) return;
        showAppSnackBar(context, errorText(l10n, e));
      }
    }

    Future<void> create() async {
      final name = await showDialogForNewCollection(context, summary);
      if (name == null || !context.mounted) return;
      showAppSnackBar(context, l10n.detailCollectionAdded(name));
    }

    return Padding(
      padding: EdgeInsets.only(bottom: bottomInset),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Padding(
            padding: const EdgeInsetsDirectional.fromSTEB(
              SpacingTokens.space24,
              SpacingTokens.space8,
              SpacingTokens.space24,
              SpacingTokens.space8,
            ),
            child: Semantics(
              header: true,
              child: Text(
                l10n.detailCollectionTitle,
                style: theme.typeScale.titleLarge.copyWith(
                  color: theme.colorScheme.onSurface,
                ),
              ),
            ),
          ),
          membership.when(
            loading: () => const Padding(
              padding: EdgeInsets.all(SpacingTokens.space32),
              child: Center(child: MorphProgressIndicator.circular()),
            ),
            error: (error, _) => StateMessage(
              kind: StateMessageKind.error,
              title: l10n.detailCollectionLoadError,
              body: errorText(l10n, error),
              actionLabel: l10n.actionRetry,
              onAction: () =>
                  ref.invalidate(collectionMembershipProvider(summary.key)),
            ),
            data: (data) => Flexible(
              child: ListView(
                shrinkWrap: true,
                children: [
                  MorphListItem(
                    headline: l10n.detailCollectionNew,
                    leading: Icon(AppIcons.add.regular),
                    onTap: create,
                  ),
                  for (final folder in data.collections)
                    Semantics(
                      checked: data.memberOf.contains(folder.id.toInt()),
                      child: MorphListItem(
                        key: ValueKey('folder-${folder.id}'),
                        headline: folder.name,
                        supportingText: l10n.detailCollectionCount(
                          folder.itemCount,
                        ),
                        leading: Icon(
                          (data.memberOf.contains(folder.id.toInt())
                                  ? AppIcons.folderOpen
                                  : AppIcons.folder)
                              .resolve(
                                selected: data.memberOf.contains(
                                  folder.id.toInt(),
                                ),
                              ),
                        ),
                        trailing: data.memberOf.contains(folder.id.toInt())
                            ? Icon(
                                AppIcons.check.regular,
                                color: theme.colorScheme.primary,
                              )
                            : null,
                        selected: data.memberOf.contains(folder.id.toInt()),
                        onTap: () => toggle(folder),
                      ),
                    ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// Asks for a collection name and creates it with [summary] inside. Returns the created name, or
/// null when cancelled.
Future<String?> showDialogForNewCollection(
  BuildContext context,
  WallpaperSummary summary,
) => MorphDialog.show<String>(
  context,
  dialog: NewCollectionDialog(summary: summary),
);

class NewCollectionDialog extends ConsumerStatefulWidget {
  const NewCollectionDialog({required this.summary, super.key});

  final WallpaperSummary summary;

  @override
  ConsumerState<NewCollectionDialog> createState() =>
      _NewCollectionDialogState();
}

class _NewCollectionDialogState extends ConsumerState<NewCollectionDialog> {
  final TextEditingController _name = TextEditingController();
  String? _error;
  bool _busy = false;

  @override
  void dispose() {
    _name.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (_busy) return;
    final l10n = AppLocalizations.of(context);
    final name = _name.text.trim();
    if (name.isEmpty) {
      setState(() => _error = l10n.detailCollectionNameEmpty);
      return;
    }
    final notifier = ref.read(
      collectionMembershipProvider(widget.summary.key).notifier,
    );
    final existing = ref
        .read(collectionMembershipProvider(widget.summary.key))
        .value
        ?.collections;
    if (existing != null &&
        existing.any((f) => f.name.toLowerCase() == name.toLowerCase())) {
      setState(() => _error = l10n.detailCollectionNameTaken);
      return;
    }
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await notifier.createAndAdd(name, widget.summary);
      if (mounted) Navigator.of(context).pop(name);
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _busy = false;
        _error = switch (errorKindOf(e)) {
          ErrorKind.alreadyExists => l10n.detailCollectionNameTaken,
          ErrorKind.invalidInput => l10n.detailCollectionNameEmpty,
          _ => errorText(l10n, e),
        };
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return MorphDialog(
      title: l10n.detailCollectionNew,
      content: MorphTextField(
        controller: _name,
        label: l10n.detailCollectionNameLabel,
        errorText: _error,
        autofocus: true,
        textInputAction: TextInputAction.done,
        textCapitalization: TextCapitalization.sentences,
        onChanged: (_) {
          if (_error != null) setState(() => _error = null);
        },
        onSubmitted: (_) => _submit(),
      ),
      actions: [
        MorphButton.text(
          onPressed: _busy ? null : () => Navigator.of(context).pop(),
          child: Text(l10n.actionCancel),
        ),
        MorphButton.text(
          onPressed: _busy ? null : _submit,
          child: Text(l10n.actionCreate),
        ),
      ],
    );
  }
}
