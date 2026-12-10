import 'package:app/app/navigation/app_shell.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/collections/presentation/screens/collection_screen.dart';
import 'package:app/features/colors/presentation/screens/color_picker_screen.dart';
import 'package:app/features/colors/presentation/screens/colors_screen.dart';
import 'package:app/features/explore/presentation/screens/explore_screen.dart';
import 'package:app/features/library/presentation/screens/library_screen.dart';
import 'package:app/features/providers/presentation/screens/provider_settings_screen.dart';
import 'package:app/features/search/presentation/screens/search_screen.dart';
import 'package:app/features/settings/presentation/screens/about_screen.dart';
import 'package:app/features/settings/presentation/screens/settings_screen.dart';
import 'package:app/features/wallpaper_details/presentation/screens/wallpaper_details_screen.dart';
import 'package:flutter/widgets.dart';
import 'package:go_router/go_router.dart';

/// Route paths. Typed constants; screens never hard-code strings.
abstract final class Routes {
  static const explore = '/explore';
  static const library = '/library';
  static const colors = '/colors';
  static const search = '/search';
  static const wallpaper = '/wallpaper';
  static const colorPicker = '/color-picker';
  static const settings = '/settings';
  static const about = '/settings/about';

  static String collection(int id) => '/library/collection/$id';
  static String providerSettings(String providerId) =>
      '/settings/provider/$providerId';
  static String libraryTab(LibraryTab tab) => '$library?tab=${tab.name}';
}

/// Sections of the Library destination (also reachable from the drawer).
enum LibraryTab { favorites, collections, downloads }

final rootNavigatorKey = GlobalKey<NavigatorState>(debugLabel: 'root');

GoRouter buildRouter() => GoRouter(
  navigatorKey: rootNavigatorKey,
  initialLocation: Routes.explore,
  routes: [
    StatefulShellRoute.indexedStack(
      builder: (context, state, shell) => AppShell(navigationShell: shell),
      branches: [
        StatefulShellBranch(
          routes: [
            GoRoute(
              path: Routes.explore,
              builder: (context, state) => const ExploreScreen(),
            ),
          ],
        ),
        StatefulShellBranch(
          routes: [
            GoRoute(
              path: Routes.library,
              builder: (context, state) => LibraryScreen(
                initialTab: LibraryTab.values
                    .asNameMap()[state.uri.queryParameters['tab']],
              ),
              routes: [
                GoRoute(
                  path: 'collection/:id',
                  parentNavigatorKey: rootNavigatorKey,
                  builder: (context, state) => CollectionScreen(
                    collectionId: int.parse(state.pathParameters['id']!),
                  ),
                ),
              ],
            ),
          ],
        ),
        StatefulShellBranch(
          routes: [
            GoRoute(
              path: Routes.colors,
              builder: (context, state) => const ColorsScreen(),
            ),
          ],
        ),
      ],
    ),
    GoRoute(
      path: Routes.search,
      parentNavigatorKey: rootNavigatorKey,
      builder: (context, state) => const SearchScreen(),
    ),
    GoRoute(
      path: Routes.wallpaper,
      parentNavigatorKey: rootNavigatorKey,
      builder: (context, state) =>
          WallpaperDetailsScreen(summary: state.extra! as WallpaperSummary),
    ),
    GoRoute(
      path: Routes.colorPicker,
      parentNavigatorKey: rootNavigatorKey,
      builder: (context, state) =>
          ColorPickerScreen(initialColor: state.extra as int?),
    ),
    GoRoute(
      path: Routes.settings,
      parentNavigatorKey: rootNavigatorKey,
      builder: (context, state) => const SettingsScreen(),
      routes: [
        GoRoute(
          path: 'about',
          builder: (context, state) => const AboutScreen(),
        ),
        GoRoute(
          path: 'provider/:id',
          builder: (context, state) =>
              ProviderSettingsScreen(providerId: state.pathParameters['id']!),
        ),
      ],
    ),
  ],
);
