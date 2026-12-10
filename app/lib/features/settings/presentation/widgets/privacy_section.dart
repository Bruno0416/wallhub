import 'package:app/app/config/product.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/features/settings/presentation/widgets/settings_actions.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// Short privacy facts, with a link to clear the search history.
class PrivacySection extends ConsumerWidget {
  const PrivacySection({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final theme = MorphTheme.of(context);
    final facts = [
      l10n.settingsPrivacyNoAccount(Product.name),
      l10n.settingsPrivacyNoTracking,
      l10n.settingsPrivacyKeyStored,
    ];
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SectionHeader(title: l10n.settingsSectionPrivacy),
        for (final fact in facts)
          Padding(
            padding: const EdgeInsets.symmetric(
              horizontal: SpacingTokens.screenMarginCompact,
              vertical: SpacingTokens.space8,
            ),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                ExcludeSemantics(
                  child: Icon(
                    AppIcons.check.regular,
                    size: IconSizeTokens.small,
                    color: theme.colorScheme.primary,
                  ),
                ),
                const SizedBox(width: SpacingTokens.space12),
                Expanded(
                  child: Text(
                    fact,
                    style: theme.typeScale.bodyMedium.copyWith(
                      color: theme.colorScheme.onSurface,
                    ),
                  ),
                ),
              ],
            ),
          ),
        MorphListItem(
          headline: l10n.settingsClearHistory,
          leading: Icon(AppIcons.history.regular),
          onTap: () => confirmAndClearHistory(context, ref),
        ),
      ],
    );
  }
}
