import 'package:app/app/navigation/router.dart';
import 'package:app/features/collections/presentation/widgets/collections_tab.dart';
import 'package:app/features/downloads/presentation/widgets/downloads_tab.dart';
import 'package:app/features/library/presentation/widgets/favorites_tab.dart';
import 'package:app/features/library/presentation/widgets/library_header.dart';
import 'package:flutter/widgets.dart';
import 'package:go_router/go_router.dart';

/// Library destination: Favourites, Collections and Downloads behind one switch.
///
/// A tab is built the first time it is shown and then kept alive, so each keeps its scroll
/// position and loaded pages. [initialTab] deep-links a tab (the drawer opens
/// `/library?tab=downloads`); a new value while the screen is open switches to it.
class LibraryScreen extends StatefulWidget {
  const LibraryScreen({this.initialTab, super.key});

  final LibraryTab? initialTab;

  @override
  State<LibraryScreen> createState() => _LibraryScreenState();
}

class _LibraryScreenState extends State<LibraryScreen> {
  late LibraryTab _tab = widget.initialTab ?? LibraryTab.favorites;
  late final Set<LibraryTab> _visited = {_tab};

  @override
  void didUpdateWidget(LibraryScreen oldWidget) {
    super.didUpdateWidget(oldWidget);
    final next = widget.initialTab;
    if (next != null && next != oldWidget.initialTab) _select(next);
  }

  void _select(LibraryTab tab) => setState(() {
    _tab = tab;
    _visited.add(tab);
  });

  @override
  Widget build(BuildContext context) {
    return SafeArea(
      bottom: false,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          LibraryHeader(
            tab: _tab,
            onTabChanged: _select,
            onOpenSettings: () => context.push(Routes.settings),
          ),
          Expanded(
            child: IndexedStack(
              index: LibraryTab.values.indexOf(_tab),
              children: [
                for (final tab in LibraryTab.values)
                  _visited.contains(tab)
                      ? switch (tab) {
                          LibraryTab.favorites => const FavoritesTab(),
                          LibraryTab.collections => const CollectionsTab(),
                          LibraryTab.downloads => const DownloadsTab(),
                        }
                      : const SizedBox.shrink(),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
