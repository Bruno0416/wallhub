import 'package:app/app/navigation/router.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:app/shared/widgets/skeleton.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// One row per provider with its API key status; each opens the provider's settings.
class ProvidersSection extends ConsumerWidget {
  const ProvidersSection({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final catalog = ref.watch(providerCatalogProvider);
    final providers = catalog.value ?? const <ProviderInfo>[];
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SectionHeader(title: l10n.settingsSectionProviders),
        if (catalog.hasError && !catalog.hasValue)
          MorphListItem(
            headline: l10n.settingsProvidersLoadError,
            leading: Icon(AppIcons.error.regular),
            trailing: Icon(AppIcons.refresh.regular),
            onTap: () => ref.invalidate(providerCatalogProvider),
          )
        else if (!catalog.hasValue)
          const Padding(
            padding: EdgeInsets.all(16),
            child: SkeletonBox(height: 56),
          )
        else
          for (final provider in providers)
            MorphListItem(
              headline: provider.descriptor.displayName,
              supportingText: provider.hasCredential
                  ? l10n.settingsProviderKeyAdded
                  : l10n.settingsProviderNoKey,
              leading: Icon(AppIcons.provider.regular),
              trailing: Icon(AppIcons.chevronRight.regular),
              onTap: () =>
                  context.push(Routes.providerSettings(provider.descriptor.id)),
            ),
      ],
    );
  }
}
