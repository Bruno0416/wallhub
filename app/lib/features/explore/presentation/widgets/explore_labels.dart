import 'package:app/l10n/app_localizations.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Localised names of provider-declared options. Tags and provider names are never translated.
extension ExploreLabels on AppLocalizations {
  String sortLabel(SortKey sort) => switch (sort) {
    SortKey.dateAdded => sortDateAdded,
    SortKey.relevance => sortRelevance,
    SortKey.random => sortRandom,
    SortKey.views => sortViews,
    SortKey.favorites => sortFavorites,
    SortKey.toplist => sortToplist,
  };

  String timeRangeLabel(TimeRange range) => switch (range) {
    TimeRange.day => timeRangeDay,
    TimeRange.threeDays => timeRangeThreeDays,
    TimeRange.week => timeRangeWeek,
    TimeRange.month => timeRangeMonth,
    TimeRange.threeMonths => timeRangeThreeMonths,
    TimeRange.sixMonths => timeRangeSixMonths,
    TimeRange.year => timeRangeYear,
  };

  String categoryLabel(WallpaperCategory category) => switch (category) {
    WallpaperCategory.general => categoryGeneral,
    WallpaperCategory.anime => categoryAnime,
    WallpaperCategory.people => categoryPeople,
  };

  String orientationLabel(OrientationFilter orientation) =>
      switch (orientation) {
        OrientationFilter.any => orientationAny,
        OrientationFilter.portrait => orientationPortrait,
        OrientationFilter.landscape => orientationLandscape,
        OrientationFilter.square => orientationSquare,
      };
}
