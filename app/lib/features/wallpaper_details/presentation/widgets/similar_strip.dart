import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/feed/presentation/state/feed_state.dart';
import 'package:app/features/wallpaper_details/presentation/state/wallpaper_details_state.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:app/shared/widgets/skeleton.dart';
import 'package:app/shared/widgets/wallpaper/wallpaper_image.dart';

const int _maxSimilar = 12;
const double _similarHeight = 160;

class SimilarStrip extends ConsumerStatefulWidget {
  const SimilarStrip({required this.summary, required this.onOpen, super.key});

  final WallpaperSummary summary;
  final ValueChanged<WallpaperSummary> onOpen;

  @override
  ConsumerState<SimilarStrip> createState() => _SimilarStripState();
}

class _SimilarStripState extends ConsumerState<SimilarStrip> {
  bool _requested = false;

  FeedKey get _feedKey => similarFeedKey(widget.summary.key);

  @override
  void initState() {
    super.initState();
    // Opened after the first frame so provider state is not modified while building.
    WidgetsBinding.instance.addPostFrameCallback((_) => _open());
  }

  void _open() {
    if (!mounted || _requested) return;
    final caps = ref.read(
      providerCapabilitiesProvider(widget.summary.key.providerId),
    );
    final current = ref.read(feedProvider(_feedKey));
    _requested = true;
    if (current.initialised &&
        current.query.similarTo == widget.summary.key.externalId) {
      return;
    }
    ref
        .read(feedProvider(_feedKey).notifier)
        .open(similarQuery(caps, widget.summary.key));
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = MorphTheme.of(context);
    final feed = ref.watch(feedProvider(_feedKey));
    final items = [
      for (final item in feed.items)
        if (item.key != widget.summary.key) item,
    ].take(_maxSimilar).toList();

    final Widget body;
    if (feed.hasInitialError) {
      body = Padding(
        padding: const EdgeInsets.symmetric(
          horizontal: SpacingTokens.screenMarginCompact,
        ),
        child: Row(
          children: [
            Expanded(
              child: Text(
                errorText(l10n, feed.error!),
                style: theme.typeScale.bodyMedium.copyWith(
                  color: theme.colorScheme.onSurfaceVariant,
                ),
              ),
            ),
            MorphButton.text(
              onPressed: () =>
                  ref.read(feedProvider(_feedKey).notifier).retry(),
              child: Text(l10n.actionRetry),
            ),
          ],
        ),
      );
    } else if (items.isEmpty && (feed.isEmptyResult || feed.endReached)) {
      body = Padding(
        padding: const EdgeInsets.symmetric(
          horizontal: SpacingTokens.screenMarginCompact,
        ),
        child: Text(
          l10n.detailSimilarEmpty,
          style: theme.typeScale.bodyMedium.copyWith(
            color: theme.colorScheme.onSurfaceVariant,
          ),
        ),
      );
    } else if (items.isEmpty) {
      body = SkeletonPulse(
        child: SizedBox(
          height: _similarHeight,
          child: ListView.separated(
            scrollDirection: Axis.horizontal,
            physics: const NeverScrollableScrollPhysics(),
            padding: const EdgeInsets.symmetric(
              horizontal: SpacingTokens.screenMarginCompact,
            ),
            itemCount: 4,
            separatorBuilder: (_, _) =>
                const SizedBox(width: SpacingTokens.space8),
            itemBuilder: (_, _) => const SkeletonBox(
              width: 96,
              radius: ShapeTokens.thumbnailComfortable,
            ),
          ),
        ),
      );
    } else {
      body = SizedBox(
        height: _similarHeight,
        child: ListView.separated(
          scrollDirection: Axis.horizontal,
          padding: const EdgeInsets.symmetric(
            horizontal: SpacingTokens.screenMarginCompact,
          ),
          itemCount: items.length,
          separatorBuilder: (_, _) =>
              const SizedBox(width: SpacingTokens.space8),
          itemBuilder: (context, index) => _SimilarTile(
            summary: items[index],
            onTap: () => widget.onOpen(items[index]),
          ),
        ),
      );
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SectionHeader(title: l10n.detailSimilar),
        body,
      ],
    );
  }
}

class _SimilarTile extends StatelessWidget {
  const _SimilarTile({required this.summary, required this.onTap});

  final WallpaperSummary summary;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final aspect = (summary.width / summary.height).clamp(0.5, 1.8);
    return Semantics(
      button: true,
      label: l10n.detailSimilarOpen('${summary.width} × ${summary.height}'),
      excludeSemantics: true,
      onTap: onTap,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: onTap,
        child: AspectRatio(
          aspectRatio: aspect,
          child: ClipRRect(
            borderRadius: BorderRadius.circular(
              ShapeTokens.thumbnailComfortable,
            ),
            child: WallpaperImage(
              providerId: summary.key.providerId,
              url: summary.thumbUrl,
            ),
          ),
        ),
      ),
    );
  }
}
