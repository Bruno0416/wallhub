import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:flutter/widgets.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// Localised name of a download state.
String downloadStateLabel(AppLocalizations l10n, DownloadState state) =>
    switch (state) {
      DownloadState.queued => l10n.downloadsStateQueued,
      DownloadState.running => l10n.downloadsStateRunning,
      DownloadState.awaitingCommit => l10n.downloadsStateSaving,
      DownloadState.completed => l10n.downloadsStateCompleted,
      DownloadState.failed => l10n.downloadsStateFailed,
      DownloadState.cancelled => l10n.downloadsStateCancelled,
      DownloadState.missing => l10n.downloadsStateMissing,
    };

/// A small read-only label with the download's state. The state is always written out, never
/// colour alone.
class DownloadStateChip extends StatelessWidget {
  const DownloadStateChip({required this.state, super.key});

  final DownloadState state;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final colors = MorphTheme.of(context).colorScheme;
    final extra = ExtraColorRoles.of(context);
    final (Color background, Color foreground) = switch (state) {
      DownloadState.queued ||
      DownloadState.running ||
      DownloadState.awaitingCommit => (
        colors.secondaryContainer,
        colors.onSecondaryContainer,
      ),
      DownloadState.completed => (
        extra.successContainer,
        extra.onSuccessContainer,
      ),
      DownloadState.failed => (colors.errorContainer, colors.onErrorContainer),
      DownloadState.cancelled => (
        colors.surfaceContainerHighest,
        colors.onSurfaceVariant,
      ),
      DownloadState.missing => (
        extra.warningContainer,
        extra.onWarningContainer,
      ),
    };
    return DecoratedBox(
      decoration: BoxDecoration(
        color: background,
        borderRadius: BorderRadius.circular(ShapeTokens.small),
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(
          horizontal: SpacingTokens.space8,
          vertical: SpacingTokens.space4,
        ),
        child: Text(
          downloadStateLabel(l10n, state),
          style: MorphTheme.of(context).typeScale.labelMedium
              .copyWith(color: foreground),
        ),
      ),
    );
  }
}
