import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/navigation/router.dart';
import 'package:app/features/explore/domain/explore_query.dart';
import 'package:app/features/explore/presentation/widgets/explore_header.dart';
import 'package:app/features/explore/presentation/widgets/explore_loading_grid.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/feed/presentation/state/feed_state.dart';
import 'package:app/features/preferences/presentation/state/preferences_state.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/shared/widgets/state_message.dart';
import 'package:app/shared/widgets/snack_bar.dart';
import 'package:app/shared/widgets/wallpaper/wallpaper.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Start destination: the active provider's feed with a search surface and quick filters.
///
/// Lives inside the shell's Scaffold (the menu button opens its drawer) and keeps its scroll
/// position across tab switches and returns from the detail screen.
class ExploreScreen extends ConsumerStatefulWidget {
  const ExploreScreen({super.key});

  @override
  ConsumerState<ExploreScreen> createState() => _ExploreScreenState();
}

class _ExploreScreenState extends ConsumerState<ExploreScreen> {
  final _scroll = ScrollController();
  final _searchText = TextEditingController();
  String? _openedFor;

  @override
  void initState() {
    super.initState();
    _scroll.addListener(_loadMoreIfNeeded);
  }

  @override
  void dispose() {
    _scroll
      ..removeListener(_loadMoreIfNeeded)
      ..dispose();
    _searchText.dispose();
    super.dispose();
  }

  FeedKey _key(String providerId) =>
      (providerId: providerId, context: 'explore');

  void _loadMoreIfNeeded() {
    if (!_scroll.hasClients) return;
    final providerId = ref.read(activeProviderIdProvider);
    final state = ref.read(feedProvider(_key(providerId)));
    if (!state.canLoadMore || state.items.isEmpty) return;
    final position = _scroll.position;
    if (position.extentAfter < position.viewportDimension * 1.5) {
      ref.read(feedProvider(_key(providerId)).notifier).loadMore();
    }
  }

  Future<void> _guard(Future<void> Function() action) async {
    try {
      await action();
    } catch (e) {
      if (!mounted || isCancelled(e)) return;
      showAppSnackBar(context, errorText(AppLocalizations.of(context), e));
    }
  }

  void _apply(FeedKey key, SearchQuery query) {
    if (query == ref.read(feedProvider(key)).query) return;
    if (_scroll.hasClients) _scroll.jumpTo(0);
    _guard(() => ref.read(feedProvider(key).notifier).open(query));
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final provider = ref.watch(activeProviderProvider);
    final catalog = ref.watch(providerCatalogProvider);

    if (provider == null) {
      return SafeArea(
        bottom: false,
        child: catalog.hasError
            ? StateMessage(
                title: l10n.exploreErrorTitle,
                body: errorText(l10n, catalog.error!),
                kind: StateMessageKind.error,
                actionLabel: l10n.actionRetry,
                onAction: () => ref.invalidate(providerCatalogProvider),
              )
            : const ExploreLoadingGrid(),
      );
    }

    final caps = provider.descriptor.capabilities;
    final name = provider.descriptor.displayName;
    final key = _key(provider.descriptor.id);
    if (_openedFor != key.providerId) {
      _openedFor = key.providerId;
      Future.microtask(() {
        if (!mounted) return;
        _searchText.text = ref.read(feedProvider(key)).query.text;
        _guard(ref.read(feedProvider(key).notifier).ensureOpen);
      });
    }

    final feed = ref.watch(feedProvider(key));
    ref.listen(feedProvider(key), (previous, next) {
      if (previous?.query.text != next.query.text) {
        _searchText.text = next.query.text;
      }
      WidgetsBinding.instance.addPostFrameCallback((_) => _loadMoreIfNeeded());
    });
    final density =
        ref.watch(preferencesProvider).value?.density ??
        GridDensity.comfortable;
    final notifier = ref.read(feedProvider(key).notifier);

    return SafeArea(
      bottom: false,
      child: MorphRefreshIndicator(
        onRefresh: () => _guard(notifier.refresh),
        child: CustomScrollView(
          key: PageStorageKey<String>('explore-${key.providerId}'),
          controller: _scroll,
          physics: const AlwaysScrollableScrollPhysics(),
          slivers: [
            SliverFloatingHeader(
              child: ExploreHeader(
                title: name,
                searchText: _searchText,
                query: feed.query,
                capabilities: caps,
                onRefresh: () => _guard(notifier.refresh),
                onClear: () => _apply(key, feed.query.edit(text: '')),
                onChanged: (q) => _apply(key, q),
              ),
            ),
            ..._body(context, key, feed, caps, density),
            SliverPadding(
              padding: EdgeInsets.only(
                bottom: MediaQuery.paddingOf(context).bottom,
              ),
            ),
          ],
        ),
      ),
    );
  }

  List<Widget> _body(
    BuildContext context,
    FeedKey key,
    FeedState feed,
    Capabilities caps,
    GridDensity density,
  ) {
    final l10n = AppLocalizations.of(context);
    final notifier = ref.read(feedProvider(key).notifier);
    if (feed.hasInitialError) {
      final kind = errorKindOf(feed.error!);
      return [
        SliverFillRemaining(
          hasScrollBody: false,
          child: StateMessage(
            title: switch (kind) {
              ErrorKind.offline => l10n.exploreOfflineTitle,
              ErrorKind.rateLimited => l10n.exploreRateLimitedTitle,
              _ => l10n.exploreErrorTitle,
            },
            body: errorText(l10n, feed.error!),
            kind: switch (kind) {
              ErrorKind.offline => StateMessageKind.offline,
              ErrorKind.rateLimited => StateMessageKind.rateLimited,
              _ => StateMessageKind.error,
            },
            actionLabel: l10n.actionRetry,
            onAction: () => _guard(notifier.retry),
          ),
        ),
      ];
    }
    if (!feed.initialised) {
      return [const SliverToBoxAdapter(child: ExploreLoadingGrid())];
    }
    if (feed.isEmptyResult) {
      return [
        SliverFillRemaining(
          hasScrollBody: false,
          child: StateMessage(
            title: l10n.exploreEmptyTitle,
            body: l10n.exploreEmptyBody,
            actionLabel: l10n.exploreEmptyAction,
            onAction: () {
              final reset = defaultQuery(caps);
              // Already at the defaults: load again instead of doing nothing.
              reset == feed.query
                  ? _guard(notifier.refresh)
                  : _apply(key, reset);
            },
          ),
        ),
      ];
    }
    return [
      SliverWallpaperGrid(
        items: feed.items,
        density: density,
        onOpen: (summary) => context.push(Routes.wallpaper, extra: summary),
      ),
      SliverToBoxAdapter(
        child: FeedFooter(
          state: feed,
          onRetry: () => _guard(notifier.retry),
          onContinue: () =>
              _guard(() => notifier.loadMore(continueRefinement: true)),
        ),
      ),
    ];
  }
}
