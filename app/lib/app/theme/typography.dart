import 'dart:ui' show FontVariation, FontWeight;

import 'package:flutter/painting.dart' show TextStyle;
import 'package:morph_expressive/morph_expressive.dart';

import 'tokens.g.dart';

/// Builds one [TextStyle] from a type token.
///
/// Plus Jakarta Sans is a variable font with a single `wght` axis, declared in
/// pubspec.yaml as one asset without a per-weight entry. Flutter does not pick
/// the axis from [FontWeight] for such assets, so the weight is also written as
/// a `wght` [FontVariation]; otherwise every role would render at the default
/// instance. [FontWeight] stays set for semantics and for bold-text settings.
///
/// The `opsz`, `GRAD` and `ROND` axes that Morph's own variable-font config
/// adds are deliberately absent: the font has no such axes.
TextStyle appTextStyle(TextToken token, {required bool emphasized}) {
  final int weight = emphasized ? token.emphasizedWeight : token.weight;
  return TextStyle(
    fontFamily: TypeTokens.fontFamily,
    fontSize: token.fontSize,
    height: token.lineHeightDp / token.fontSize,
    letterSpacing: token.letterSpacing,
    fontWeight: FontWeight.values[(weight ~/ 100) - 1],
    fontVariations: <FontVariation>[FontVariation('wght', weight.toDouble())],
  );
}

MorphTypeScale _scale({required bool emphasized}) {
  TextStyle s(TextToken t) => appTextStyle(t, emphasized: emphasized);
  return MorphTypeScale(
    displayLarge: s(TypeTokens.displayLarge),
    displayMedium: s(TypeTokens.displayMedium),
    displaySmall: s(TypeTokens.displaySmall),
    headlineLarge: s(TypeTokens.headlineLarge),
    headlineMedium: s(TypeTokens.headlineMedium),
    headlineSmall: s(TypeTokens.headlineSmall),
    titleLarge: s(TypeTokens.titleLarge),
    titleMedium: s(TypeTokens.titleMedium),
    titleSmall: s(TypeTokens.titleSmall),
    bodyLarge: s(TypeTokens.bodyLarge),
    bodyMedium: s(TypeTokens.bodyMedium),
    bodySmall: s(TypeTokens.bodySmall),
    labelLarge: s(TypeTokens.labelLarge),
    labelMedium: s(TypeTokens.labelMedium),
    labelSmall: s(TypeTokens.labelSmall),
  );
}

/// Baseline and emphasized Morph type scales built from the typography tokens.
MorphTypography appTypography() => MorphTypography(
  baseline: _scale(emphasized: false),
  emphasized: _scale(emphasized: true),
);
