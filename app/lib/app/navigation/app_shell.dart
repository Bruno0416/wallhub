import 'package:flutter/widgets.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show Scaffold;
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/features/providers/presentation/widgets/provider_drawer.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';

/// Frame of the three main destinations: the provider drawer and the bottom navigation bar.
///
/// Every branch keeps its own state (the router uses an indexed stack), so scroll positions
/// survive tab switches. Back from Library or Colours returns to Explore before leaving the app.
class AppShell extends StatelessWidget {
  const AppShell({required this.navigationShell, super.key});

  final StatefulNavigationShell navigationShell;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final index = navigationShell.currentIndex;
    final destinations = <(AppIcon, String)>[
      (AppIcons.explore, l10n.navExplore),
      (AppIcons.library, l10n.navLibrary),
      (AppIcons.colors, l10n.navColors),
    ];
    return PopScope(
      canPop: index == 0,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) navigationShell.goBranch(0);
      },
      child: Scaffold(
        drawer: const ProviderDrawer(),
        body: navigationShell,
        bottomNavigationBar: MorphNavigationBar.expressive(
          selectedIndex: index,
          onDestinationSelected: (i) =>
              navigationShell.goBranch(i, initialLocation: i == index),
          destinations: [
            for (final (icon, label) in destinations)
              MorphNavigationBarDestination(
                icon: icon.regular,
                selectedIcon: icon.filled,
                label: label,
              ),
          ],
        ),
      ),
    );
  }
}
