import 'package:flutter/widgets.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show Scaffold, ScaffoldState;
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/features/providers/presentation/widgets/provider_drawer.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';

/// Frame of the three main destinations: the provider drawer and the bottom navigation bar.
///
/// Every branch keeps its own state (the router uses an indexed stack), so scroll positions
/// survive tab switches. Back closes an open drawer first, then returns from Library or Colours to
/// Explore, and only then leaves the app. The drawer state is tracked here because with predictive
/// back the system decides from [PopScope.canPop] alone whether back leaves the app.
class AppShell extends StatefulWidget {
  const AppShell({required this.navigationShell, super.key});

  final StatefulNavigationShell navigationShell;

  @override
  State<AppShell> createState() => _AppShellState();
}

class _AppShellState extends State<AppShell> {
  final _scaffold = GlobalKey<ScaffoldState>();
  bool _drawerOpen = false;

  @override
  Widget build(BuildContext context) {
    final navigationShell = widget.navigationShell;
    final l10n = AppLocalizations.of(context);
    final index = navigationShell.currentIndex;
    final destinations = <(AppIcon, String)>[
      (AppIcons.explore, l10n.navExplore),
      (AppIcons.library, l10n.navLibrary),
      (AppIcons.colors, l10n.navColors),
    ];
    return PopScope(
      canPop: index == 0 && !_drawerOpen,
      onPopInvokedWithResult: (didPop, _) {
        if (didPop) return;
        if (_drawerOpen) {
          _scaffold.currentState?.closeDrawer();
        } else {
          navigationShell.goBranch(0);
        }
      },
      child: Scaffold(
        key: _scaffold,
        drawer: const ProviderDrawer(),
        onDrawerChanged: (open) => setState(() => _drawerOpen = open),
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
