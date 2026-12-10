import 'dart:convert';
import 'dart:io';
import 'dart:ui' show FontVariation, FontWeight;

import 'package:flutter/widgets.dart' show Brightness, TextStyle;
import 'package:flutter_test/flutter_test.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/theme/theme.dart';

void main() {
  late Map<String, dynamic> scale;
  late Map<String, dynamic> emphasized;

  setUpAll(() {
    final Map<String, dynamic> root = jsonDecode(
      File('../design/system/tokens/wallhub.tokens.json').readAsStringSync(),
    ) as Map<String, dynamic>;
    final Map<String, dynamic> typography =
        root['typography'] as Map<String, dynamic>;
    scale = typography['scale'] as Map<String, dynamic>;
    emphasized = typography['emphasizedWeight'] as Map<String, dynamic>;
  });

  Map<String, TextStyle> roles(MorphTypeScale s) => <String, TextStyle>{
    'displayLarge': s.displayLarge,
    'displayMedium': s.displayMedium,
    'displaySmall': s.displaySmall,
    'headlineLarge': s.headlineLarge,
    'headlineMedium': s.headlineMedium,
    'headlineSmall': s.headlineSmall,
    'titleLarge': s.titleLarge,
    'titleMedium': s.titleMedium,
    'titleSmall': s.titleSmall,
    'bodyLarge': s.bodyLarge,
    'bodyMedium': s.bodyMedium,
    'bodySmall': s.bodySmall,
    'labelLarge': s.labelLarge,
    'labelMedium': s.labelMedium,
    'labelSmall': s.labelSmall,
  };

  double jsonPx(String v) => double.parse(v.replaceAll('px', ''));

  double wght(TextStyle s) => s.fontVariations!
      .singleWhere((FontVariation v) => v.axis == 'wght')
      .value;

  for (final Brightness b in Brightness.values) {
    test(
      'Morph baseline scale uses Plus Jakarta Sans with token metrics (${b.name})',
      () {
        final Map<String, TextStyle> actual = roles(
          AppTheme.morphData(b).typography.baseline,
        );
        expect(
          actual.keys.toSet(),
          scale.keys.where((String k) => !k.startsWith(r'$')).toSet(),
        );
        for (final MapEntry<String, TextStyle> e in actual.entries) {
          final Map<String, dynamic> token =
              scale[e.key] as Map<String, dynamic>;
          final Map<String, dynamic> v =
              token[r'$value'] as Map<String, dynamic>;
          final int dp =
              (token[r'$extensions']
                      as Map<String, dynamic>)['wallhub']['lineHeightDp']
                  as int;
          final TextStyle s = e.value;
          expect(s.fontFamily, 'Plus Jakarta Sans', reason: e.key);
          expect(s.fontSize, jsonPx(v['fontSize'] as String), reason: e.key);
          expect(
            s.height! * s.fontSize!,
            closeTo(dp.toDouble(), 0.01),
            reason: e.key,
          );
          expect(
            s.letterSpacing,
            jsonPx(v['letterSpacing'] as String),
            reason: e.key,
          );
          expect(s.fontWeight!.value, v['fontWeight'], reason: e.key);
          expect(wght(s), (v['fontWeight'] as int).toDouble(), reason: e.key);
        }
      },
    );

    test(
      'emphasized scale uses emphasized weights on the wght axis (${b.name})',
      () {
        final Map<String, TextStyle> actual = roles(
          AppTheme.morphData(b).typography.emphasized,
        );
        for (final MapEntry<String, TextStyle> e in actual.entries) {
          final int weight =
              (emphasized[e.key] as Map<String, dynamic>)[r'$value'] as int;
          expect(e.value.fontFamily, 'Plus Jakarta Sans', reason: e.key);
          expect(e.value.fontWeight!.value, weight, reason: e.key);
          expect(wght(e.value), weight.toDouble(), reason: e.key);
        }
      },
    );

    test(
      'host Material text theme carries the same family, size and wght (${b.name})',
      () {
        final theme = b == Brightness.dark ? AppTheme.dark() : AppTheme.light();
        final TextStyle body = theme.textTheme.bodyMedium!;
        expect(body.fontFamily, 'Plus Jakarta Sans');
        expect(body.fontSize, 14);
        expect(wght(body), 400);
        final TextStyle title = theme.textTheme.titleMedium!;
        expect(title.fontSize, 16);
        expect(title.fontWeight, FontWeight.w500);
        expect(wght(title), 500);
      },
    );
  }

  test('no non-existent variable axes are requested', () {
    for (final TextStyle s in roles(
      AppTheme.morphData(Brightness.light).typography.emphasized,
    ).values) {
      expect(s.fontVariations!.map((FontVariation v) => v.axis), <String>[
        'wght',
      ]);
    }
  });

  test('pubspec declares the family and both variable font assets exist', () {
    final String pubspec = File('pubspec.yaml').readAsStringSync();
    expect(pubspec, contains('family: Plus Jakarta Sans'));
    expect(TypeTokens.fontFamily, 'Plus Jakarta Sans');
    expect(File('assets/fonts/PlusJakartaSans[wght].ttf').existsSync(), isTrue);
    expect(
      File('assets/fonts/PlusJakartaSans-Italic[wght].ttf').existsSync(),
      isTrue,
    );
  });
}
