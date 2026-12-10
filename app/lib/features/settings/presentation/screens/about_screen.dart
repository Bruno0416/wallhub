import 'package:app/app/bootstrap/dependencies.dart' show packageInfoProvider;
import 'package:app/app/config/product.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/features/settings/presentation/state/font_licence.dart';
import 'package:app/shared/widgets/open_link.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show Scaffold, showLicensePage;
import 'package:morph_expressive/morph_expressive.dart';

/// Where the bundled typeface comes from.
const fontSourceUrl = 'https://github.com/tokotype/PlusJakartaSans';

/// Product name and version, provider credits, typeface credit and the licences page.
class AboutScreen extends ConsumerWidget {
  const AboutScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final theme = MorphTheme.of(context);
    final info = ref.watch(packageInfoProvider);
    final version = info.value?.version;
    final providers = ref.watch(providerCatalogProvider).value ?? const [];
    return Scaffold(
      appBar: MorphAppBar.top(
        titleText: l10n.aboutTitle,
        leading: MorphIconButton.standard(
          icon: Icon(AppIcons.back.regular),
          tooltip: l10n.actionBack,
          onPressed: () => context.canPop() ? context.pop() : null,
        ),
      ),
      body: ListView(
        padding: EdgeInsets.only(
          bottom: MediaQuery.paddingOf(context).bottom + SpacingTokens.space24,
        ),
        children: [
          Padding(
            padding: const EdgeInsets.all(SpacingTokens.screenMarginCompact),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Semantics(
                  header: true,
                  child: Text(
                    Product.name,
                    style: theme.typeScale.headlineMedium.copyWith(
                      color: theme.colorScheme.onSurface,
                    ),
                  ),
                ),
                const SizedBox(height: SpacingTokens.space4),
                Text(
                  version != null
                      ? l10n.aboutVersion(version)
                      : (info.hasError ? l10n.aboutVersionUnavailable : ''),
                  style: theme.typeScale.bodyMedium.copyWith(
                    color: theme.colorScheme.onSurfaceVariant,
                  ),
                ),
                const SizedBox(height: SpacingTokens.space12),
                Text(
                  l10n.aboutTagline,
                  style: theme.typeScale.bodyLarge.copyWith(
                    color: theme.colorScheme.onSurface,
                  ),
                ),
              ],
            ),
          ),
          SectionHeader(title: l10n.aboutSectionProviders),
          for (final provider in providers)
            MorphListItem(
              headline: l10n.aboutProviderVisit(
                provider.descriptor.displayName,
              ),
              supportingText: l10n.aboutProviderCredit(
                provider.descriptor.displayName,
              ),
              leading: Icon(AppIcons.provider.regular),
              trailing: Icon(AppIcons.openExternal.regular),
              onTap: () => openLink(context, provider.descriptor.websiteUrl),
            ),
          SectionHeader(title: l10n.aboutSectionLegal),
          MorphListItem(
            headline: l10n.aboutLicences,
            leading: Icon(AppIcons.info.regular),
            trailing: Icon(AppIcons.chevronRight.regular),
            onTap: () {
              registerFontLicence();
              showLicensePage(
                context: context,
                applicationName: Product.name,
                applicationVersion: version,
              );
            },
          ),
          MorphListItem(
            headline: l10n.aboutFontSource,
            supportingText: l10n.aboutFontCredit,
            leading: Icon(AppIcons.language.regular),
            trailing: Icon(AppIcons.openExternal.regular),
            onTap: () => openLink(context, fontSourceUrl),
          ),
        ],
      ),
    );
  }
}
