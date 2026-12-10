import 'package:app/app/config/product.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/downloads/presentation/state/downloads_state.dart';
import 'package:app/features/downloads/presentation/widgets/download_state_chip.dart';
import 'package:app/shared/formatting/wallpaper_formatting.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/snack_bar.dart';
import 'package:app/shared/widgets/wallpaper/wallpaper.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// One download: thumbnail, provider, resolution, size or progress, state, and the actions that
/// make sense in that state.
class DownloadTile extends ConsumerWidget {
  const DownloadTile({required this.record, super.key});

  final DownloadRecord record;

  static const _thumbSize = 72.0;

  bool get _active =>
      record.state == DownloadState.queued ||
      record.state == DownloadState.running ||
      record.state == DownloadState.awaitingCommit;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final theme = MorphTheme.of(context);
    final summary = record.summary;
    final provider = ref.watch(providerNameProvider(summary.key.providerId));
    final locale = Localizations.localeOf(context).toString();
    final title = '$provider · ${summary.width} × ${summary.height}';
    return Semantics(
      container: true,
      label: l10n.downloadsItemLabel(
        provider,
        summary.width,
        summary.height,
        downloadStateLabel(l10n, record.state),
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(
          horizontal: SpacingTokens.screenMarginCompact,
          vertical: SpacingTokens.space12,
        ),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            ExcludeSemantics(
              child: SizedBox.square(
                dimension: _thumbSize,
                child: ClipRRect(
                  borderRadius: BorderRadius.circular(ShapeTokens.medium),
                  child: WallpaperImage(
                    providerId: summary.key.providerId,
                    url: summary.thumbUrl,
                  ),
                ),
              ),
            ),
            const SizedBox(width: SpacingTokens.space12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    title,
                    style: theme.typeScale.titleSmall.copyWith(
                      color: theme.colorScheme.onSurface,
                    ),
                  ),
                  const SizedBox(height: SpacingTokens.space4),
                  Wrap(
                    spacing: SpacingTokens.space8,
                    runSpacing: SpacingTokens.space4,
                    crossAxisAlignment: WrapCrossAlignment.center,
                    children: [
                      DownloadStateChip(state: record.state),
                      if (_sizeText(l10n, locale) case final text?)
                        Text(
                          text,
                          style: theme.typeScale.bodySmall.copyWith(
                            color: theme.colorScheme.onSurfaceVariant,
                          ),
                        ),
                    ],
                  ),
                  if (_active) ...[
                    const SizedBox(height: SpacingTokens.space8),
                    MorphProgressIndicator.linear(
                      value: _fraction,
                      semanticsLabel: l10n.downloadsProgressLabel,
                    ),
                  ],
                  if (_note(l10n) case final note?) ...[
                    const SizedBox(height: SpacingTokens.space4),
                    Text(
                      note,
                      style: theme.typeScale.bodySmall.copyWith(
                        color: record.state == DownloadState.failed
                            ? theme.colorScheme.error
                            : theme.colorScheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                  _actions(context, ref, l10n),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }

  double? get _fraction {
    final total = record.bytesTotal;
    if (total == null || total == BigInt.zero) return null;
    return (record.bytesDone.toInt() / total.toInt()).clamp(0.0, 1.0);
  }

  String? _sizeText(AppLocalizations l10n, String locale) {
    final total = record.bytesTotal ?? record.summary.fileSize;
    if (_active && record.state == DownloadState.running) {
      final done = formatBytes(record.bytesDone.toInt(), locale);
      return total == null
          ? done
          : l10n.downloadsProgress(done, formatBytes(total.toInt(), locale));
    }
    if (_active || total == null) return null;
    return formatBytes(total.toInt(), locale);
  }

  String? _note(AppLocalizations l10n) => switch (record.state) {
    DownloadState.failed => errorKindText(
      l10n,
      record.error ?? ErrorKind.unexpected,
    ),
    DownloadState.missing => l10n.downloadsMissingHint(Product.name),
    _ => null,
  };

  Widget _actions(BuildContext context, WidgetRef ref, AppLocalizations l10n) {
    final downloads = ref.read(downloadsProvider.notifier);
    final actions = <(String, AppIcon, VoidCallback)>[
      switch (record.state) {
        DownloadState.queued || DownloadState.running => (
          l10n.downloadsCancel,
          AppIcons.close,
          () => _run(context, l10n, () => downloads.cancel(record)),
        ),
        DownloadState.completed => (
          l10n.actionOpen,
          AppIcons.openExternal,
          () => _open(context, ref, l10n),
        ),
        DownloadState.failed || DownloadState.cancelled => (
          l10n.actionRetry,
          AppIcons.refresh,
          () => _run(context, l10n, () => downloads.retry(record)),
        ),
        DownloadState.missing => (
          l10n.downloadsDownloadAgain,
          AppIcons.download,
          () => _run(context, l10n, () => downloads.start(record.summary)),
        ),
        DownloadState.awaitingCommit => ('', AppIcons.close, () {}),
      },
      if (record.state != DownloadState.awaitingCommit && !_busy)
        (
          l10n.downloadsRemove,
          AppIcons.delete,
          () => _remove(context, ref, l10n),
        ),
    ].where((a) => a.$1.isNotEmpty).toList();
    if (actions.isEmpty) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(top: SpacingTokens.space4),
      child: Wrap(
        spacing: SpacingTokens.space4,
        children: [
          for (final (label, icon, onPressed) in actions)
            MorphButton(
              style: MorphButtonStyle.text,
              size: MorphButtonSize.md,
              icon: Icon(icon.regular),
              label: Text(label),
              onPressed: onPressed,
            ),
        ],
      ),
    );
  }

  bool get _busy =>
      record.state == DownloadState.queued ||
      record.state == DownloadState.running;

  Future<void> _run(
    BuildContext context,
    AppLocalizations l10n,
    Future<void> Function() action,
  ) async {
    try {
      await action();
    } catch (e) {
      if (context.mounted && !isCancelled(e)) {
        showAppSnackBar(context, errorText(l10n, e));
      }
    }
  }

  Future<void> _open(
    BuildContext context,
    WidgetRef ref,
    AppLocalizations l10n,
  ) async {
    var opened = false;
    try {
      opened = await ref.read(downloadsProvider.notifier).open(record);
    } catch (_) {
      opened = false;
    }
    if (!opened && context.mounted) {
      showAppSnackBar(context, l10n.downloadsOpenFailed);
    }
  }

  Future<void> _remove(
    BuildContext context,
    WidgetRef ref,
    AppLocalizations l10n,
  ) async {
    await _run(
      context,
      l10n,
      () => ref.read(downloadsProvider.notifier).removeRecord(record),
    );
    if (context.mounted) showAppSnackBar(context, l10n.downloadsRemoved);
  }
}
