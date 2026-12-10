import 'package:flutter/widgets.dart' show IconData;
import 'package:morph_expressive/morph_expressive.dart' show FluentIcons;

/// One concept drawn in Fluent System Icons: the outlined (`line`) glyph and
/// the `filled` glyph.
///
/// Rule (design/system/iconography/README.md): active or selected state uses
/// [filled], inactive uses [regular]. Several glyphs (search, filter, sort,
/// download, history, open) have no visibly different filled drawing; for those
/// the selection is shown by the component container and colour, not by the
/// icon.
class AppIcon {
  const AppIcon(this.regular, this.filled);

  /// Outlined glyph (`FluentIcons.line`).
  final IconData regular;

  /// Filled glyph (`FluentIcons.filled`).
  final IconData filled;

  /// [filled] when [selected], otherwise [regular].
  IconData resolve({required bool selected}) => selected ? filled : regular;
}

/// The single place that names the Fluent icons the app uses.
///
/// Feature code never touches `FluentIcons` or codepoints directly. Names were
/// checked against fluent_icons_kit 0.1.2 (both `line` and `filled` exist for
/// every entry).
abstract final class AppIcons {
  const AppIcons._();

  // Destinations and navigation.
  static final AppIcon explore = AppIcon(
    FluentIcons.line.compass_northwest,
    FluentIcons.filled.compass_northwest,
  );
  static final AppIcon library = AppIcon(
    FluentIcons.line.image_multiple,
    FluentIcons.filled.image_multiple,
  );
  static final AppIcon colors = AppIcon(
    FluentIcons.line.color,
    FluentIcons.filled.color,
  );
  static final AppIcon provider = AppIcon(
    FluentIcons.line.globe,
    FluentIcons.filled.globe,
  );
  static final AppIcon menu = AppIcon(
    FluentIcons.line.line_horizontal_3,
    FluentIcons.filled.line_horizontal_3,
  );
  static final AppIcon back = AppIcon(
    FluentIcons.line.arrow_left,
    FluentIcons.filled.arrow_left,
  );
  static final AppIcon chevronRight = AppIcon(
    FluentIcons.line.chevron_right,
    FluentIcons.filled.chevron_right,
  );
  static final AppIcon more = AppIcon(
    FluentIcons.line.more_vertical,
    FluentIcons.filled.more_vertical,
  );

  // Search, filter and ordering.
  static final AppIcon search = AppIcon(
    FluentIcons.line.search,
    FluentIcons.filled.search,
  );
  static final AppIcon filter = AppIcon(
    FluentIcons.line.filter,
    FluentIcons.filled.filter,
  );
  static final AppIcon sort = AppIcon(
    FluentIcons.line.arrow_sort,
    FluentIcons.filled.arrow_sort,
  );
  static final AppIcon gridDensity = AppIcon(
    FluentIcons.line.grid,
    FluentIcons.filled.grid,
  );

  // Library.
  static final AppIcon favorite = AppIcon(
    FluentIcons.line.heart,
    FluentIcons.filled.heart,
  );
  static final AppIcon folder = AppIcon(
    FluentIcons.line.folder,
    FluentIcons.filled.folder,
  );
  static final AppIcon folderOpen = AppIcon(
    FluentIcons.line.folder_open,
    FluentIcons.filled.folder_open,
  );
  static final AppIcon download = AppIcon(
    FluentIcons.line.arrow_download,
    FluentIcons.filled.arrow_download,
  );
  static final AppIcon history = AppIcon(
    FluentIcons.line.history,
    FluentIcons.filled.history,
  );

  // Actions.
  static final AppIcon share = AppIcon(
    FluentIcons.line.share,
    FluentIcons.filled.share,
  );
  static final AppIcon openExternal = AppIcon(
    FluentIcons.line.open,
    FluentIcons.filled.open,
  );
  static final AppIcon add = AppIcon(
    FluentIcons.line.add,
    FluentIcons.filled.add,
  );
  static final AppIcon edit = AppIcon(
    FluentIcons.line.edit,
    FluentIcons.filled.edit,
  );
  static final AppIcon delete = AppIcon(
    FluentIcons.line.delete,
    FluentIcons.filled.delete,
  );
  static final AppIcon close = AppIcon(
    FluentIcons.line.dismiss,
    FluentIcons.filled.dismiss,
  );
  static final AppIcon check = AppIcon(
    FluentIcons.line.checkmark,
    FluentIcons.filled.checkmark,
  );
  static final AppIcon refresh = AppIcon(
    FluentIcons.line.arrow_clockwise,
    FluentIcons.filled.arrow_clockwise,
  );

  // Settings.
  static final AppIcon settings = AppIcon(
    FluentIcons.line.settings,
    FluentIcons.filled.settings,
  );
  static final AppIcon theme = AppIcon(
    FluentIcons.line.dark_theme,
    FluentIcons.filled.dark_theme,
  );
  static final AppIcon language = AppIcon(
    FluentIcons.line.local_language,
    FluentIcons.filled.local_language,
  );
  static final AppIcon key = AppIcon(
    FluentIcons.line.key,
    FluentIcons.filled.key,
  );
  static final AppIcon storage = AppIcon(
    FluentIcons.line.storage,
    FluentIcons.filled.storage,
  );
  static final AppIcon info = AppIcon(
    FluentIcons.line.info,
    FluentIcons.filled.info,
  );

  // Status.
  static final AppIcon warning = AppIcon(
    FluentIcons.line.warning,
    FluentIcons.filled.warning,
  );
  static final AppIcon error = AppIcon(
    FluentIcons.line.error_circle,
    FluentIcons.filled.error_circle,
  );
  static final AppIcon wifiOff = AppIcon(
    FluentIcons.line.wifi_off,
    FluentIcons.filled.wifi_off,
  );

  /// Every icon above, for tests and galleries.
  static List<AppIcon> get all => <AppIcon>[
    explore, library, colors, provider, menu, back, chevronRight, more, //
    search, filter, sort, gridDensity, favorite, folder, folderOpen, //
    download, history, share, openExternal, add, edit, delete, close, //
    check, refresh, settings, theme, language, key, storage, info, //
    warning, error, wifiOff,
  ];
}
