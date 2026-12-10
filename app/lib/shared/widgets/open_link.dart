import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/snack_bar.dart';
import 'package:flutter/widgets.dart';
import 'package:url_launcher/url_launcher.dart';

/// Opens an http(s) [url] in the user's browser (never inside the app); tells the user when it
/// cannot be opened.
Future<void> openLink(BuildContext context, String url) async {
  final l10n = AppLocalizations.of(context);
  final uri = Uri.tryParse(url);
  var opened = false;
  if (uri != null && (uri.scheme == 'https' || uri.scheme == 'http')) {
    try {
      opened = await launchUrl(uri, mode: LaunchMode.externalApplication);
    } catch (_) {
      opened = false;
    }
  }
  if (!opened && context.mounted) {
    showAppSnackBar(context, l10n.aboutLinkFailed);
  }
}
