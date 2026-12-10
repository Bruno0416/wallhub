import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show Scaffold;
import 'package:morph_expressive/morph_expressive.dart';
import 'package:share_plus/share_plus.dart';
import 'package:app/app/navigation/router.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/features/wallpaper_details/presentation/state/details_labels.dart';
import 'package:app/features/wallpaper_details/presentation/widgets/details_top_bar.dart';
import 'package:app/features/wallpaper_details/presentation/state/wallpaper_details_state.dart';
import 'package:app/features/collections/presentation/sheets/add_to_collection_sheet.dart';
import 'package:app/features/wallpaper_details/presentation/widgets/details_info_sheet.dart';
import 'package:app/features/wallpaper_details/presentation/widgets/details_panel.dart';
import 'package:app/features/wallpaper_details/presentation/widgets/details_viewer.dart';
import 'package:app/features/wallpaper_details/presentation/widgets/external_link.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/features/downloads/presentation/state/downloads_state.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/library/presentation/state/favorites_state.dart';
import 'package:app/features/feed/presentation/state/feed_state.dart';
import 'package:app/shared/widgets/snack_bar.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

const SystemUiOverlayStyle _overImageSystemUi = SystemUiOverlayStyle(
  statusBarColor: Color(0x00000000),
  statusBarIconBrightness: Brightness.light,
  statusBarBrightness: Brightness.dark,
  systemNavigationBarColor: Color(0x00000000),
  systemNavigationBarIconBrightness: Brightness.light,
  systemNavigationBarContrastEnforced: false,
);

/// Full-screen wallpaper detail: the image is the protagonist, controls float over it on scrims.
/// One tap shows or hides the controls (and the system bars).
class WallpaperDetailsScreen extends ConsumerStatefulWidget {
  const WallpaperDetailsScreen({required this.summary, super.key});

  final WallpaperSummary summary;

  @override
  ConsumerState<WallpaperDetailsScreen> createState() =>
      _WallpaperDetailsScreenState();
}

class _WallpaperDetailsScreenState
    extends ConsumerState<WallpaperDetailsScreen> {
  bool _chromeVisible = true;

  WallpaperSummary get _summary => widget.summary;

  @override
  void dispose() {
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
    super.dispose();
  }

  void _toggleChrome() {
    setState(() => _chromeVisible = !_chromeVisible);
    SystemChrome.setEnabledSystemUIMode(
      _chromeVisible ? SystemUiMode.edgeToEdge : SystemUiMode.immersiveSticky,
    );
  }

  void _back() {
    if (context.canPop()) {
      context.pop();
    } else {
      context.go(Routes.explore);
    }
  }

  Future<void> _share() async {
    await SharePlus.instance.share(
      ShareParams(uri: Uri.parse(_summary.pageUrl)),
    );
  }

  Future<void> _toggleFavourite() async {
    final l10n = AppLocalizations.of(context);
    final wasFavourite = ref.read(isFavoriteProvider(_summary.key));
    HapticFeedback.selectionClick();
    try {
      await ref.read(favoritesProvider.notifier).toggle(_summary);
      if (!mounted) return;
      showAppSnackBar(
        context,
        wasFavourite ? l10n.detailFavouriteRemoved : l10n.detailFavouriteAdded,
      );
    } catch (e) {
      if (!mounted) return;
      // The notifier already rolled the heart back.
      showAppSnackBar(context, errorText(l10n, e));
    }
  }

  void _showInfo() => showDetailsInfoSheet(
    context,
    summary: _summary,
    onTagSelected: _searchTag,
    onOpenSimilar: (similar) => context.push(Routes.wallpaper, extra: similar),
  );

  /// Applies the tag to the Explore feed of the wallpaper's provider and shows Explore.
  void _searchTag(String tag) {
    final feedKey = (providerId: _summary.key.providerId, context: 'explore');
    final base = ref.read(feedProvider(feedKey)).query;
    ref.read(feedProvider(feedKey).notifier).open(tagQuery(base, tag));
    context.go(Routes.explore);
  }

  void _onDownloadChanged(DownloadRecord? previous, DownloadRecord? next) {
    if (next == null) return;
    final l10n = AppLocalizations.of(context);
    final changed =
        previous == null ||
        previous.id != next.id ||
        previous.state != next.state;
    if (!changed) return;
    switch (next.state) {
      case DownloadState.queued:
        showAppSnackBar(context, l10n.detailDownloadStarted);
      case DownloadState.completed:
        showAppSnackBar(
          context,
          l10n.detailDownloadCompleted,
          action: AppSnackBarAction(
            label: l10n.actionOpen,
            onPressed: () => ref.read(downloadsProvider.notifier).open(next),
          ),
        );
      case DownloadState.failed:
        showAppSnackBar(
          context,
          l10n.detailDownloadFailedReason(
            errorKindText(l10n, next.error ?? ErrorKind.unexpected),
          ),
        );
      case DownloadState.running ||
          DownloadState.awaitingCommit ||
          DownloadState.cancelled ||
          DownloadState.missing:
        break;
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final colors = MorphTheme.of(context).colorScheme;
    final tags = ref.watch(
      wallpaperDetailsProvider(_summary.key).select((d) => d.value?.tags),
    );
    ref.listen<DownloadRecord?>(
      downloadForProvider(_summary.key),
      _onDownloadChanged,
    );
    // Screen reader users cannot tap the image to bring the controls back.
    final chrome = _chromeVisible || MediaQuery.accessibleNavigationOf(context);
    final fade = AppTheme.durationOf(context, MotionDurations.short4);

    Widget fading(Key key, Widget child) => ExcludeSemantics(
      excluding: !chrome,
      child: IgnorePointer(
        ignoring: !chrome,
        child: AnimatedOpacity(
          key: key,
          opacity: chrome ? 1 : 0,
          duration: fade,
          curve: MotionEasings.standard,
          child: child,
        ),
      ),
    );

    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: _overImageSystemUi,
      child: Scaffold(
        backgroundColor: colors.scrim,
        extendBody: true,
        bottomNavigationBar: fading(
          const ValueKey('details-bottom-chrome'),
          DetailsPanel(
            summary: _summary,
            onToggleFavourite: _toggleFavourite,
            onAddToCollection: () =>
                showAddToCollectionSheet(context, _summary),
            onShowInfo: _showInfo,
          ),
        ),
        body: Stack(
          fit: StackFit.expand,
          children: [
            DetailsViewer(
              summary: _summary,
              onTap: _toggleChrome,
              semanticLabel: detailTitle(l10n, _summary, tags),
            ),
            Positioned(
              top: 0,
              left: 0,
              right: 0,
              child: fading(
                const ValueKey('details-top-chrome'),
                DetailsTopBar(
                  onBack: _back,
                  onShare: _share,
                  onOpenSource: () =>
                      openExternalUrl(context, _summary.pageUrl),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
