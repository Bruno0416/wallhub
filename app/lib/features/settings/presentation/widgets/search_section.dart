import 'package:app/features/preferences/presentation/state/preferences_state.dart';
import 'package:app/features/settings/presentation/widgets/settings_actions.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// Search history on/off and clearing it.
class SearchSection extends ConsumerWidget {
  const SearchSection({required this.preferences, super.key});

  final Preferences preferences;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    void toggle(bool value) => savePreference(
      context,
      ref,
      (p) => p.copyWith(searchHistoryEnabled: value),
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SectionHeader(title: l10n.settingsSectionSearch),
        MorphListItem(
          headline: l10n.settingsSearchHistory,
          supportingText: l10n.settingsSearchHistoryHint,
          leading: Icon(AppIcons.history.regular),
          trailing: MorphSwitch(
            value: preferences.searchHistoryEnabled,
            onChanged: toggle,
            semanticLabel: l10n.settingsSearchHistory,
          ),
          onTap: () => toggle(!preferences.searchHistoryEnabled),
        ),
        MorphListItem(
          headline: l10n.settingsClearHistory,
          leading: Icon(AppIcons.delete.regular),
          onTap: () => confirmAndClearHistory(context, ref),
        ),
      ],
    );
  }
}
