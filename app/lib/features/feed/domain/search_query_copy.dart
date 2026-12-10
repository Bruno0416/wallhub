import 'package:app/core/bridge/generated/api/mirror.dart';

/// `copyWith` for the bridge [SearchQuery] (a generated class has none). Nullable fields use a
/// closure so `() => null` can clear them.
extension SearchQueryCopy on SearchQuery {
  SearchQuery copyWith({
    String? text,
    List<String>? requiredTags,
    List<String>? excludedTags,
    String? Function()? uploader,
    String? Function()? tagId,
    String? Function()? similarTo,
    FileType? Function()? fileType,
    List<WallpaperCategory>? categories,
    List<ContentRating>? ratings,
    SortKey? sort,
    SortOrder? order,
    TimeRange? Function()? timeRange,
    String? Function()? seed,
    Resolution? Function()? minResolution,
    List<Resolution>? exactResolutions,
    List<AspectRatioSpec>? ratios,
    OrientationFilter? orientation,
    int? Function()? color,
    FitFilter? Function()? fit,
  }) => SearchQuery(
    text: text ?? this.text,
    requiredTags: requiredTags ?? this.requiredTags,
    excludedTags: excludedTags ?? this.excludedTags,
    uploader: uploader != null ? uploader() : this.uploader,
    tagId: tagId != null ? tagId() : this.tagId,
    similarTo: similarTo != null ? similarTo() : this.similarTo,
    fileType: fileType != null ? fileType() : this.fileType,
    categories: categories ?? this.categories,
    ratings: ratings ?? this.ratings,
    sort: sort ?? this.sort,
    order: order ?? this.order,
    timeRange: timeRange != null ? timeRange() : this.timeRange,
    seed: seed != null ? seed() : this.seed,
    minResolution: minResolution != null ? minResolution() : this.minResolution,
    exactResolutions: exactResolutions ?? this.exactResolutions,
    ratios: ratios ?? this.ratios,
    orientation: orientation ?? this.orientation,
    color: color != null ? color() : this.color,
    fit: fit != null ? fit() : this.fit,
  );
}
