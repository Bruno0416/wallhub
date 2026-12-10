import 'package:app/features/settings/presentation/state/storage_state.dart';
import 'package:app/features/settings/presentation/widgets/settings_actions.dart';
import 'package:app/shared/formatting/wallpaper_formatting.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// Image cache size and clearing it.
class StorageSection extends ConsumerWidget {
  const StorageSection({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final locale = Localizations.localeOf(context).toString();
    final stats = ref.watch(imageCacheStatsProvider);
    final supporting = stats.when(
      data: (s) => l10n.settingsCacheValue(
        formatBytes(s.imageBytes.toInt(), locale),
        formatBytes(s.limitBytes.toInt(), locale),
      ),
      error: (_, _) => l10n.settingsCacheLoadError,
      loading: () => null,
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SectionHeader(title: l10n.settingsSectionStorage),
        MorphListItem(
          headline: l10n.settingsCacheLabel,
          supportingText: supporting,
          leading: Icon(AppIcons.storage.regular),
        ),
        MorphListItem(
          headline: l10n.settingsClearCache,
          leading: Icon(AppIcons.delete.regular),
          onTap: () => confirmAndClearCache(context, ref),
        ),
      ],
    );
  }
}
