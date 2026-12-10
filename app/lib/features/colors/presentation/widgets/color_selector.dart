import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/features/colors/domain/color_format.dart';
import 'package:app/features/colors/presentation/widgets/color_names.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/color_swatch_button.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/snack_bar.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/colors/presentation/state/color_matcher_provider.dart';

/// Horizontal margin of the color UI.
const double colorsMargin = SpacingTokens.screenMarginCompact;

/// Width of one palette cell: the swatch itself is 40 dp inside a 48 dp target, cells grow to
/// share the row evenly so the grid never shows tiny swatches.
const double _paletteCellExtent = 56;

String _hexDigits(String input) => input.replaceAll('#', '').trim();

/// The provider palette as an adaptive grid plus a custom HEX field that maps to the nearest
/// palette color. Shared by the Colors destination and the color picker; it holds no feed
/// state. [selected] is the palette color in use; [requested] is what the user originally asked
/// for (differs from [selected] when a custom color was mapped).
class ColorSelector extends ConsumerStatefulWidget {
  const ColorSelector({
    required this.palette,
    required this.providerName,
    required this.selected,
    required this.onSwatch,
    required this.onApplyMatch,
    required this.applyLabel,
    this.requested,
    super.key,
  });

  final List<int> palette;
  final String providerName;
  final int? selected;
  final int? requested;
  final ValueChanged<int> onSwatch;
  final ValueChanged<ColorMatch> onApplyMatch;
  final String applyLabel;

  @override
  ConsumerState<ColorSelector> createState() => _ColorSelectorState();
}

class _ColorSelectorState extends ConsumerState<ColorSelector> {
  final TextEditingController _hex = TextEditingController();
  bool _submitted = false;

  @override
  void dispose() {
    _hex.dispose();
    super.dispose();
  }

  int? get _parsed {
    final text = _hex.text.trim();
    return text.isEmpty ? null : ref.read(colorMatcherProvider).parseHex(text);
  }

  void _apply(ColorMatch match) {
    widget.onApplyMatch(match);
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final parsed = _parsed;
    final digits = _hexDigits(_hex.text).length;
    final invalid =
        _hex.text.trim().isNotEmpty &&
        parsed == null &&
        (_submitted || digits >= 4);
    final ColorMatch? preview = parsed == null
        ? null
        : ref.read(colorMatcherProvider).nearest(widget.palette, parsed);
    final selectedRequested = widget.requested;
    final selected = widget.selected;
    final showSelectionMap =
        preview == null &&
        selected != null &&
        selectedRequested != null &&
        selectedRequested != selected;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        SectionHeader(
          title: l10n.colorsPaletteTitle(widget.providerName),
          padding: const EdgeInsetsDirectional.fromSTEB(
            colorsMargin,
            SpacingTokens.space16,
            colorsMargin,
            SpacingTokens.space8,
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: colorsMargin),
          child: GridView.builder(
            shrinkWrap: true,
            padding: EdgeInsets.zero,
            physics: const NeverScrollableScrollPhysics(),
            gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
              maxCrossAxisExtent: _paletteCellExtent,
              mainAxisExtent: _paletteCellExtent,
            ),
            itemCount: widget.palette.length,
            itemBuilder: (context, i) {
              final rgb = widget.palette[i];
              return ColorSwatchButton(
                color: Color(0xFF000000 | rgb),
                selected: rgb == selected,
                onPressed: () {
                  setState(() {
                    _hex.clear();
                    _submitted = false;
                  });
                  widget.onSwatch(rgb);
                },
                semanticLabel: colorDescription(l10n, rgb),
              );
            },
          ),
        ),
        SectionHeader(
          title: l10n.colorsCustomTitle,
          padding: const EdgeInsetsDirectional.fromSTEB(
            colorsMargin,
            SpacingTokens.space16,
            colorsMargin,
            SpacingTokens.space8,
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: colorsMargin),
          child: MorphTextField(
            controller: _hex,
            label: l10n.colorsHexLabel,
            placeholder: l10n.colorsHexHint,
            keyboardType: TextInputType.text,
            textInputAction: TextInputAction.done,
            textCapitalization: TextCapitalization.characters,
            inputFormatters: [
              FilteringTextInputFormatter.allow(RegExp('[#0-9a-fA-F]')),
              LengthLimitingTextInputFormatter(7),
            ],
            showClearButton: true,
            clearButtonSemanticsLabel: l10n.actionClear,
            errorText: invalid ? l10n.colorsHexInvalid : null,
            supportingText: invalid ? null : l10n.colorsHexSupporting,
            onChanged: (_) => setState(() => _submitted = false),
            onSubmitted: (_) {
              setState(() => _submitted = true);
              if (preview != null) _apply(preview);
            },
          ),
        ),
        if (preview != null)
          Padding(
            padding: const EdgeInsets.fromLTRB(
              colorsMargin,
              SpacingTokens.space12,
              colorsMargin,
              0,
            ),
            child: ColorMatchView(
              requested: preview.requested,
              matched: preview.matched,
              quality: preview.quality,
              providerName: widget.providerName,
              onCopy: () => _copy(preview.requested),
              action: MorphButton.filled(
                onPressed: () => _apply(preview),
                label: Text(widget.applyLabel),
              ),
            ),
          )
        else if (showSelectionMap)
          Padding(
            padding: const EdgeInsets.fromLTRB(
              colorsMargin,
              SpacingTokens.space12,
              colorsMargin,
              0,
            ),
            child: ColorMatchView(
              requested: selectedRequested,
              matched: selected,
              quality: _qualityOf(selectedRequested, selected),
              providerName: widget.providerName,
              onCopy: () => _copy(selectedRequested),
            ),
          ),
      ],
    );
  }

  ColorMatchQuality _qualityOf(int requested, int matched) =>
      ref
          .read(colorMatcherProvider)
          .nearest(widget.palette, requested)
          ?.quality ??
      ColorMatchQuality.distant;

  Future<void> _copy(int rgb) async {
    final l10n = AppLocalizations.of(context);
    final hex = hexText(rgb);
    await Clipboard.setData(ClipboardData(text: hex));
    if (mounted) showAppSnackBar(context, l10n.colorsCopied(hex));
  }
}

String matchQualityLabel(AppLocalizations l10n, ColorMatchQuality q) =>
    switch (q) {
      ColorMatchQuality.exact => l10n.colorsQualityExact,
      ColorMatchQuality.close => l10n.colorsQualityClose,
      ColorMatchQuality.approximate => l10n.colorsQualityApproximate,
      ColorMatchQuality.distant => l10n.colorsQualityDistant,
    };

/// "Requested #EC679C → Wallhaven filter #EA4C88" with both swatches and the match quality.
class ColorMatchView extends StatelessWidget {
  const ColorMatchView({
    required this.requested,
    required this.matched,
    required this.quality,
    required this.providerName,
    required this.onCopy,
    this.action,
    super.key,
  });

  final int requested;
  final int matched;
  final ColorMatchQuality quality;
  final String providerName;
  final VoidCallback onCopy;
  final Widget? action;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final MorphThemeData theme = MorphTheme.of(context);
    final MorphColorScheme colors = theme.colorScheme;
    final summary = l10n.colorsMatchSummary(
      hexText(requested),
      providerName,
      hexText(matched),
    );
    final qualityText = matchQualityLabel(l10n, quality);

    return DecoratedBox(
      decoration: BoxDecoration(
        color: colors.surfaceContainer,
        borderRadius: BorderRadius.circular(ComponentTokens.cardRadius),
      ),
      child: Padding(
        padding: const EdgeInsets.all(SpacingTokens.space16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Semantics(
              container: true,
              label: '$summary. $qualityText',
              excludeSemantics: true,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      StaticSwatch(color: requested),
                      const SizedBox(width: SpacingTokens.space12),
                      Icon(
                        AppIcons.chevronRight.regular,
                        size: IconSizeTokens.medium,
                        color: colors.onSurfaceVariant,
                      ),
                      const SizedBox(width: SpacingTokens.space12),
                      StaticSwatch(color: matched),
                      const SizedBox(width: SpacingTokens.space16),
                      Expanded(
                        child: Text(
                          qualityText,
                          style: theme.typeScale.titleSmall.copyWith(
                            color: colors.primary,
                          ),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: SpacingTokens.space8),
                  Text(
                    summary,
                    style: theme.typeScale.bodyMedium.copyWith(
                      color: colors.onSurface,
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: SpacingTokens.space8),
            Wrap(
              spacing: SpacingTokens.space8,
              children: [
                MorphButton.text(
                  onPressed: onCopy,
                  child: Text(l10n.colorsCopyHex),
                ),
                ?action,
              ],
            ),
          ],
        ),
      ),
    );
  }
}

/// A non-interactive color chip (exact color, outlined when it would blend into the surface).
class StaticSwatch extends StatelessWidget {
  const StaticSwatch({required this.color, super.key});

  final int color;

  @override
  Widget build(BuildContext context) {
    final MorphColorScheme colors = MorphTheme.of(context).colorScheme;
    final c = Color(0xFF000000 | color);
    final outline =
        contrastRatio(c, colors.surfaceContainer) < kSwatchOutlineContrast;
    return Container(
      width: SpacingTokens.space40,
      height: SpacingTokens.space40,
      decoration: BoxDecoration(
        color: c,
        shape: BoxShape.circle,
        border: outline ? Border.all(color: colors.outline) : null,
      ),
    );
  }
}
