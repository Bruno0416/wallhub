import 'package:flutter/widgets.dart';
import 'package:material_ui/material_ui.dart' show Theme, ThemeExtension;
import 'package:morph_expressive/morph_expressive.dart';

import 'tokens.g.dart';

/// Builds the [MorphColorScheme] of one mode from the generated tokens.
///
/// Every role is passed explicitly: no `fromSeed`, no dynamic colour. The seed
/// fields only document where the palette came from (tokens `color.<mode>`
/// extension `seedColor`, `dynamicSchemeVariant`, `contrastLevel`).
MorphColorScheme appColorScheme(Brightness brightness) {
  final ColorTokens t = brightness == Brightness.dark
      ? darkColorTokens
      : lightColorTokens;
  return MorphColorScheme(
    brightness: brightness,
    seedColor: BrandTokens.violet,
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
  );
}

/// Extra colour roles that [MorphColorScheme] does not have: containers for
/// success/warning/info banners and the content colours used over wallpapers.
///
/// Installed in `ThemeData.extensions`; read with [ExtraColorRoles.of].
@immutable
class ExtraColorRoles extends ThemeExtension<ExtraColorRoles> {
  const ExtraColorRoles({
    required this.successContainer,
    required this.onSuccessContainer,
    required this.warningContainer,
    required this.onWarningContainer,
    required this.infoContainer,
    required this.onInfoContainer,
    required this.onImage,
    required this.imageScrim,
  });

  factory ExtraColorRoles.fromTokens(ColorTokens t) {
    return ExtraColorRoles(
      successContainer: t.successContainer,
      onSuccessContainer: t.onSuccessContainer,
      warningContainer: t.warningContainer,
      onWarningContainer: t.onWarningContainer,
      infoContainer: t.infoContainer,
      onInfoContainer: t.onInfoContainer,
      onImage: t.onImage,
      imageScrim: t.imageScrim,
    );
  }

  final Color successContainer;
  final Color onSuccessContainer;
  final Color warningContainer;
  final Color onWarningContainer;
  final Color infoContainer;
  final Color onInfoContainer;

  /// Text and icons drawn on a wallpaper (always over an image scrim).
  final Color onImage;

  /// Base colour of the scrim gradient over wallpapers.
  final Color imageScrim;

  static ExtraColorRoles of(BuildContext context) {
    final ExtraColorRoles? ext = Theme.of(context).extension<ExtraColorRoles>();
    assert(ext != null, 'ExtraColorRoles missing: use AppTheme.');
    return ext ?? ExtraColorRoles.fromTokens(lightColorTokens);
  }

  @override
  ExtraColorRoles copyWith({
    Color? successContainer,
    Color? onSuccessContainer,
    Color? warningContainer,
    Color? onWarningContainer,
    Color? infoContainer,
    Color? onInfoContainer,
    Color? onImage,
    Color? imageScrim,
  }) {
    return ExtraColorRoles(
      successContainer: successContainer ?? this.successContainer,
      onSuccessContainer: onSuccessContainer ?? this.onSuccessContainer,
      warningContainer: warningContainer ?? this.warningContainer,
      onWarningContainer: onWarningContainer ?? this.onWarningContainer,
      infoContainer: infoContainer ?? this.infoContainer,
      onInfoContainer: onInfoContainer ?? this.onInfoContainer,
      onImage: onImage ?? this.onImage,
      imageScrim: imageScrim ?? this.imageScrim,
    );
  }

  @override
  ExtraColorRoles lerp(ThemeExtension<ExtraColorRoles>? other, double t) {
    if (other is! ExtraColorRoles) {
      return this;
    }
    Color mix(Color a, Color b) => Color.lerp(a, b, t)!;
    return ExtraColorRoles(
      successContainer: mix(successContainer, other.successContainer),
      onSuccessContainer: mix(onSuccessContainer, other.onSuccessContainer),
      warningContainer: mix(warningContainer, other.warningContainer),
      onWarningContainer: mix(onWarningContainer, other.onWarningContainer),
      infoContainer: mix(infoContainer, other.infoContainer),
      onInfoContainer: mix(onInfoContainer, other.onInfoContainer),
      onImage: mix(onImage, other.onImage),
      imageScrim: mix(imageScrim, other.imageScrim),
    );
  }
}
