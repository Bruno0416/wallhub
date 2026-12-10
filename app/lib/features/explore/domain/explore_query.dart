import 'package:app/core/bridge/generated/api/mirror.dart';

/// Pure edits of a [SearchQuery] used by the Explore quick chips. Kept free of widgets so the
/// rules (what each chip changes) are unit-testable.
extension ExploreQueryEdit on SearchQuery {
  /// Copy with the given fields replaced. Nullable fields use a callback so `() => null` clears.
  SearchQuery edit({
    String? text,
    List<WallpaperCategory>? categories,
    SortKey? sort,
    TimeRange? Function()? timeRange,
    String? Function()? seed,
    Resolution? Function()? minResolution,
    OrientationFilter? orientation,
    int? Function()? color,
    FitFilter? Function()? fit,
  }) => SearchQuery(
    text: text ?? this.text,
    requiredTags: requiredTags,
    excludedTags: excludedTags,
    uploader: uploader,
    tagId: tagId,
    similarTo: similarTo,
    fileType: fileType,
    categories: categories ?? this.categories,
    ratings: ratings,
    sort: sort ?? this.sort,
    order: order,
    timeRange: timeRange != null ? timeRange() : this.timeRange,
    seed: seed != null ? seed() : this.seed,
    minResolution: minResolution != null ? minResolution() : this.minResolution,
    exactResolutions: exactResolutions,
    ratios: ratios,
    orientation: orientation ?? this.orientation,
    color: color != null ? color() : this.color,
    fit: fit != null ? fit() : this.fit,
  );

  /// Applies a sort. The top list needs a time range; other sorts do not use one.
  SearchQuery withSort(SortKey next, Capabilities caps, {TimeRange? range}) =>
      edit(
        sort: next,
        timeRange: () => next == SortKey.toplist
            ? (range ?? timeRange ?? caps.defaultTimeRange)
            : null,
        seed: () => null,
      );

  /// Toggles a category; the last selected one cannot be deselected.
  SearchQuery withCategoryToggled(WallpaperCategory category) {
    final selected = categories.contains(category);
    if (selected && categories.length == 1) return this;
    return edit(
      categories: selected
          ? [
              for (final c in categories)
                if (c != category) c,
            ]
          : [...categories, category],
    );
  }

  /// "Fit my screen": local fit filter for the device plus a native minimum-resolution query
  /// when the provider supports it. Turning it off removes both (a minimum resolution the user
  /// chose elsewhere is kept).
  SearchQuery withFitMyScreen(
    bool enabled,
    ScreenSpec screen,
    Capabilities caps,
  ) {
    if (enabled) {
      return edit(
        fit: () => FitFilter(
          screen: screen,
          maxClass: FitClass.compatible,
          allowUpscaling: false,
        ),
        minResolution: caps.minResolution
            ? () => Resolution(width: screen.widthPx, height: screen.heightPx)
            : null,
      );
    }
    final min = minResolution;
    final fitMin =
        min != null &&
        fit != null &&
        min.width == fit!.screen.widthPx &&
        min.height == fit!.screen.heightPx;
    return edit(fit: () => null, minResolution: fitMin ? () => null : null);
  }

  /// Minimum resolution set by something other than "Fit my screen" (shown as its own chip).
  Resolution? get standaloneMinResolution {
    final min = minResolution;
    if (min == null) return null;
    final f = fit;
    if (f != null &&
        min.width == f.screen.widthPx &&
        min.height == f.screen.heightPx) {
      return null;
    }
    return min;
  }
}

/// `#RRGGBB` for a colour stored as `0xRRGGBB`.
String hexOfColor(int rgb) =>
    '#${(rgb & 0xFFFFFF).toRadixString(16).padLeft(6, '0').toUpperCase()}';
