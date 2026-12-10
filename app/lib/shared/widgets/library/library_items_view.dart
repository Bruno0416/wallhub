import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/shared/state/library_list_state.dart';
import 'package:app/features/preferences/presentation/state/preferences_state.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/skeleton.dart';
import 'package:app/shared/widgets/state_message.dart';
import 'package:app/shared/widgets/wallpaper/wallpaper.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// Builds one library tile; [radius] comes from the grid density.
typedef LibraryTileBuilder = Widget Function(
  BuildContext context,
  LibraryItem item,
  double radius,
);

/// Paged grid of library items with pull to refresh, load-more near the end, skeleton while the
/// first page loads, and empty and error states. Shared by Favourites and the collection screen.
class LibraryItemsView extends ConsumerStatefulWidget {
  const LibraryItemsView({
    required this.list,
    required this.itemBuilder,
    required this.onLoadMore,
    required this.onRefresh,
    required this.onRetry,
    required this.empty,
    required this.errorTitle,
    this.header,
    this.storageKey,
    super.key,
  });

  final LibraryList list;
  final LibraryTileBuilder itemBuilder;
  final Future<void> Function() onLoadMore;
  final Future<void> Function() onRefresh;
  final Future<void> Function() onRetry;

  /// Shown when the list loaded and is empty.
  final Widget empty;
  final String errorTitle;

  /// Optional first sliver content (for example the sort chips).
  final Widget? header;
  final String? storageKey;

  @override
  ConsumerState<LibraryItemsView> createState() => _LibraryItemsViewState();
}

class _LibraryItemsViewState extends ConsumerState<LibraryItemsView> {
  final _scroll = ScrollController();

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
    super.dispose();
  }

  void _loadMoreIfNeeded() {
    if (!_scroll.hasClients || !widget.list.canLoadMore) return;
    final position = _scroll.position;
    if (position.extentAfter < position.viewportDimension * 1.5) {
      widget.onLoadMore();
    }
  }

  @override
  void didUpdateWidget(LibraryItemsView oldWidget) {
    super.didUpdateWidget(oldWidget);
    // A short first page may not fill the viewport; ask for the next one.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _loadMoreIfNeeded();
    });
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final list = widget.list;
    final density =
        ref.watch(preferencesProvider).value?.density ??
        GridDensity.comfortable;
    return MorphRefreshIndicator(
      onRefresh: widget.onRefresh,
      child: CustomScrollView(
        key: widget.storageKey == null
            ? null
            : PageStorageKey<String>(widget.storageKey!),
        controller: _scroll,
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          if (widget.header != null) SliverToBoxAdapter(child: widget.header),
          if (!list.initialised)
            SliverToBoxAdapter(
              child: Padding(
                padding: const EdgeInsets.symmetric(
                  horizontal: SpacingTokens.screenMarginCompact,
                ),
                child: SkeletonGrid(
                  columns: WallpaperGridMetrics.of(density, 400).columns,
                  semanticLabel: l10n.feedLoading,
                ),
              ),
            )
          else if (list.hasInitialError)
            SliverFillRemaining(
              hasScrollBody: false,
              child: StateMessage(
                title: widget.errorTitle,
                body: errorText(l10n, list.error!),
                kind: errorKindOf(list.error!) == ErrorKind.offline
                    ? StateMessageKind.offline
                    : StateMessageKind.error,
                actionLabel: l10n.actionRetry,
                onAction: widget.onRetry,
              ),
            )
          else if (list.isEmpty)
            SliverFillRemaining(hasScrollBody: false, child: widget.empty)
          else ...[
            _grid(density),
            SliverToBoxAdapter(child: _footer(l10n)),
          ],
          SliverPadding(
            padding: EdgeInsets.only(
              bottom: MediaQuery.paddingOf(context).bottom,
            ),
          ),
        ],
      ),
    );
  }

  Widget _grid(GridDensity density) {
    final items = widget.list.items;
    return SliverPadding(
      padding: const EdgeInsets.symmetric(
        horizontal: SpacingTokens.screenMarginCompact,
      ),
      sliver: SliverLayoutBuilder(
        builder: (context, constraints) {
          final metrics = WallpaperGridMetrics.of(
            density,
            constraints.crossAxisExtent,
          );
          return SliverGrid(
            gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
              crossAxisCount: metrics.columns,
              mainAxisSpacing: metrics.gutter,
              crossAxisSpacing: metrics.gutter,
              childAspectRatio: metrics.aspectRatio,
            ),
            delegate: SliverChildBuilderDelegate((context, index) {
              final item = items[index];
              return RepaintBoundary(
                key: ValueKey(item.summary.key),
                child: widget.itemBuilder(context, item, metrics.radius),
              );
            }, childCount: items.length),
          );
        },
      ),
    );
  }

  Widget _footer(AppLocalizations l10n) {
    final list = widget.list;
    final theme = MorphTheme.of(context);
    Widget? content;
    if (list.load == LibraryListLoad.loading) {
      content = Semantics(
        label: l10n.libraryLoadingMore,
        child: const MorphLoadingIndicator(),
      );
    } else if (list.load == LibraryListLoad.error) {
      content = Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(
            errorText(l10n, list.error ?? const Object()),
            textAlign: TextAlign.center,
            style: theme.typeScale.bodyMedium.copyWith(
              color: theme.colorScheme.onSurfaceVariant,
            ),
          ),
          const SizedBox(height: SpacingTokens.space12),
          MorphButton(
            style: MorphButtonStyle.tonal,
            onPressed: widget.onRetry,
            label: Text(l10n.actionRetry),
          ),
        ],
      );
    }
    return Padding(
      padding: const EdgeInsets.symmetric(
        horizontal: SpacingTokens.screenMarginCompact,
        vertical: SpacingTokens.space24,
      ),
      child: Center(child: content ?? const SizedBox.shrink()),
    );
  }
}
