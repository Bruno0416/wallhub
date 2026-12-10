import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:material_ui/material_ui.dart'
    show
        BottomSheetThemeData,
        DialogThemeData,
        SnackBarBehavior,
        SnackBarThemeData,
        TextSelectionThemeData,
        Theme,
        ThemeExtension,
        ThemeData,
        ThemeMode;
import 'package:morph_expressive/morph_expressive.dart';

import 'colors.dart';
import 'tokens.g.dart';
import 'typography.dart';

export 'colors.dart' show ExtraColorRoles, appColorScheme;
export 'tokens.g.dart';
export 'typography.dart' show appTextStyle, appTypography;

/// The theme choice stored in settings. `system` follows the device.
enum ThemeModePreference {
  system(ThemeMode.system),
  light(ThemeMode.light),
  dark(ThemeMode.dark);

  const ThemeModePreference(this.themeMode);

  /// The `MaterialApp.themeMode` for this preference.
  final ThemeMode themeMode;

  /// Parses a stored name; unknown or null falls back to [system].
  static ThemeModePreference parse(String? name) =>
      ThemeModePreference.values.firstWhere(
        (ThemeModePreference p) => p.name == name,
        orElse: () => ThemeModePreference.system,
      );
}

/// Builds the app theme from the generated design tokens.
///
/// Wiring (Morph has no `MaterialApp.router` wrapper, so the app installs the
/// pieces itself):
///
/// ```dart
/// MaterialApp.router(
///   theme: AppTheme.light(),
///   darkTheme: AppTheme.dark(),
///   themeMode: preference.themeMode,
///   themeAnimationDuration: AppTheme.themeAnimationDuration,
///   themeAnimationCurve: AppTheme.themeAnimationCurve,
///   builder: AppTheme.builder,
///   routerConfig: router,
/// )
/// ```
abstract final class AppTheme {
  const AppTheme._();

  /// Duration and curve for the light/dark cross-fade (tokens `short4`, `standard`).
  static const Duration themeAnimationDuration = MotionDurations.short4;
  static const Curve themeAnimationCurve = MotionEasings.standard;

  /// Morph theme data (colour scheme, typography, component themes).
  static MorphThemeData morphData(Brightness brightness) =>
      brightness == Brightness.dark ? _morphDark : _morphLight;

  static final MorphThemeData _morphLight = _buildMorph(Brightness.light);
  static final MorphThemeData _morphDark = _buildMorph(Brightness.dark);
  static final ThemeData _materialLight = _material(Brightness.light);
  static final ThemeData _materialDark = _material(Brightness.dark);

  static MorphThemeData _buildMorph(Brightness brightness) {
    return MorphThemeData(
      colorScheme: appColorScheme(brightness),
      typography: appTypography(),
    );
  }

  /// `MaterialApp.theme`.
  static ThemeData light() => _materialLight;

  /// `MaterialApp.darkTheme`.
  static ThemeData dark() => _materialDark;

  /// `MaterialApp.builder`: installs [MorphTheme] for the active brightness.
  ///
  /// The brightness comes from the resolved Material theme, so it follows
  /// `themeMode` and the platform setting without a second source of truth.
  ///
  /// [MorphTheme] replaces the Material `Theme` of its subtree with
  /// `MorphThemeData.toThemeData()` (morph_resolved_theme.dart), which would
  /// drop the host-widget styling of [light] and [dark] (snackbar, dialog, bottom
  /// sheet, scaffold colour, text selection). The app `Theme` is therefore
  /// re-installed just inside the Morph theme.
  ///
  /// It also declares the default system bar style for the theme. Screens that
  /// draw under the status bar (the wallpaper viewer) override it with their own
  /// region; without this default their style would stay after they close.
  static Widget builder(BuildContext context, Widget? child) {
    final Brightness brightness = Theme.of(context).brightness;
    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: systemUiStyle(brightness),
      child: MorphTheme(
        data: morphData(brightness),
        child: Theme(
          data: brightness == Brightness.dark ? _materialDark : _materialLight,
          child: child ?? const SizedBox.shrink(),
        ),
      ),
    );
  }

  /// Transparent system bars with icons that contrast with the theme surface.
  static SystemUiOverlayStyle systemUiStyle(Brightness brightness) {
    final base = brightness == Brightness.dark
        ? SystemUiOverlayStyle.light
        : SystemUiOverlayStyle.dark;
    return base.copyWith(
      statusBarColor: const Color(0x00000000),
      systemNavigationBarColor: const Color(0x00000000),
      systemNavigationBarContrastEnforced: false,
    );
  }

  /// True when the user (or the platform) asked for reduced motion.
  ///
  /// Delegates to Morph's policy, which combines `MediaQuery.disableAnimations`
  /// and the platform accessibility features (morph_motion_scope.dart).
  static bool reduceMotionOf(BuildContext context) =>
      MorphMotion.reduceMotionOf(context);

  /// [duration], or [Duration.zero] when motion is reduced.
  static Duration durationOf(BuildContext context, Duration duration) =>
      MorphMotion.durationOf(context, duration);

  static ThemeData _material(Brightness brightness) {
    final MorphThemeData morph = morphData(brightness);
    final MorphColorScheme c = morph.colorScheme;
    final ColorTokens tokens = brightness == Brightness.dark
        ? darkColorTokens
        : lightColorTokens;
    return morph.toThemeData().copyWith(
      scaffoldBackgroundColor: c.surface,
      canvasColor: c.surface,
      dividerColor: c.outlineVariant,
      extensions: <ThemeExtension<dynamic>>[ExtraColorRoles.fromTokens(tokens)],
      textSelectionTheme: TextSelectionThemeData(
        cursorColor: c.primary,
        selectionHandleColor: c.primary,
      ),
      snackBarTheme: SnackBarThemeData(
        behavior: SnackBarBehavior.floating,
        backgroundColor: c.inverseSurface,
        contentTextStyle: morph.typeScale.bodyMedium.copyWith(
          color: c.onInverseSurface,
        ),
        actionTextColor: c.inversePrimary,
        disabledActionTextColor: c.onInverseSurface.withValues(
          alpha: OpacityTokens.disabledContent,
        ),
        closeIconColor: c.onInverseSurface,
        elevation: ElevationTokens.level3,
        shape: const RoundedRectangleBorder(
          borderRadius: BorderRadius.all(
            Radius.circular(ShapeTokens.extraSmall),
          ),
        ),
      ),
      dialogTheme: DialogThemeData(
        backgroundColor: c.surfaceContainerHigh,
        surfaceTintColor: const Color(0x00000000),
        elevation: ElevationTokens.level3,
        shape: const RoundedRectangleBorder(
          borderRadius: BorderRadius.all(
            Radius.circular(ComponentTokens.dialogRadius),
          ),
        ),
        titleTextStyle: morph.typeScale.headlineSmall.copyWith(
          color: c.onSurface,
        ),
        contentTextStyle: morph.typeScale.bodyMedium.copyWith(
          color: c.onSurfaceVariant,
        ),
      ),
      bottomSheetTheme: BottomSheetThemeData(
        backgroundColor: c.surfaceContainerLow,
        modalBackgroundColor: c.surfaceContainerLow,
        surfaceTintColor: const Color(0x00000000),
        elevation: ElevationTokens.level1,
        modalElevation: ElevationTokens.level1,
        modalBarrierColor: c.scrim.withValues(alpha: OpacityTokens.scrimModal),
        shape: const RoundedRectangleBorder(
          borderRadius: BorderRadius.vertical(
            top: Radius.circular(ComponentTokens.bottomSheetTopRadius),
          ),
        ),
      ),
    );
  }
}
