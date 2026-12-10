import 'package:app/app/config/product.dart';
import 'package:material_ui/material_ui.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/state_message.dart';
import 'package:app/shared/widgets/app_icons.dart';

/// Shown when the core cannot start (storage cannot be opened). Never shows internals.
class StartupErrorScreen extends StatelessWidget {
  const StartupErrorScreen({required this.onRetry, super.key});

  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return Scaffold(
      body: SafeArea(
        child: Center(
          child: StateMessage(
            icon: AppIcons.error,
            title: l10n.startupErrorTitle(Product.name),
            body: l10n.startupErrorBody,
            actionLabel: l10n.actionRetry,
            onAction: onRetry,
          ),
        ),
      ),
    );
  }
}
