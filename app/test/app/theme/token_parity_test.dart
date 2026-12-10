// Parity between design/system/tokens/wallhub.tokens.json (single source of
// truth), the generated Dart constants and the theme the app actually builds.
//
// The JSON is read and its DTCG aliases resolved here with an independent
// resolver (not the Python generator), so a hand edit of a Dart value, a stale
// generated file or a missing role fails this test.
import 'dart:convert';
import 'dart:io';
import 'dart:ui' show Color;

import 'package:flutter/widgets.dart' show Brightness;
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart' show ColorScheme;
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/theme/theme.dart';

// ---------------------------------------------------------------- JSON side

late Map<String, dynamic> _root;

Object? _lookup(String path) {
  Object? node = _root;
  for (final String part in path.split('.')) {
    if (node is! Map<String, dynamic> || !node.containsKey(part)) {
      throw StateError('missing token path: $path');
    }
    node = node[part];
  }
  return node;
}

/// Resolves a token node (or raw value) following `{alias}` references.
Object? _resolve(Object? node, [Set<String> seen = const <String>{}]) {
  final Object? value =
      node is Map<String, dynamic> && node.containsKey(r'$value')
      ? node[r'$value']
      : node;
  if (value is String && value.startsWith('{') && value.endsWith('}')) {
    final String ref = value.substring(1, value.length - 1);
    if (seen.contains(ref)) {
      throw StateError('alias cycle at $ref');
    }
    return _resolve(_lookup(ref), <String>{...seen, ref});
  }
  return value;
}

Object? _get(String path) => _resolve(_lookup(path));

int _argb(String path) {
  final Object? v = _get(path);
  if (v is! String || !RegExp(r'^#[0-9A-Fa-f]{6}$').hasMatch(v)) {
    throw StateError('$path is not #RRGGBB: $v');
  }
  return 0xFF000000 | int.parse(v.substring(1), radix: 16);
}

double _px(String path) {
  final Object? v = _get(path);
  if (v is num) {
    return v.toDouble();
  }
  final RegExpMatch? m = RegExp(r'^(-?[\d.]+)px$').firstMatch('$v');
  if (m == null) {
    throw StateError('$path is not a dimension: $v');
  }
  return double.parse(m.group(1)!);
}

int _ms(String path) =>
    int.parse(RegExp(r'^(\d+)ms$').firstMatch('${_get(path)}')!.group(1)!);

Iterable<String> _roleKeys(String mode) =>
    (_lookup('color.$mode') as Map<String, dynamic>).entries
        .where(
          (MapEntry<String, dynamic> e) =>
              !e.key.startsWith(r'$') &&
              e.key != 'extension' &&
              e.value is Map<String, dynamic> &&
              (e.value as Map<String, dynamic>).containsKey(r'$value'),
        )
        .map((MapEntry<String, dynamic> e) => e.key);

// ---------------------------------------------------------------- Dart side

Map<String, Color> _morphRoles(MorphColorScheme s) => <String, Color>{
  'primary': s.primary,
  'onPrimary': s.onPrimary,
  'primaryContainer': s.primaryContainer,
  'onPrimaryContainer': s.onPrimaryContainer,
  'secondary': s.secondary,
  'onSecondary': s.onSecondary,
  'secondaryContainer': s.secondaryContainer,
  'onSecondaryContainer': s.onSecondaryContainer,
  'tertiary': s.tertiary,
  'onTertiary': s.onTertiary,
  'tertiaryContainer': s.tertiaryContainer,
  'onTertiaryContainer': s.onTertiaryContainer,
  'error': s.error,
  'onError': s.onError,
  'errorContainer': s.errorContainer,
  'onErrorContainer': s.onErrorContainer,
  'surface': s.surface,
  'onSurface': s.onSurface,
  'onSurfaceVariant': s.onSurfaceVariant,
  'surfaceContainerLowest': s.surfaceContainerLowest,
  'surfaceContainerLow': s.surfaceContainerLow,
  'surfaceContainer': s.surfaceContainer,
  'surfaceContainerHigh': s.surfaceContainerHigh,
  'surfaceContainerHighest': s.surfaceContainerHighest,
  'surfaceDim': s.surfaceDim,
  'surfaceBright': s.surfaceBright,
  'inverseSurface': s.inverseSurface,
  'onInverseSurface': s.onInverseSurface,
  'inversePrimary': s.inversePrimary,
  'outline': s.outline,
  'outlineVariant': s.outlineVariant,
  'shadow': s.shadow,
  'scrim': s.scrim,
  'surfaceTint': s.surfaceTint,
  'emphasis': s.emphasis,
  'onEmphasis': s.onEmphasis,
  'info': s.info,
  'success': s.success,
  'warning': s.warning,
  'danger': s.danger,
  'surfaceStrong': s.surfaceStrong,
  'onSurfaceStrong': s.onSurfaceStrong,
  'outlineStrong': s.outlineStrong,
};

/// The subset of roles that exist on the Material [ColorScheme] host theme.
Map<String, Color> _materialRoles(ColorScheme s) => <String, Color>{
  'primary': s.primary,
  'onPrimary': s.onPrimary,
  'primaryContainer': s.primaryContainer,
  'onPrimaryContainer': s.onPrimaryContainer,
  'secondary': s.secondary,
  'onSecondary': s.onSecondary,
  'secondaryContainer': s.secondaryContainer,
  'onSecondaryContainer': s.onSecondaryContainer,
  'tertiary': s.tertiary,
  'onTertiary': s.onTertiary,
  'tertiaryContainer': s.tertiaryContainer,
  'onTertiaryContainer': s.onTertiaryContainer,
  'error': s.error,
  'onError': s.onError,
  'errorContainer': s.errorContainer,
  'onErrorContainer': s.onErrorContainer,
  'surface': s.surface,
  'onSurface': s.onSurface,
  'onSurfaceVariant': s.onSurfaceVariant,
  'surfaceContainerLowest': s.surfaceContainerLowest,
  'surfaceContainerLow': s.surfaceContainerLow,
  'surfaceContainer': s.surfaceContainer,
  'surfaceContainerHigh': s.surfaceContainerHigh,
  'surfaceContainerHighest': s.surfaceContainerHighest,
  'surfaceDim': s.surfaceDim,
  'surfaceBright': s.surfaceBright,
  'inverseSurface': s.inverseSurface,
  'onInverseSurface': s.onInverseSurface,
  'inversePrimary': s.inversePrimary,
  'outline': s.outline,
  'outlineVariant': s.outlineVariant,
  'shadow': s.shadow,
  'scrim': s.scrim,
  'surfaceTint': s.surfaceTint,
};

Map<String, Color> _tokenRoles(ColorTokens t) => <String, Color>{
  ..._morphRoles(
    MorphColorScheme(
      brightness: Brightness.light,
      primary: t.primary,
      onPrimary: t.onPrimary,
      primaryContainer: t.primaryContainer,
      onPrimaryContainer: t.onPrimaryContainer,
      secondary: t.secondary,
      onSecondary: t.onSecondary,
      secondaryContainer: t.secondaryContainer,
      onSecondaryContainer: t.onSecondaryContainer,
      tertiary: t.tertiary,
      onTertiary: t.onTertiary,
      tertiaryContainer: t.tertiaryContainer,
      onTertiaryContainer: t.onTertiaryContainer,
      error: t.error,
      onError: t.onError,
      errorContainer: t.errorContainer,
      onErrorContainer: t.onErrorContainer,
      surface: t.surface,
      onSurface: t.onSurface,
      onSurfaceVariant: t.onSurfaceVariant,
      surfaceContainerLowest: t.surfaceContainerLowest,
      surfaceContainerLow: t.surfaceContainerLow,
      surfaceContainer: t.surfaceContainer,
      surfaceContainerHigh: t.surfaceContainerHigh,
      surfaceContainerHighest: t.surfaceContainerHighest,
      surfaceDim: t.surfaceDim,
      surfaceBright: t.surfaceBright,
      inverseSurface: t.inverseSurface,
      onInverseSurface: t.onInverseSurface,
      inversePrimary: t.inversePrimary,
      outline: t.outline,
      outlineVariant: t.outlineVariant,
      shadow: t.shadow,
      scrim: t.scrim,
      surfaceTint: t.surfaceTint,
      emphasis: t.emphasis,
      onEmphasis: t.onEmphasis,
      info: t.info,
      success: t.success,
      warning: t.warning,
      danger: t.danger,
      surfaceStrong: t.surfaceStrong,
      onSurfaceStrong: t.onSurfaceStrong,
      outlineStrong: t.outlineStrong,
    ),
  ),
};

Map<String, Color> _extraRoles(ExtraColorRoles e) => <String, Color>{
  'successContainer': e.successContainer,
  'onSuccessContainer': e.onSuccessContainer,
  'warningContainer': e.warningContainer,
  'onWarningContainer': e.onWarningContainer,
  'infoContainer': e.infoContainer,
  'onInfoContainer': e.onInfoContainer,
  'onImage': e.onImage,
  'imageScrim': e.imageScrim,
};

Map<String, Color> _tokenExtraRoles(ColorTokens t) => <String, Color>{
  'successContainer': t.successContainer,
  'onSuccessContainer': t.onSuccessContainer,
  'warningContainer': t.warningContainer,
  'onWarningContainer': t.onWarningContainer,
  'infoContainer': t.infoContainer,
  'onInfoContainer': t.onInfoContainer,
  'onImage': t.onImage,
  'imageScrim': t.imageScrim,
};

void main() {
  setUpAll(() {
    final File f = File('../design/system/tokens/wallhub.tokens.json');
    expect(
      f.existsSync(),
      isTrue,
      reason: 'tokens file not found from ${Directory.current.path}',
    );
    _root = jsonDecode(f.readAsStringSync()) as Map<String, dynamic>;
  });

  for (final Brightness b in Brightness.values) {
    final String mode = b.name;

    group('colour roles ($mode)', () {
      test(
        'every colour role in the JSON has a Dart counterpart and vice versa',
        () {
          final Set<String> json = _roleKeys(mode).toSet();
          final Set<String> dart = _morphRoles(appColorScheme(b)).keys.toSet();
          expect(
            json.difference(dart),
            isEmpty,
            reason: 'in JSON, not mapped in Dart',
          );
          expect(
            dart.difference(json),
            isEmpty,
            reason: 'mapped in Dart, not in JSON',
          );
          final Set<String> ext =
              (_lookup('color.$mode.extension') as Map<String, dynamic>).keys
                  .where((String k) => !k.startsWith(r'$'))
                  .toSet();
          expect(ext, _extraRoles(ThemeDataProbe(b).extras).keys.toSet());
        },
      );

      test(
        'Morph scheme used by the theme equals the JSON (ARGB incl. alpha)',
        () {
          final Map<String, Color> actual = _morphRoles(
            AppTheme.morphData(b).colorScheme,
          );
          for (final MapEntry<String, Color> e in actual.entries) {
            expect(
              e.value.toARGB32(),
              _argb('color.$mode.${e.key}'),
              reason: 'color.$mode.${e.key}',
            );
          }
        },
      );

      test('Material ColorScheme used by host widgets equals the JSON', () {
        final ThemeDataProbe probe = ThemeDataProbe(b);
        for (final MapEntry<String, Color> e in _materialRoles(
          probe.scheme,
        ).entries) {
          expect(
            e.value.toARGB32(),
            _argb('color.$mode.${e.key}'),
            reason: e.key,
          );
        }
      });

      test('extension roles in ThemeData equal the JSON', () {
        final ThemeDataProbe probe = ThemeDataProbe(b);
        for (final MapEntry<String, Color> e in _extraRoles(
          probe.extras,
        ).entries) {
          expect(
            e.value.toARGB32(),
            _argb('color.$mode.extension.${e.key}'),
            reason: e.key,
          );
        }
      });

      test('generated constants equal the JSON', () {
        final ColorTokens t = b == Brightness.dark
            ? darkColorTokens
            : lightColorTokens;
        for (final MapEntry<String, Color> e in _tokenRoles(t).entries) {
          expect(
            e.value.toARGB32(),
            _argb('color.$mode.${e.key}'),
            reason: e.key,
          );
        }
        for (final MapEntry<String, Color> e in _tokenExtraRoles(t).entries) {
          expect(
            e.value.toARGB32(),
            _argb('color.$mode.extension.${e.key}'),
            reason: e.key,
          );
        }
      });

      test('no dynamic colour or seed derivation: scheme is the explicit token scheme', () {
        final MorphColorScheme s = AppTheme.morphData(b).colorScheme;
        expect(s.brightness, b);
        expect(s.seedColor, BrandTokens.violet);
        expect(s.contrastLevel, 0.0);
      });
    });
  }

  group('other tokens', () {
    test('brand and splash colours', () {
      expect(BrandTokens.night.toARGB32(), _argb('brand.night'));
      expect(BrandTokens.mint.toARGB32(), _argb('brand.mint'));
      expect(BrandTokens.azure.toARGB32(), _argb('brand.azure'));
      expect(BrandTokens.violet.toARGB32(), _argb('brand.violet'));
      expect(BrandTokens.lavender.toARGB32(), _argb('brand.lavender'));
      expect(BrandTokens.spark.toARGB32(), _argb('brand.spark'));
      expect(
        SplashTokens.lightBackground.toARGB32(),
        _argb('android.splash.background.light'),
      );
      expect(
        SplashTokens.darkBackground.toARGB32(),
        _argb('android.splash.background.dark'),
      );
      expect(
        SplashTokens.iconBackground.toARGB32(),
        _argb('android.splash.iconBackground'),
      );
    });

    test('shape radii equal the JSON and Morph shapes', () {
      final Map<String, double> dart = <String, double>{
        'none': ShapeTokens.none,
        'extraSmall': ShapeTokens.extraSmall,
        'small': ShapeTokens.small,
        'medium': ShapeTokens.medium,
        'large': ShapeTokens.large,
        'largeIncreased': ShapeTokens.largeIncreased,
        'extraLarge': ShapeTokens.extraLarge,
        'extraLargeIncreased': ShapeTokens.extraLargeIncreased,
        'extraExtraLarge': ShapeTokens.extraExtraLarge,
        'full': ShapeTokens.full,
      };
      for (final MapEntry<String, double> e in dart.entries) {
        expect(e.value, _px('shape.${e.key}'), reason: 'shape.${e.key}');
      }
      expect(ShapeTokens.extraLarge, MorphShapes.extraLarge);
      expect(ShapeTokens.medium, MorphShapes.medium);
      expect(ShapeTokens.full, MorphShapes.full);
      expect(
        ShapeTokens.thumbnailComfortable,
        _px('shape.thumbnail.comfortable'),
      );
      expect(ShapeTokens.thumbnailCompact, _px('shape.thumbnail.compact'));
      expect(ShapeTokens.thumbnailDense, _px('shape.thumbnail.dense'));
      expect(ShapeTokens.roundSetLg, _px('shape.roundSet.lg'));
      expect(ShapeTokens.squareSetXl, _px('shape.squareSet.xl'));
    });

    test('spacing and component dimensions', () {
      const Map<String, double> dart = <String, double>{
        '1': SpacingTokens.space4,
        '2': SpacingTokens.space8,
        '3': SpacingTokens.space12,
        '4': SpacingTokens.space16,
        '6': SpacingTokens.space24,
        '8': SpacingTokens.space32,
        '12': SpacingTokens.space48,
        '16': SpacingTokens.space64,
        'touchTarget': SpacingTokens.touchTarget,
        'touchTargetGap': SpacingTokens.touchTargetGap,
        'screenMargin.compact': SpacingTokens.screenMarginCompact,
        'screenMargin.expanded': SpacingTokens.screenMarginExpanded,
        'gridGutter.dense': SpacingTokens.gridGutterDense,
      };
      for (final MapEntry<String, double> e in dart.entries) {
        expect(e.value, _px('spacing.${e.key}'), reason: 'spacing.${e.key}');
      }
      expect(SpacingTokens.space16, MorphDimensions.space16);
      expect(ComponentTokens.dialogRadius, _px('component.dialog.radius'));
      expect(
        ComponentTokens.bottomSheetTopRadius,
        _px('component.bottomSheet.topRadius'),
      );
      expect(ComponentTokens.chipHeight, _px('component.chip.height'));
      expect(
        ComponentTokens.breakpointExpanded,
        _px('component.breakpoint.expanded'),
      );
      expect(
        GridTokens.compactComfortable,
        _get('component.grid.compact.comfortable'),
      );
      expect(GridTokens.expandedDense, _get('component.grid.expanded.dense'));
      expect(IconSizeTokens.medium, _px('icon.medium'));
      expect(ElevationTokens.level3, _px('elevation.level3'));
    });

    test('motion durations and easings equal the JSON and Morph', () {
      const Map<String, Duration> durations = <String, Duration>{
        'short1': MotionDurations.short1,
        'short4': MotionDurations.short4,
        'medium2': MotionDurations.medium2,
        'long1': MotionDurations.long1,
        'extraLong4': MotionDurations.extraLong4,
        'chip': MotionDurations.chip,
        'selection': MotionDurations.selection,
      };
      for (final MapEntry<String, Duration> e in durations.entries) {
        expect(
          e.value.inMilliseconds,
          _ms('motion.duration.${e.key}'),
          reason: e.key,
        );
      }
      expect(MotionDurations.short4, MorphMotion.short4);
      expect(MotionDurations.chip, MorphMotion.chipDuration);
      expect(MotionDurations.selection, MorphMotion.selectionDuration);
      final List<Object?> standard =
          _get('motion.easing.standard')! as List<Object?>;
      expect(<double>[
        MotionEasings.standard.a,
        MotionEasings.standard.b,
        MotionEasings.standard.c,
        MotionEasings.standard.d,
      ], standard.map((Object? v) => (v! as num).toDouble()).toList());
      expect(MotionEasings.standard, MorphMotion.standard);
      expect(MotionEasings.enter, MorphMotion.enter);
      final Map<String, dynamic> spring =
          _get('motion.spring.dialogSpatial')! as Map<String, dynamic>;
      expect(
        MotionSprings.dialogSpatial.stiffness,
        (spring['stiffness'] as num).toDouble(),
      );
      expect(
        MotionSprings.dialogSpatial.damping,
        (spring['damping'] as num).toDouble(),
      );
    });
  });

  test('theme mode preference mapping', () {
    expect(ThemeModePreference.parse('dark').themeMode.name, 'dark');
    expect(ThemeModePreference.parse('light').themeMode.name, 'light');
    expect(ThemeModePreference.parse(null).themeMode.name, 'system');
    expect(ThemeModePreference.parse('amoled').themeMode.name, 'system');
  });
}

/// Reads the built Material theme for a brightness.
class ThemeDataProbe {
  ThemeDataProbe(Brightness b)
    : scheme = (b == Brightness.dark ? AppTheme.dark() : AppTheme.light())
          .colorScheme,
      extras = (b == Brightness.dark ? AppTheme.dark() : AppTheme.light())
          .extension<ExtraColorRoles>()!;

  final ColorScheme scheme;
  final ExtraColorRoles extras;
}
