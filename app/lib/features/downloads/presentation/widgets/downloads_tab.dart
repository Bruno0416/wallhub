import 'package:app/app/navigation/router.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/downloads/presentation/state/downloads_list_state.dart';
import 'package:app/features/downloads/presentation/state/downloads_state.dart';
import 'package:app/features/downloads/presentation/widgets/download_tile.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/state_message.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// Downloads of every provider, newest first. Pull to refresh checks that completed files are
/// still in the gallery.
class DownloadsTab extends ConsumerWidget {
  const DownloadsTab({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final state = ref.watch(downloadsProvider);
    final records = ref.watch(downloadsListProvider);
    return MorphRefreshIndicator(
      onRefresh: () => ref.read(downloadsProvider.notifier).refreshMissing(),
      child: CustomScrollView(
        key: const PageStorageKey<String>('library-downloads'),
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          if (records == null && state.hasError)
            SliverFillRemaining(
              hasScrollBody: false,
              child: StateMessage(
                title: l10n.downloadsLoadErrorTitle,
                body: errorText(l10n, state.error!),
                kind: StateMessageKind.error,
                actionLabel: l10n.actionRetry,
                onAction: () => ref.invalidate(downloadsProvider),
              ),
            )
          else if (records == null)
            const SliverFillRemaining(
              hasScrollBody: false,
              child: Center(child: MorphLoadingIndicator()),
            )
          else if (records.isEmpty)
            SliverFillRemaining(
              hasScrollBody: false,
              child: StateMessage(
                icon: AppIcons.download,
                title: l10n.downloadsEmptyTitle,
                body: l10n.downloadsEmptyBody,
                actionLabel: l10n.downloadsEmptyAction,
                onAction: () => context.go(Routes.explore),
              ),
            )
          else
            SliverList.builder(
              itemCount: records.length,
              itemBuilder: (context, index) => DownloadTile(
                key: ValueKey(records[index].id),
                record: records[index],
              ),
            ),
          SliverPadding(
            padding: EdgeInsets.only(
              bottom:
                  MediaQuery.paddingOf(context).bottom + SpacingTokens.space16,
            ),
          ),
        ],
      ),
    );
  }
}
