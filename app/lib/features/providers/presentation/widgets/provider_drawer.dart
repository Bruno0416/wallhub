import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show Drawer, Scaffold;
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/config/product.dart';
import 'package:app/app/navigation/router.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:app/shared/widgets/skeleton.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Navigation drawer: providers (the single active one is selected), the local library shortcuts
/// and the app pages. Closes itself before navigating.
class ProviderDrawer extends ConsumerWidget {
  const ProviderDrawer({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final theme = MorphTheme.of(context);
    final colors = theme.colorScheme;
    final catalog = ref.watch(providerCatalogProvider);
    final activeId = ref.watch(activeProviderIdProvider);

    void go(String location) {
      Scaffold.maybeOf(context)?.closeDrawer();
      context.go(location);
    }

    void push(String location) {
      Scaffold.maybeOf(context)?.closeDrawer();
      context.push(location);
    }

    return Drawer(
      backgroundColor: colors.surfaceContainerLow,
      child: SafeArea(
        child: ListView(
          padding: const EdgeInsets.symmetric(
            horizontal: SpacingTokens.space12,
            vertical: SpacingTokens.space8,
          ),
          children: [
            Padding(
              padding: const EdgeInsetsDirectional.fromSTEB(
                SpacingTokens.space16,
                SpacingTokens.space16,
                SpacingTokens.space16,
                SpacingTokens.space8,
              ),
              child: Text(
                Product.name,
                style: theme.typeScale.titleLarge.copyWith(
                  color: colors.onSurface,
                ),
              ),
            ),
            _Section(title: l10n.drawerSectionProviders),
            ...catalog.when(
              data: (providers) => [
                for (final p in providers)
                  _ProviderRow(
                    info: p,
                    selected: p.descriptor.id == activeId,
                    onSelect: () {
                      ref
                          .read(activeProviderIdProvider.notifier)
                          .select(p.descriptor.id);
                      go(Routes.explore);
                    },
                    onSettings: () =>
                        push(Routes.providerSettings(p.descriptor.id)),
                  ),
              ],
              loading: () => [
                const Padding(
                  padding: EdgeInsets.symmetric(
                    horizontal: SpacingTokens.space16,
                    vertical: SpacingTokens.space8,
                  ),
                  child: SkeletonBox(height: 56),
                ),
              ],
              error: (_, _) => [
                _Row(
                  icon: AppIcons.warning,
                  label: l10n.providerLoadFailed,
                  trailing: MorphIconButton.standard(
                    icon: Icon(AppIcons.refresh.regular),
                    tooltip: l10n.actionRetry,
                    onPressed: () => ref.invalidate(providerCatalogProvider),
                  ),
                ),
              ],
            ),
            _Section(title: l10n.drawerSectionLibrary),
            _Row(
              icon: AppIcons.favorite,
              label: l10n.drawerFavourites,
              onTap: () => go(Routes.libraryTab(LibraryTab.favorites)),
            ),
            _Row(
              icon: AppIcons.folder,
              label: l10n.drawerCollections,
              onTap: () => go(Routes.libraryTab(LibraryTab.collections)),
            ),
            _Row(
              icon: AppIcons.download,
              label: l10n.drawerDownloads,
              onTap: () => go(Routes.libraryTab(LibraryTab.downloads)),
            ),
            _Section(title: l10n.drawerSectionApp),
            _Row(
              icon: AppIcons.settings,
              label: l10n.drawerSettings,
              onTap: () => push(Routes.settings),
            ),
            _Row(
              icon: AppIcons.info,
              label: l10n.drawerAbout,
              onTap: () => push(Routes.about),
            ),
          ],
        ),
      ),
    );
  }
}

class _Section extends StatelessWidget {
  const _Section({required this.title});

  final String title;

  @override
  Widget build(BuildContext context) => SectionHeader(
    title: title,
    padding: const EdgeInsetsDirectional.fromSTEB(
      SpacingTokens.space16,
      SpacingTokens.space24,
      SpacingTokens.space16,
      SpacingTokens.space8,
    ),
  );
}

class _Row extends StatelessWidget {
  const _Row({
    required this.icon,
    required this.label,
    this.onTap,
    this.trailing,
  });

  final AppIcon icon;
  final String label;
  final VoidCallback? onTap;
  final Widget? trailing;

  @override
  Widget build(BuildContext context) => MorphListItem(
    headline: label,
    leading: Icon(icon.regular),
    trailing: trailing,
    onTap: onTap,
  );
}

class _ProviderRow extends StatelessWidget {
  const _ProviderRow({
    required this.info,
    required this.selected,
    required this.onSelect,
    required this.onSettings,
  });

  final ProviderInfo info;
  final bool selected;
  final VoidCallback onSelect;
  final VoidCallback onSettings;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final name = info.descriptor.displayName;
    return MorphListItem(
      headline: name,
      supportingText: info.hasCredential
          ? l10n.providerStatusKeyAdded
          : l10n.providerStatusReady,
      leading: Icon(AppIcons.provider.resolve(selected: selected)),
      selected: selected,
      onTap: onSelect,
      trailing: MorphIconButton.standard(
        icon: Icon(AppIcons.settings.regular),
        tooltip: l10n.providerSettingsTooltip(name),
        onPressed: onSettings,
      ),
    );
  }
}
