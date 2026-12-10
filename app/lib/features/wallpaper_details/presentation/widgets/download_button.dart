import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/features/wallpaper_details/domain/download_phase.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/features/downloads/presentation/state/downloads_state.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/snack_bar.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// The primary action of the detail screen. Follows the latest download of the wallpaper:
/// Download, progress with cancel, saving, Open, Retry (with the reason) or Download again.
class DownloadButton extends ConsumerWidget {
  const DownloadButton({required this.summary, super.key});

  final WallpaperSummary summary;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final record = ref.watch(downloadForProvider(summary.key));
    final ui = DownloadUi.from(record);

    Future<void> guarded(Future<void> Function() action) async {
      try {
        await action();
      } catch (e) {
        if (!context.mounted || isCancelled(e)) return;
        showAppSnackBar(context, errorText(l10n, e));
      }
    }

    void start() => guarded(
      () => ref.read(downloadsProvider.notifier).start(summary).then((_) {}),
    );

    return switch (ui.phase) {
      DownloadPhase.idle || DownloadPhase.missing => MorphButton.icon(
        size: MorphButtonSize.md,
        onPressed: start,
        icon: Icon(AppIcons.download.regular),
        label: Text(
          ui.phase == DownloadPhase.missing
              ? l10n.detailDownloadAgain
              : l10n.detailDownload,
        ),
      ),
      DownloadPhase.inProgress => Row(
        children: [
          Expanded(
            child: _ProgressPill(
              progress: ui.progress,
              label: ui.percent != null
                  ? l10n.detailDownloading(ui.percent!)
                  : (record?.state == DownloadState.queued
                        ? l10n.detailDownloadQueued
                        : l10n.detailDownloadingUnknown),
            ),
          ),
          const SizedBox(width: SpacingTokens.space8),
          MorphIconButton.tonal(
            size: MorphIconButtonSize.md,
            icon: Icon(AppIcons.close.regular),
            tooltip: l10n.detailDownloadCancel,
            semanticLabel: l10n.detailDownloadCancel,
            onPressed: () => guarded(
              () => ref.read(downloadsProvider.notifier).cancel(record!),
            ),
          ),
        ],
      ),
      DownloadPhase.saving => _ProgressPill(
        progress: null,
        label: l10n.detailDownloadSaving,
      ),
      DownloadPhase.completed => MorphButton.icon(
        style: MorphButtonStyle.tonal,
        size: MorphButtonSize.md,
        semanticLabel: l10n.detailDownloadedOpen,
        onPressed: () => guarded(() async {
          final opened = await ref
              .read(downloadsProvider.notifier)
              .open(record!);
          if (!opened && context.mounted) {
            showAppSnackBar(context, l10n.detailDownloadOpenFailed);
          }
        }),
        icon: Icon(AppIcons.check.regular),
        label: Text(l10n.actionOpen),
      ),
      DownloadPhase.failed => Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        mainAxisSize: MainAxisSize.min,
        children: [
          Semantics(
            liveRegion: true,
            child: Text(
              l10n.detailDownloadFailedReason(
                errorKindText(l10n, ui.error ?? ErrorKind.unexpected),
              ),
              style: MorphTheme.of(context).typeScale.bodySmall
                  .copyWith(color: ExtraColorRoles.of(context).onImage),
            ),
          ),
          const SizedBox(height: SpacingTokens.space8),
          MorphButton.icon(
            size: MorphButtonSize.md,
            onPressed: () => guarded(
              () => ref.read(downloadsProvider.notifier).retry(record!),
            ),
            icon: Icon(AppIcons.refresh.regular),
            label: Text(l10n.actionRetry),
          ),
        ],
      ),
    };
  }
}

/// Non-interactive status button: a progress ring and a text, in the tonal colours.
class _ProgressPill extends StatelessWidget {
  const _ProgressPill({required this.progress, required this.label});

  final double? progress;
  final String label;

  @override
  Widget build(BuildContext context) {
    final theme = MorphTheme.of(context);
    final colors = theme.colorScheme;
    return Semantics(
      liveRegion: true,
      label: label,
      excludeSemantics: true,
      child: DecoratedBox(
        decoration: BoxDecoration(
          color: colors.secondaryContainer,
          borderRadius: BorderRadius.circular(ShapeTokens.full),
        ),
        child: ConstrainedBox(
          constraints: const BoxConstraints(
            minHeight: ComponentTokens.buttonHeightMd,
          ),
          child: Padding(
            padding: const EdgeInsets.symmetric(
              horizontal: SpacingTokens.space24,
              vertical: SpacingTokens.space8,
            ),
            child: Row(
              children: [
                MorphProgressIndicator.circular(
                  value: progress,
                  size: IconSizeTokens.medium,
                  color: colors.onSecondaryContainer,
                ),
                const SizedBox(width: SpacingTokens.space12),
                Expanded(
                  child: Text(
                    label,
                    style: theme.typeScale.labelLarge.copyWith(
                      color: colors.onSecondaryContainer,
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
