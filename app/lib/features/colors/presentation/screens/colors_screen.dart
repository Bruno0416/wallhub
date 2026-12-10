import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show Scaffold;
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/navigation/router.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/features/colors/domain/color_format.dart';
import 'package:app/features/colors/presentation/state/color_matcher_provider.dart';
import 'package:app/features/colors/presentation/state/colors_state.dart';
import 'package:app/features/colors/presentation/widgets/color_selector.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/feed/presentation/state/feed_state.dart';
import 'package:app/features/preferences/presentation/state/preferences_state.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:app/shared/widgets/skeleton.dart';
import 'package:app/shared/widgets/state_message.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/wallpaper/wallpaper.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Distance from the end of the scroll extent at which the next page is requested.
const double _loadMoreThreshold = 800;

/// Colors destination: pick a color of the provider palette (or map a custom HEX to its nearest
/// palette color) and browse matching wallpapers in an independent feed (`colors` context).
class ColorsScreen extends ConsumerStatefulWidget {
  const ColorsScreen({super.key});

  @override
  ConsumerState<ColorsScreen> createState() => _ColorsScreenState();
}

class _ColorsScreenState extends ConsumerState<ColorsScreen> {
  final ScrollController _scroll = ScrollController();

  @override
  void initState() {
    super.initState();
    _scroll.addListener(_onScroll);
  }

  @override
  void dispose() {
    _scroll
      ..removeListener(_onScroll)
      ..dispose();
    super.dispose();
  }

  FeedKey? get _key {
    final id = ref.read(activeProviderIdProvider);
    return (providerId: id, context: colorsContext);
  }

  void _onScroll() {
    final key = _key;
    if (key == null || !_scroll.hasClients) return;
    if (ref.read(colorsSelectionProvider(key.providerId)) == null) return;
    final feed = ref.read(feedProvider(key));
    if (feed.canLoadMore && _scroll.position.extentAfter < _loadMoreThreshold) {
      ref.read(feedProvider(key).notifier).loadMore();
    }
  }

  void _showInfo(String providerName) {
    final l10n = AppLocalizations.of(context);
    MorphDialog.show<void>(
      context,
      dialog: MorphDialog(
        title: l10n.colorsInfoTitle,
        content: Text(l10n.colorsInfoBody(providerName)),
        actions: [
          MorphButton.text(
            onPressed: () => Navigator.of(context).pop(),
            child: Text(l10n.actionClose),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final MorphThemeData theme = MorphTheme.of(context);
    final info = ref.watch(activeProviderProvider);
    final caps = info?.descriptor.capabilities;
    final name = info?.descriptor.displayName ?? '';
    final providerId = ref.watch(activeProviderIdProvider);
    final selection = ref.watch(colorsSelectionProvider(providerId));
    final notifier = ref.read(colorsSelectionProvider(providerId).notifier);

    final Widget header = Padding(
      padding: const EdgeInsetsDirectional.fromSTEB(
        colorsMargin,
        SpacingTokens.space16,
        SpacingTokens.space4,
        0,
      ),
      child: Row(
        children: [
          Expanded(
            child: Semantics(
              header: true,
              child: Text(
                l10n.navColors,
                style: theme.typeScale.headlineMedium.copyWith(
                  color: theme.colorScheme.onSurface,
                ),
              ),
            ),
          ),
          MorphIconButton.standard(
            icon: Icon(AppIcons.info.regular),
            semanticLabel: l10n.colorsInfoTooltip,
            tooltip: l10n.colorsInfoTooltip,
            onPressed: info == null ? null : () => _showInfo(name),
          ),
        ],
      ),
    );

    Widget body;
    if (info == null || caps == null) {
      body = const Center(child: MorphLoadingIndicator());
    } else if (caps.colorPalette.isEmpty) {
      body = StateMessage(
        title: l10n.colorsUnsupportedTitle(name),
        body: l10n.colorsUnsupportedBody,
      );
    } else {
      final palette = caps.colorPalette;
      body = CustomScrollView(
        controller: _scroll,
        slivers: [
          SliverToBoxAdapter(
            child: Padding(
              padding: const EdgeInsets.fromLTRB(
                colorsMargin,
                SpacingTokens.space4,
                colorsMargin,
                0,
              ),
              child: Text(
                l10n.colorsProviderLine(name, palette.length),
                style: theme.typeScale.bodyMedium.copyWith(
                  color: theme.colorScheme.onSurfaceVariant,
                ),
              ),
            ),
          ),
          SliverToBoxAdapter(
            child: ColorSelector(
              palette: palette,
              providerName: name,
              selected: selection?.matched,
              requested: selection?.requested,
              applyLabel: l10n.colorsShowWallpapers,
              onSwatch: (rgb) {
                final match = ref
                    .read(colorMatcherProvider)
                    .nearest(palette, rgb);
                if (match != null) notifier.select(match);
              },
              onApplyMatch: notifier.select,
            ),
          ),
          if (selection == null)
            SliverToBoxAdapter(
              child: Padding(
                padding: const EdgeInsets.all(SpacingTokens.space24),
                child: Text(
                  l10n.colorsPickPrompt,
                  textAlign: TextAlign.center,
                  style: theme.typeScale.bodyMedium.copyWith(
                    color: theme.colorScheme.onSurfaceVariant,
                  ),
                ),
              ),
            )
          else
            ..._results(context, selection, providerId, name),
          const SliverPadding(
            padding: EdgeInsets.only(bottom: SpacingTokens.space24),
          ),
        ],
      );
    }

    return Scaffold(
      backgroundColor: theme.colorScheme.surface,
      body: SafeArea(
        bottom: false,
        child: Column(
          children: [
            header,
            Expanded(child: body),
          ],
        ),
      ),
    );
  }

  List<Widget> _results(
    BuildContext context,
    ColorSelection selection,
    String providerId,
    String providerName,
  ) {
    final l10n = AppLocalizations.of(context);
    final key = (providerId: providerId, context: colorsContext);
    final feed = ref.watch(feedProvider(key));
    final feedNotifier = ref.read(feedProvider(key).notifier);
    final density =
        ref.watch(preferencesProvider).value?.density ??
        GridDensity.comfortable;
    final hex = hexText(selection.matched);

    final slivers = <Widget>[
      SliverToBoxAdapter(
        child: SectionHeader(
          title: l10n.colorsResultsTitle(hex),
          trailing: MorphButton.text(
            onPressed: ref
                .read(colorsSelectionProvider(providerId).notifier)
                .clear,
            child: Text(l10n.colorsClear),
          ),
          padding: const EdgeInsetsDirectional.fromSTEB(
            colorsMargin,
            SpacingTokens.space24,
            SpacingTokens.space8,
            SpacingTokens.space4,
          ),
        ),
      ),
    ];

    if (feed.isInitialLoading ||
        (!feed.initialised && feed.load == FeedLoad.idle) ||
        feed.query.color != selection.matched) {
      slivers.add(
        SliverToBoxAdapter(
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: colorsMargin),
            child: SkeletonGrid(
              columns: WallpaperGridMetrics.of(
                density,
                MediaQuery.sizeOf(context).width,
              ).columns,
              itemCount: 4,
              semanticLabel: l10n.colorsLoading,
            ),
          ),
        ),
      );
    } else if (feed.hasInitialError) {
      slivers.add(
        SliverToBoxAdapter(
          child: StateMessage(
            kind: errorKindOf(feed.error!) == ErrorKind.offline
                ? StateMessageKind.offline
                : StateMessageKind.error,
            title: l10n.colorsErrorTitle,
            body: errorText(l10n, feed.error!),
            actionLabel: l10n.actionRetry,
            onAction: feedNotifier.retry,
          ),
        ),
      );
    } else if (feed.isEmptyResult) {
      slivers.add(
        SliverToBoxAdapter(
          child: StateMessage(
            title: l10n.colorsEmptyTitle,
            body: l10n.colorsEmptyBody(providerName),
          ),
        ),
      );
    } else {
      slivers
        ..add(
          SliverWallpaperGrid(
            items: feed.items,
            density: density,
            onOpen: (summary) => context.push(Routes.wallpaper, extra: summary),
          ),
        )
        ..add(
          SliverToBoxAdapter(
            child: FeedFooter(
              state: feed,
              onRetry: feedNotifier.retry,
              onContinue: () => feedNotifier.loadMore(continueRefinement: true),
            ),
          ),
        );
    }
    return slivers;
  }
}
