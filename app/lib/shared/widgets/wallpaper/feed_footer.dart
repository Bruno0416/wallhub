import 'package:flutter/widgets.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/feed/presentation/state/feed_state.dart';

/// What the foot of a feed shows, from the feed state. Pure so it can be tested and reused.
enum FeedFooterKind { none, loading, error, partialMatch, end }

FeedFooterKind feedFooterKind(FeedState state) {
  if (state.items.isEmpty) return FeedFooterKind.none;
  if (state.load == FeedLoad.loading) return FeedFooterKind.loading;
  if (state.load == FeedLoad.error) return FeedFooterKind.error;
  if (state.endReached) return FeedFooterKind.end;
  if (state.refinement?.budgetExhausted ?? false) {
    return FeedFooterKind.partialMatch;
  }
  return FeedFooterKind.none;
}

/// Footer of a paged wallpaper feed: next-page loading, a paging error that keeps the items,
/// the end of results, or the "only part of the results match" message of local refinement.
/// Use inside a sliver (`SliverToBoxAdapter`).
class FeedFooter extends StatelessWidget {
  const FeedFooter({
    required this.state,
    required this.onRetry,
    required this.onContinue,
    super.key,
  });

  final FeedState state;
  final VoidCallback onRetry;
  final VoidCallback onContinue;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = MorphTheme.of(context);
    final textStyle = theme.typeScale.bodyMedium.copyWith(
      color: theme.colorScheme.onSurfaceVariant,
    );
    final kind = feedFooterKind(state);
    final Widget content = switch (kind) {
      FeedFooterKind.none => const SizedBox.shrink(),
      FeedFooterKind.loading => Semantics(
        label: l10n.feedLoadingMore,
        child: const MorphLoadingIndicator(),
      ),
      FeedFooterKind.error => _Message(
        text: errorText(l10n, state.error ?? const Object()),
        style: textStyle,
        actionLabel: l10n.actionRetry,
        onAction: onRetry,
      ),
      FeedFooterKind.partialMatch => _Message(
        text: l10n.feedPartialMatch,
        style: textStyle,
        actionLabel: l10n.feedContinue,
        onAction: onContinue,
      ),
      FeedFooterKind.end => Text(
        l10n.feedEnd,
        textAlign: TextAlign.center,
        style: textStyle,
      ),
    };
    return Padding(
      padding: const EdgeInsets.symmetric(
        horizontal: SpacingTokens.screenMarginCompact,
        vertical: SpacingTokens.space24,
      ),
      child: Center(child: content),
    );
  }
}

class _Message extends StatelessWidget {
  const _Message({
    required this.text,
    required this.style,
    required this.actionLabel,
    required this.onAction,
  });

  final String text;
  final TextStyle style;
  final String actionLabel;
  final VoidCallback onAction;

  @override
  Widget build(BuildContext context) {
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        Text(text, textAlign: TextAlign.center, style: style),
        const SizedBox(height: SpacingTokens.space12),
        MorphButton(
          style: MorphButtonStyle.tonal,
          onPressed: onAction,
          label: Text(actionLabel),
        ),
      ],
    );
  }
}
