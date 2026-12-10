import 'package:app/app/config/product.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/preferences/presentation/state/preferences_state.dart';
import 'package:app/features/settings/presentation/widgets/settings_actions.dart';
import 'package:app/features/settings/presentation/widgets/settings_choice_group.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// Duplicate policy and the (fixed, read-only) destination folder.
class DownloadsSection extends ConsumerWidget {
  const DownloadsSection({required this.preferences, super.key});

  final Preferences preferences;

  /// Gallery folder downloads are saved to.
  static String get destination => 'Pictures/${Product.name}';

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SectionHeader(title: l10n.settingsSectionDownloads),
        SettingsChoiceGroup<DuplicatePolicy>(
          label: l10n.settingsDuplicateLabel,
          selected: preferences.duplicatePolicy,
          options: [
            (DuplicatePolicy.skip, l10n.settingsDuplicateSkip),
            (DuplicatePolicy.keepBoth, l10n.settingsDuplicateKeepBoth),
          ],
          onChanged: (value) => savePreference(
            context,
            ref,
            (p) => p.copyWith(duplicatePolicy: value),
          ),
        ),
        MorphListItem(
          headline: l10n.settingsDestinationLabel,
          supportingText: destination,
          leading: Icon(AppIcons.folder.regular),
        ),
      ],
    );
  }
}
