import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/collections/presentation/state/collections_list_state.dart';
import 'package:app/features/collections/presentation/widgets/collection_actions.dart';
import 'package:app/features/collections/presentation/widgets/collection_card.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/skeleton.dart';
import 'package:app/shared/widgets/state_message.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// Collections: a grid of collection cards and a New collection button.
class CollectionsTab extends ConsumerWidget {
  const CollectionsTab({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final collections = ref.watch(collectionsListProvider);
    final value = collections.value ?? const <Folder>[];
    final newButton = Padding(
      padding: const EdgeInsets.fromLTRB(
        SpacingTokens.screenMarginCompact,
        SpacingTokens.space4,
        SpacingTokens.screenMarginCompact,
        SpacingTokens.space12,
      ),
      child: Align(
        alignment: AlignmentDirectional.centerStart,
        child: MorphButton(
          style: MorphButtonStyle.tonal,
          icon: Icon(AppIcons.add.regular),
          label: Text(l10n.collectionsNew),
          onPressed: () => createCollection(context, ref),
        ),
      ),
    );

    return MorphRefreshIndicator(
      onRefresh: () async => ref.refresh(collectionsListProvider.future),
      child: CustomScrollView(
        key: const PageStorageKey<String>('library-collections'),
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          SliverToBoxAdapter(child: newButton),
          ...switch (collections) {
            _ when collections.hasValue && value.isEmpty => [
              SliverFillRemaining(
                hasScrollBody: false,
                child: StateMessage(
                  icon: AppIcons.folder,
                  title: l10n.collectionsEmptyTitle,
                  body: l10n.collectionsEmptyBody,
                  actionLabel: l10n.collectionsNew,
                  onAction: () => createCollection(context, ref),
                ),
              ),
            ],
            _ when collections.hasValue => [
              SliverPadding(
                padding: const EdgeInsets.symmetric(
                  horizontal: SpacingTokens.screenMarginCompact,
                ),
                sliver: SliverLayoutBuilder(
                  builder: (context, constraints) {
                    final columns =
                        constraints.crossAxisExtent >=
                            ComponentTokens.breakpointMedium
                        ? 3
                        : 2;
                    const gap = SpacingTokens.gridGutterComfortable;
                    final cell =
                        (constraints.crossAxisExtent - gap * (columns - 1)) /
                        columns;
                    return SliverGrid(
                      gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                        crossAxisCount: columns,
                        mainAxisSpacing: gap,
                        crossAxisSpacing: gap,
                        mainAxisExtent:
                            cell +
                            collectionCardInfoHeight(context) +
                            SpacingTokens.space16,
                      ),
                      delegate: SliverChildBuilderDelegate((context, index) {
                        final collection = value[index];
                        return CollectionCard(
                          key: ValueKey(collection.id),
                          collection: collection,
                          onOpen: () => openCollection(context, collection),
                          onOptions: () =>
                              showCollectionOptions(context, ref, collection),
                        );
                      }, childCount: value.length),
                    );
                  },
                ),
              ),
            ],
            _ when collections.hasError => [
              SliverFillRemaining(
                hasScrollBody: false,
                child: StateMessage(
                  title: l10n.collectionsLoadErrorTitle,
                  body: errorText(l10n, collections.error!),
                  kind: StateMessageKind.error,
                  actionLabel: l10n.actionRetry,
                  onAction: () => ref.invalidate(collectionsListProvider),
                ),
              ),
            ],
            _ => [
              SliverToBoxAdapter(
                child: Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: SpacingTokens.screenMarginCompact,
                  ),
                  child: SkeletonGrid(
                    columns: 2,
                    aspectRatio: 0.8,
                    semanticLabel: l10n.libraryLoadingMore,
                  ),
                ),
              ),
            ],
          },
          SliverPadding(
            padding: EdgeInsets.only(
              bottom: MediaQuery.paddingOf(context).bottom,
            ),
          ),
        ],
      ),
    );
  }
}
