import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/feed/domain/search_query_copy.dart';

/// Why a content rating can or cannot be chosen.
enum RatingAvailability { available, needsKey, disabledInSettings }

RatingAvailability ratingAvailability(
  RatingCapability capability, {
  required bool hasCredential,
  required ProviderSettings? settings,
}) {
  if (capability.requiresAuth && !hasCredential) {
    return RatingAvailability.needsKey;
  }
  if (capability.rating != ContentRating.safe &&
      settings != null &&
      !settings.enabledRatings.contains(capability.rating)) {
    return RatingAvailability.disabledInSettings;
  }
  return RatingAvailability.available;
}

/// Drops values the provider cannot honour so an applied query is always valid.
SearchQuery normaliseQuery(
  SearchQuery query,
  Capabilities caps, {
  required Set<ContentRating> availableRatings,
}) {
  final categories = query.categories
      .where(caps.categories.contains)
      .toList(growable: false);
  final ratings = query.ratings
      .where(availableRatings.contains)
      .toList(growable: false);
  final toplist = query.sort == SortKey.toplist && caps.timeRanges.isNotEmpty;
  String? clean(String? v) {
    final t = v?.trim();
    return t == null || t.isEmpty ? null : t;
  }

  return query.copyWith(
    text: query.text.trim(),
    categories: categories.isEmpty ? caps.defaultCategories : categories,
    ratings: ratings.isEmpty ? const [ContentRating.safe] : ratings,
    order: caps.sortOrder ? query.order : SortOrder.descending,
    timeRange: () =>
        toplist ? (query.timeRange ?? caps.defaultTimeRange) : null,
    uploader: () => caps.uploaderFilter ? clean(query.uploader) : null,
  );
}
