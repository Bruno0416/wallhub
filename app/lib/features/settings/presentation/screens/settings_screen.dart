import 'package:app/app/theme/theme.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/preferences/presentation/state/preferences_state.dart';
import 'package:app/features/settings/presentation/widgets/about_row.dart';
import 'package:app/features/settings/presentation/widgets/appearance_section.dart';
import 'package:app/features/settings/presentation/widgets/downloads_section.dart';
import 'package:app/features/settings/presentation/widgets/privacy_section.dart';
import 'package:app/features/settings/presentation/widgets/providers_section.dart';
import 'package:app/features/settings/presentation/widgets/search_section.dart';
import 'package:app/features/settings/presentation/widgets/storage_section.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/state_message.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show Scaffold;
import 'package:morph_expressive/morph_expressive.dart';

/// App settings in sections; every change applies and persists immediately.
class SettingsScreen extends ConsumerWidget {
  const SettingsScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final preferences = ref.watch(preferencesProvider);
    final value = preferences.value;
    return Scaffold(
      appBar: MorphAppBar.top(
        titleText: l10n.settingsTitle,
        leading: MorphIconButton.standard(
          icon: Icon(AppIcons.back.regular),
          tooltip: l10n.actionBack,
          onPressed: () => context.canPop() ? context.pop() : null,
        ),
      ),
      body: value == null
          ? (preferences.hasError
                ? StateMessage(
                    title: l10n.errorUnexpected,
                    body: errorText(l10n, preferences.error!),
                    kind: StateMessageKind.error,
                    actionLabel: l10n.actionRetry,
                    onAction: () => ref.invalidate(preferencesProvider),
                  )
                : const Center(child: MorphLoadingIndicator()))
          : ListView(
              padding: EdgeInsets.only(
                bottom:
                    MediaQuery.paddingOf(context).bottom +
                    SpacingTokens.space24,
              ),
              children: [
                AppearanceSection(preferences: value),
                const ProvidersSection(),
                SearchSection(preferences: value),
                DownloadsSection(preferences: value),
                const StorageSection(),
                const PrivacySection(),
                const AboutRow(),
              ],
            ),
    );
  }
}
