import 'package:app/app/theme/theme.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:flutter/widgets.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/shared/formatting/wallpaper_formatting.dart';
import 'package:app/shared/widgets/color_swatch_button.dart'
    show contrastRatio, kSwatchOutlineContrast;
import 'package:app/shared/widgets/section_header.dart';

class DetailsPaletteSection extends StatelessWidget {
  const DetailsPaletteSection({required this.colors, super.key});

  final List<int> colors;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final surface = MorphTheme.of(context).colorScheme.surfaceContainerLow;
    final outline = MorphTheme.of(context).colorScheme.outline;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SectionHeader(title: l10n.detailPalette),
        Padding(
          padding: const EdgeInsets.symmetric(
            horizontal: SpacingTokens.screenMarginCompact,
          ),
          child: Wrap(
            spacing: SpacingTokens.space12,
            runSpacing: SpacingTokens.space12,
            children: [
              for (final rgb in colors)
                Semantics(
                  label: l10n.detailPaletteSwatch(_hex(rgb)),
                  child: ExcludeSemantics(
                    child: DecoratedBox(
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        color: Color(0xFF000000 | rgb),
                        // Colours close to the sheet surface get an outline to stay visible.
                        border:
                            contrastRatio(Color(0xFF000000 | rgb), surface) <
                                kSwatchOutlineContrast
                            ? Border.all(color: outline)
                            : null,
                      ),
                      child: const SizedBox.square(
                        dimension: SpacingTokens.space32,
                      ),
                    ),
                  ),
                ),
            ],
          ),
        ),
      ],
    );
  }

  static String _hex(int rgb) => hexOf(rgb);
}
