import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/features/providers/presentation/widgets/api_key_section.dart';
import 'package:app/features/providers/presentation/widgets/content_ratings_section.dart';
import 'package:app/shared/widgets/open_link.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/state_message.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show Scaffold;
import 'package:morph_expressive/morph_expressive.dart';

/// Settings of one provider: website, API key and the content types it may serve.
class ProviderSettingsScreen extends ConsumerWidget {
  const ProviderSettingsScreen({required this.providerId, super.key});

  final String providerId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final catalog = ref.watch(providerCatalogProvider);
    ProviderInfo? provider;
    for (final p in catalog.value ?? const <ProviderInfo>[]) {
      if (p.descriptor.id == providerId) provider = p;
    }
    return Scaffold(
      appBar: MorphAppBar.top(
        titleText: provider?.descriptor.displayName ?? '',
        leading: MorphIconButton.standard(
          icon: Icon(AppIcons.back.regular),
          tooltip: l10n.actionBack,
          onPressed: () => context.canPop() ? context.pop() : null,
        ),
      ),
      body: provider != null
          ? _Body(provider: provider)
          : catalog.hasError
          ? StateMessage(
              title: l10n.providerScreenLoadError,
              body: errorText(l10n, catalog.error!),
              kind: StateMessageKind.error,
              actionLabel: l10n.actionRetry,
              onAction: () => ref.invalidate(providerCatalogProvider),
            )
          : catalog.hasValue
          ? StateMessage(title: l10n.providerScreenNotFound)
          : const Center(child: MorphLoadingIndicator()),
    );
  }
}

class _Body extends StatelessWidget {
  const _Body({required this.provider});

  final ProviderInfo provider;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final descriptor = provider.descriptor;
    return ListView(
      padding: EdgeInsets.only(
        bottom: MediaQuery.paddingOf(context).bottom + SpacingTokens.space24,
      ),
      children: [
        MorphListItem(
          headline: l10n.providerScreenWebsite(descriptor.displayName),
          supportingText: Uri.tryParse(descriptor.websiteUrl)?.host,
          leading: Icon(AppIcons.provider.regular),
          trailing: Icon(AppIcons.openExternal.regular),
          onTap: () => openLink(context, descriptor.websiteUrl),
        ),
        if (descriptor.auth != AuthMode.none) ApiKeySection(provider: provider),
        ContentRatingsSection(provider: provider),
      ],
    );
  }
}
