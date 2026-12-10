import 'package:flutter/widgets.dart';
import 'package:morph_expressive/morph_expressive.dart';

import '../../app/theme/theme.dart';
import 'app_icons.dart';

/// Shape of a [ColorSwatchButton].
enum ColorSwatchShape { circle, rounded }

/// WCAG relative contrast ratio between two opaque colours (1.0 to 21.0).
double contrastRatio(Color a, Color b) {
  final double la = a.computeLuminance();
  final double lb = b.computeLuminance();
  final double lighter = la > lb ? la : lb;
  final double darker = la > lb ? lb : la;
  return (lighter + 0.05) / (darker + 0.05);
}

/// Minimum contrast of a swatch against its background below which an outline
/// is drawn so the swatch is still perceivable (WCAG 1.4.11 non-text contrast).
const double kSwatchOutlineContrast = 3.0;

/// A selectable colour swatch showing the exact [color].
///
/// * The tap target is always 48 dp (`spacing.touchTarget`); the swatch is 40 dp.
/// * Colours too close to [background] (contrast under 3:1, e.g. white on a light
///   surface or black on a dark one) get an `outline` border; others get none.
/// * Selection is never colour alone: a ring in `primary` plus a check mark in a
///   colour chosen for contrast against the swatch, and the semantic
///   `selected` flag.
/// * [semanticLabel] is required: a colour has no name of its own, so the caller
///   passes the localized colour name.
class ColorSwatchButton extends StatelessWidget {
  const ColorSwatchButton({
    required this.color,
    required this.selected,
    required this.onPressed,
    required this.semanticLabel,
    this.shape = ColorSwatchShape.circle,
    this.background,
    super.key,
  });

  /// The exact colour shown. Rendered without tint, opacity or blending.
  final Color color;

  final bool selected;

  /// Called on tap. Null disables the control.
  final VoidCallback? onPressed;

  final String semanticLabel;

  final ColorSwatchShape shape;

  /// What the swatch sits on; defaults to the theme `surface`.
  final Color? background;

  static const double _swatchSize = SpacingTokens.space40;

  @override
  Widget build(BuildContext context) {
    final MorphColorScheme scheme = MorphTheme.of(context).colorScheme;
    final Color backdrop = background ?? scheme.surface;
    final bool needsOutline =
        contrastRatio(color, backdrop) < kSwatchOutlineContrast;
    final double ringInset = FocusRingTokens.width + FocusRingTokens.gap;
    final double inner = selected ? _swatchSize - 2 * ringInset : _swatchSize;
    // The check sits on the swatch: take whichever of the two scheme content
    // colours contrasts more with it.
    final Color checkColor =
        contrastRatio(color, scheme.onSurface) >=
            contrastRatio(color, scheme.surface)
        ? scheme.onSurface
        : scheme.surface;

    BorderRadius radius(double size) => shape == ColorSwatchShape.circle
        ? BorderRadius.circular(size / 2)
        : BorderRadius.circular(
            size == _swatchSize ? ShapeTokens.medium : ShapeTokens.small,
          );

    return Semantics(
      button: true,
      enabled: onPressed != null,
      selected: selected,
      label: semanticLabel,
      excludeSemantics: true,
      onTap: onPressed,
      child: MorphTappable(
        onTap: onPressed,
        excludeSemantics: true,
        builder: (BuildContext context, MorphInteractionState state) {
          return SizedBox(
            width: SpacingTokens.touchTarget,
            height: SpacingTokens.touchTarget,
            child: Center(
              child: Container(
                width: _swatchSize,
                height: _swatchSize,
                decoration: BoxDecoration(
                  borderRadius: radius(_swatchSize),
                  border: selected
                      ? Border.all(
                          color: scheme.primary,
                          width: FocusRingTokens.width,
                        )
                      : null,
                ),
                alignment: Alignment.center,
                child: Container(
                  width: inner,
                  height: inner,
                  decoration: BoxDecoration(
                    color: color,
                    borderRadius: radius(inner),
                    border: needsOutline
                        ? Border.all(color: scheme.outline)
                        : null,
                  ),
                  alignment: Alignment.center,
                  child: selected
                      ? Icon(
                          AppIcons.check.regular,
                          size: IconSizeTokens.small,
                          color: checkColor,
                        )
                      : null,
                ),
              ),
            ),
          );
        },
      ),
    );
  }
}
