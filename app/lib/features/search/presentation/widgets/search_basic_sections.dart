import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/navigation/router.dart';
import 'package:app/features/feed/domain/search_query_copy.dart';
import 'package:app/features/search/domain/search_rules.dart';
import 'package:app/features/search/presentation/state/search_state.dart';
import 'package:app/features/search/presentation/widgets/search_labels.dart';
import 'package:app/features/search/presentation/widgets/search_widgets.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Category chips (at least one stays selected).
class CategoriesSection extends ConsumerWidget {
  const CategoriesSection({required this.caps, super.key});

  final Capabilities caps;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final selected = ref.watch(searchDraftProvider.select((q) => q.categories));
    final notifier = ref.read(searchDraftProvider.notifier);
    return FilterSection(
      title: l10n.searchSectionCategories,
      child: ChoiceWrap(
        options: [
          for (final c in caps.categories)
            ChoiceOption(
              label: categoryLabel(l10n, c),
              selected: selected.contains(c),
              onPressed: () => notifier.update(
                (q) => q.copyWith(
                  categories: toggleKeepingOne(
                    q.categories.isEmpty
                        ? caps.defaultCategories
                        : q.categories,
                    c,
                    caps.categories,
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }
}

/// Content ratings. Ratings the user cannot use (no API key, or turned off in the provider's
/// settings) stay visible but disabled, with the reason and a link to the provider settings.
class ContentSection extends ConsumerWidget {
  const ContentSection({required this.info, super.key});

  final ProviderInfo info;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final caps = info.descriptor.capabilities;
    final name = info.descriptor.displayName;
    final settings = ref
        .watch(providerSettingsProvider(info.descriptor.id))
        .value;
    final selected = ref.watch(searchDraftProvider.select((q) => q.ratings));
    final notifier = ref.read(searchDraftProvider.notifier);

    final availability = {
      for (final r in caps.ratings)
        r.rating: ratingAvailability(
          r,
          hasCredential: info.hasCredential,
          settings: settings,
        ),
    };
    final order = [for (final r in caps.ratings) r.rating];
    final needsKey = availability.containsValue(RatingAvailability.needsKey);
    final disabledInSettings = availability.containsValue(
      RatingAvailability.disabledInSettings,
    );

    Widget settingsLink() => Align(
      alignment: AlignmentDirectional.centerStart,
      child: MorphButton.text(
        onPressed: () =>
            context.push(Routes.providerSettings(info.descriptor.id)),
        child: Text(l10n.searchOpenProviderSettings),
      ),
    );

    return FilterSection(
      title: l10n.searchSectionContent,
      note: needsKey || disabledInSettings
          ? NoteBanner(
              text: needsKey
                  ? l10n.searchRatingNeedsKey(name)
                  : l10n.searchRatingDisabledInSettings(name),
              action: settingsLink(),
            )
          : null,
      child: ChoiceWrap(
        options: [
          for (final r in caps.ratings)
            ChoiceOption(
              label: ratingLabel(l10n, r.rating),
              selected:
                  availability[r.rating] == RatingAvailability.available &&
                  selected.contains(r.rating),
              onPressed: availability[r.rating] == RatingAvailability.available
                  ? () => notifier.update(
                      (q) => q.copyWith(
                        ratings: toggleKeepingOne(q.ratings, r.rating, order),
                      ),
                    )
                  : null,
            ),
        ],
      ),
    );
  }
}

/// Sort chips from the provider's declared sorts; period only for the toplist; order only when
/// the provider supports it.
class SortSection extends ConsumerWidget {
  const SortSection({required this.caps, super.key});

  final Capabilities caps;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final sort = ref.watch(searchDraftProvider.select((q) => q.sort));
    final range = ref.watch(searchDraftProvider.select((q) => q.timeRange));
    final order = ref.watch(searchDraftProvider.select((q) => q.order));
    final notifier = ref.read(searchDraftProvider.notifier);
    final showRange = sort == SortKey.toplist && caps.timeRanges.isNotEmpty;
    final effectiveRange = range ?? caps.defaultTimeRange;

    return FilterSection(
      title: l10n.searchSectionSort,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          ChoiceWrap(
            options: [
              for (final s in caps.sorts)
                ChoiceOption(
                  label: sortLabel(l10n, s),
                  selected: sort == s,
                  onPressed: () => notifier.update(
                    (q) => q.copyWith(
                      sort: s,
                      timeRange: () => s == SortKey.toplist
                          ? (q.timeRange ?? caps.defaultTimeRange)
                          : null,
                    ),
                  ),
                ),
            ],
          ),
          if (showRange) ...[
            SubLabel(l10n.searchTimeRangeLabel),
            ChoiceWrap(
              options: [
                for (final t in caps.timeRanges)
                  ChoiceOption(
                    label: timeRangeLabel(l10n, t),
                    selected: effectiveRange == t,
                    onPressed: () =>
                        notifier.update((q) => q.copyWith(timeRange: () => t)),
                  ),
              ],
            ),
          ],
          if (caps.sortOrder) ...[
            SubLabel(l10n.searchOrderLabel),
            ChoiceWrap(
              options: [
                ChoiceOption(
                  label: l10n.searchOrderDescending,
                  selected: order == SortOrder.descending,
                  onPressed: () => notifier.update(
                    (q) => q.copyWith(order: SortOrder.descending),
                  ),
                ),
                ChoiceOption(
                  label: l10n.searchOrderAscending,
                  selected: order == SortOrder.ascending,
                  onPressed: () => notifier.update(
                    (q) => q.copyWith(order: SortOrder.ascending),
                  ),
                ),
              ],
            ),
          ],
        ],
      ),
    );
  }
}
