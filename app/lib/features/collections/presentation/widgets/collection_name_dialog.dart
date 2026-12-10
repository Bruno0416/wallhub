import 'package:flutter/services.dart' show TextInputAction;
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:flutter/widgets.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// Asks for a collection name (create or rename). [onSubmit] performs the write; when it throws,
/// the dialog stays open and shows the reason under the field (empty or duplicate name).
/// Resolves true when [onSubmit] succeeded.
Future<bool> showCollectionNameDialog(
  BuildContext context, {
  required String title,
  required String confirmLabel,
  required Future<void> Function(String name) onSubmit,
  String initialName = '',
}) async {
  final saved = await MorphDialog.show<bool>(
    context,
    dialog: CollectionNameDialog(
      title: title,
      confirmLabel: confirmLabel,
      initialName: initialName,
      onSubmit: onSubmit,
    ),
  );
  return saved ?? false;
}

class CollectionNameDialog extends StatefulWidget {
  const CollectionNameDialog({
    required this.title,
    required this.confirmLabel,
    required this.onSubmit,
    this.initialName = '',
    super.key,
  });

  final String title;
  final String confirmLabel;
  final String initialName;
  final Future<void> Function(String name) onSubmit;

  @override
  State<CollectionNameDialog> createState() => _CollectionNameDialogState();
}

class _CollectionNameDialogState extends State<CollectionNameDialog> {
  late final _controller = TextEditingController(text: widget.initialName);
  Object? _error;
  bool _busy = false;

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await widget.onSubmit(_controller.text.trim());
      if (mounted) Navigator.of(context).pop(true);
    } catch (e) {
      if (mounted) {
        setState(() {
          _error = e;
          _busy = false;
        });
      }
    }
  }

  String? _errorText(AppLocalizations l10n) {
    final error = _error;
    if (error == null) return null;
    return switch (errorKindOf(error)) {
      ErrorKind.invalidInput => l10n.collectionsNameInvalid,
      ErrorKind.alreadyExists => l10n.collectionsNameTaken,
      _ => errorText(l10n, error),
    };
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return MorphDialog(
      title: widget.title,
      content: MorphTextField(
        controller: _controller,
        label: l10n.collectionsNameLabel,
        errorText: _errorText(l10n),
        textInputAction: TextInputAction.done,
        onChanged: (_) {
          if (_error != null) setState(() => _error = null);
        },
        onSubmitted: (_) => _submit(),
      ),
      actions: [
        MorphButton(
          style: MorphButtonStyle.text,
          onPressed: () => Navigator.of(context).pop(false),
          label: Text(l10n.actionCancel),
        ),
        MorphButton(
          style: MorphButtonStyle.text,
          enabled: !_busy,
          onPressed: _submit,
          label: Text(widget.confirmLabel),
        ),
      ],
    );
  }
}
