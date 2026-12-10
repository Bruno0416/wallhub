import 'package:flutter/widgets.dart' show IconData;
import 'package:flutter_test/flutter_test.dart';
import 'package:app/shared/widgets/app_icons.dart';

void main() {
  test('every icon has a line and a filled glyph from fluent_icons_kit', () {
    for (final AppIcon icon in AppIcons.all) {
      expect(icon.regular.fontFamily, 'FluentKitLine');
      expect(icon.filled.fontFamily, 'FluentKitFilled');
      expect(icon.regular.fontPackage, 'fluent_icons_kit');
      expect(icon.filled.fontPackage, 'fluent_icons_kit');
    }
  });

  test('concept icons are all distinct', () {
    final Set<int> codes = AppIcons.all
        .map((AppIcon i) => i.regular.codePoint)
        .toSet();
    expect(codes.length, AppIcons.all.length);
  });

  test('required concepts exist', () {
    final List<AppIcon> required = <AppIcon>[
      AppIcons.explore,
      AppIcons.library,
      AppIcons.colors,
      AppIcons.search,
      AppIcons.filter,
      AppIcons.menu,
      AppIcons.settings,
      AppIcons.info,
      AppIcons.favorite,
      AppIcons.folder,
      AppIcons.download,
      AppIcons.share,
      AppIcons.openExternal,
      AppIcons.back,
      AppIcons.close,
      AppIcons.check,
      AppIcons.history,
      AppIcons.delete,
      AppIcons.edit,
      AppIcons.add,
      AppIcons.sort,
      AppIcons.gridDensity,
      AppIcons.theme,
      AppIcons.language,
      AppIcons.key,
      AppIcons.storage,
      AppIcons.warning,
      AppIcons.error,
      AppIcons.wifiOff,
    ];
    expect(required, everyElement(isA<AppIcon>()));
    expect(required.length, 29);
  });

  test('resolve picks filled when selected, regular otherwise', () {
    final AppIcon heart = AppIcons.favorite;
    expect(heart.resolve(selected: true), heart.filled);
    expect(heart.resolve(selected: false), heart.regular);
    final IconData a = heart.regular;
    final IconData b = heart.filled;
    expect(a.codePoint == b.codePoint && a.fontFamily == b.fontFamily, isFalse);
  });
}
