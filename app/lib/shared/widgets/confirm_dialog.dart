import 'package:app/l10n/app_localizations.dart';
import 'package:flutter/widgets.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// Asks the user to confirm an action. Resolves true only when [confirmLabel] was chosen.
Future<bool> showConfirmDialog(
  BuildContext context, {
  required String title,
  required String confirmLabel,
  String? body,
}) async {
  final l10n = AppLocalizations.of(context);
  final result = await MorphDialog.show<bool>(
    context,
    dialog: Builder(
      builder: (dialogContext) => MorphDialog(
        title: title,
        content: body == null ? null : Text(body),
        actions: [
          MorphButton(
            style: MorphButtonStyle.text,
            onPressed: () => Navigator.of(dialogContext).pop(false),
            label: Text(l10n.actionCancel),
          ),
          MorphButton(
            style: MorphButtonStyle.text,
            onPressed: () => Navigator.of(dialogContext).pop(true),
            label: Text(confirmLabel),
          ),
        ],
      ),
    ),
  );
  return result ?? false;
}
