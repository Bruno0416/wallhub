import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/l10n/app_localizations.dart';

/// Descriptive title from provider data only: the first tags once the detail loaded, otherwise
/// the resolution. Never a made-up name.
String detailTitle(
  AppLocalizations l10n,
  WallpaperSummary summary,
  List<Tag>? tags,
) {
  final names = <String>[
    for (final tag in tags ?? const <Tag>[])
      if (tag.name.trim().isNotEmpty) tag.name.trim(),
  ].take(3).toList();
  if (names.isNotEmpty) return names.join(' · ');
  return l10n.detailTitleSize(summary.width, summary.height);
}

String categoryLabel(AppLocalizations l10n, WallpaperCategory category) =>
    switch (category) {
      WallpaperCategory.general => l10n.detailCategoryGeneral,
      WallpaperCategory.anime => l10n.detailCategoryAnime,
      WallpaperCategory.people => l10n.detailCategoryPeople,
    };

String ratingLabel(AppLocalizations l10n, ContentRating rating) =>
    switch (rating) {
      ContentRating.safe => l10n.detailRatingSafe,
      ContentRating.sketchy => l10n.detailRatingSketchy,
      ContentRating.restricted => l10n.detailRatingRestricted,
    };

String fitClassLabel(AppLocalizations l10n, FitClass fitClass) =>
    switch (fitClass) {
      FitClass.perfect => l10n.detailFitPerfect,
      FitClass.excellent => l10n.detailFitExcellent,
      FitClass.compatible => l10n.detailFitCompatible,
      FitClass.flexible => l10n.detailFitFlexible,
      FitClass.any => l10n.detailFitAny,
    };
