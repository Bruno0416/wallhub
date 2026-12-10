import 'package:app/l10n/app_localizations.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Localised labels for the bridge enums shown on the Search screen. Provider tag names are never
/// translated; these are only generic option names.
String categoryLabel(AppLocalizations l10n, WallpaperCategory c) => switch (c) {
  WallpaperCategory.general => l10n.searchCategoryGeneral,
  WallpaperCategory.anime => l10n.searchCategoryAnime,
  WallpaperCategory.people => l10n.searchCategoryPeople,
};

String ratingLabel(AppLocalizations l10n, ContentRating r) => switch (r) {
  ContentRating.safe => l10n.searchRatingSafe,
  ContentRating.sketchy => l10n.searchRatingSketchy,
  ContentRating.restricted => l10n.searchRatingRestricted,
};

String sortLabel(AppLocalizations l10n, SortKey s) => switch (s) {
  SortKey.dateAdded => l10n.searchSortDateAdded,
  SortKey.relevance => l10n.searchSortRelevance,
  SortKey.random => l10n.searchSortRandom,
  SortKey.views => l10n.searchSortViews,
  SortKey.favorites => l10n.searchSortFavorites,
  SortKey.toplist => l10n.searchSortToplist,
};

String timeRangeLabel(AppLocalizations l10n, TimeRange t) => switch (t) {
  TimeRange.day => l10n.searchRangeDay,
  TimeRange.threeDays => l10n.searchRangeThreeDays,
  TimeRange.week => l10n.searchRangeWeek,
  TimeRange.month => l10n.searchRangeMonth,
  TimeRange.threeMonths => l10n.searchRangeThreeMonths,
  TimeRange.sixMonths => l10n.searchRangeSixMonths,
  TimeRange.year => l10n.searchRangeYear,
};

String orientationLabel(AppLocalizations l10n, OrientationFilter o) =>
    switch (o) {
      OrientationFilter.any => l10n.searchOrientationAny,
      OrientationFilter.portrait => l10n.searchOrientationPortrait,
      OrientationFilter.landscape => l10n.searchOrientationLandscape,
      OrientationFilter.square => l10n.searchOrientationSquare,
    };

/// Fit classes, explained by how much of the image is cropped to fill the screen.
String fitClassLabel(AppLocalizations l10n, FitClass c) => switch (c) {
  FitClass.perfect => l10n.searchFitPerfect,
  FitClass.excellent => l10n.searchFitExcellent,
  FitClass.compatible => l10n.searchFitCompatible,
  FitClass.flexible => l10n.searchFitFlexible,
  FitClass.any => l10n.searchFitAny,
};

String resolutionText(int width, int height) => '$width×$height';
