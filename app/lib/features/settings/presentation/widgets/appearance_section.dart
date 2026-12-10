import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/preferences/presentation/state/preferences_state.dart';
import 'package:app/features/settings/presentation/widgets/settings_actions.dart';
import 'package:app/features/settings/presentation/widgets/settings_choice_group.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Theme and grid density.
class AppearanceSection extends ConsumerWidget {
  const AppearanceSection({required this.preferences, super.key});

  final Preferences preferences;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SectionHeader(title: l10n.settingsSectionAppearance),
        SettingsChoiceGroup<ThemePreference>(
          label: l10n.settingsThemeLabel,
          selected: preferences.theme,
          options: [
            (ThemePreference.system, l10n.settingsThemeSystem),
            (ThemePreference.light, l10n.settingsThemeLight),
            (ThemePreference.dark, l10n.settingsThemeDark),
          ],
          onChanged: (value) =>
              savePreference(context, ref, (p) => p.copyWith(theme: value)),
        ),
        SettingsChoiceGroup<GridDensity>(
          label: l10n.settingsDensityLabel,
          selected: preferences.density,
          options: [
            (GridDensity.compact, l10n.settingsDensityCompact),
            (GridDensity.comfortable, l10n.settingsDensityComfortable),
            (GridDensity.large, l10n.settingsDensityLarge),
          ],
          onChanged: (value) =>
              savePreference(context, ref, (p) => p.copyWith(density: value)),
        ),
        SectionHeader(title: l10n.settingsSectionLanguage),
        SettingsChoiceGroup<String?>(
          label: l10n.settingsSectionLanguage,
          selected: preferences.locale,
          options: [
            (null, l10n.settingsLanguageSystem),
            ('en', l10n.settingsLanguageEnglish),
            ('es', l10n.settingsLanguageSpanish),
          ],
          onChanged: (value) => savePreference(
            context,
            ref,
            (p) => p.copyWith(locale: () => value),
          ),
        ),
      ],
    );
  }
}
