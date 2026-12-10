import 'package:app/core/errors/error_text.dart';
import 'package:app/core/images/image_file_source.dart';
import 'package:app/features/search/presentation/state/search_history_provider.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/preferences/presentation/state/preferences_state.dart';
import 'package:app/features/settings/presentation/state/storage_state.dart';
import 'package:app/shared/widgets/confirm_dialog.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/snack_bar.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Asks, then clears the search history of every provider.
Future<void> confirmAndClearHistory(BuildContext context, WidgetRef ref) async {
  final l10n = AppLocalizations.of(context);
  final confirmed = await showConfirmDialog(
    context,
    title: l10n.settingsClearHistoryTitle,
    body: l10n.settingsClearHistoryBody,
    confirmLabel: l10n.actionClear,
  );
  if (!confirmed || !context.mounted) return;
  try {
    await ref.read(searchHistoryRepositoryProvider).clear();
  } catch (e) {
    if (context.mounted) showAppSnackBar(context, errorText(l10n, e));
    return;
  }
  if (context.mounted) showAppSnackBar(context, l10n.settingsHistoryCleared);
}

/// Asks, then empties the on-device image cache.
Future<void> confirmAndClearCache(BuildContext context, WidgetRef ref) async {
  final l10n = AppLocalizations.of(context);
  final confirmed = await showConfirmDialog(
    context,
    title: l10n.settingsClearCacheTitle,
    body: l10n.settingsClearCacheBody,
    confirmLabel: l10n.actionClear,
  );
  if (!confirmed || !context.mounted) return;
  try {
    await ref.read(imageFileSourceProvider).clear();
  } catch (e) {
    if (context.mounted) showAppSnackBar(context, errorText(l10n, e));
    return;
  }
  ref.invalidate(imageCacheStatsProvider);
  if (context.mounted) showAppSnackBar(context, l10n.settingsCacheCleared);
}

/// Applies and saves a preference; tells the user when saving failed (the value rolls back).
Future<void> savePreference(
  BuildContext context,
  WidgetRef ref,
  Preferences Function(Preferences current) change,
) async {
  try {
    await ref.read(preferencesProvider.notifier).change(change);
  } catch (e) {
    if (context.mounted) {
      showAppSnackBar(context, errorText(AppLocalizations.of(context), e));
    }
  }
}
