import 'dart:typed_data';

import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/explore/domain/explore_query.dart';
import 'package:flutter_test/flutter_test.dart';

final _caps = Capabilities(
  textSearch: true,
  tagFilters: true,
  uploaderFilter: true,
  tagIdFilter: true,
  similar: true,
  fileTypes: [],
  categories: [WallpaperCategory.general, WallpaperCategory.anime],
  defaultCategories: [WallpaperCategory.general, WallpaperCategory.anime],
  ratings: [],
  sorts: [SortKey.dateAdded, SortKey.toplist],
  defaultSort: SortKey.dateAdded,
  sortOrder: true,
  timeRanges: [TimeRange.week, TimeRange.month],
  defaultTimeRange: TimeRange.month,
  seededRandom: true,
  minResolution: true,
  exactResolutions: true,
  ratios: true,
  orientation: FilterSupport.native,
  colorPalette: Uint32List(0),
  fitScreen: FilterSupport.localRefinement,
  pagination: PaginationKind.page,
  pageSize: 24,
);

const _query = SearchQuery(
  text: 'forest',
  requiredTags: [],
  excludedTags: [],
  categories: [WallpaperCategory.general],
  ratings: [ContentRating.safe],
  sort: SortKey.dateAdded,
  order: SortOrder.descending,
  exactResolutions: [],
  ratios: [],
  orientation: OrientationFilter.any,
);

void main() {
  test('edit keeps untouched fields and clears nullable ones', () {
    final q = _query.edit(color: () => 0xFF0000).edit(color: () => null);
    expect(q.color, isNull);
    expect(q.text, 'forest');
    expect(_query.edit(text: '').text, '');
  });

  test('toplist gets a time range, other sorts drop it', () {
    final top = _query.withSort(SortKey.toplist, _caps);
    expect(top.timeRange, TimeRange.month);
    expect(
      top.withSort(SortKey.toplist, _caps, range: TimeRange.week).timeRange,
      TimeRange.week,
    );
    expect(top.withSort(SortKey.dateAdded, _caps).timeRange, isNull);
  });

  test('last category cannot be deselected, others toggle', () {
    expect(_query.withCategoryToggled(WallpaperCategory.general).categories, [
      WallpaperCategory.general,
    ]);
    final both = _query.withCategoryToggled(WallpaperCategory.anime);
    expect(both.categories, [
      WallpaperCategory.general,
      WallpaperCategory.anime,
    ]);
    expect(both.withCategoryToggled(WallpaperCategory.general).categories, [
      WallpaperCategory.anime,
    ]);
  });

  test(
    'fit my screen sets the filter and minimum resolution, off removes both',
    () {
      const screen = ScreenSpec(widthPx: 1080, heightPx: 2400);
      final on = _query.withFitMyScreen(true, screen, _caps);
      expect(on.fit?.screen, screen);
      expect(on.fit?.maxClass, FitClass.compatible);
      expect(on.fit?.allowUpscaling, isFalse);
      expect(on.minResolution, const Resolution(width: 1080, height: 2400));
      expect(on.standaloneMinResolution, isNull);
      final off = on.withFitMyScreen(false, screen, _caps);
      expect(off.fit, isNull);
      expect(off.minResolution, isNull);
    },
  );

  test('a minimum resolution chosen elsewhere survives turning fit off', () {
    const screen = ScreenSpec(widthPx: 1080, heightPx: 2400);
    final q = _query
        .edit(minResolution: () => const Resolution(width: 2560, height: 1440))
        .withFitMyScreen(true, screen, _caps)
        .withFitMyScreen(false, screen, _caps);
    expect(q.minResolution, isNull);
    final kept = _query.edit(
      minResolution: () => const Resolution(width: 2560, height: 1440),
    );
    expect(
      kept.standaloneMinResolution,
      const Resolution(width: 2560, height: 1440),
    );
  });

  test('hexOfColor', () => expect(hexOfColor(0xec679c), '#EC679C'));
}
