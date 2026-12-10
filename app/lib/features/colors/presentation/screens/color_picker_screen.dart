import 'package:flutter/widgets.dart';
import 'package:go_router/go_router.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart' show Scaffold;
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/navigation/router.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/features/colors/presentation/state/color_matcher_provider.dart';
import 'package:app/features/colors/presentation/widgets/color_names.dart';
import 'package:app/features/colors/presentation/widgets/color_selector.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/shared/widgets/app_icons.dart';

/// Picks a color of the active provider's palette for the Search screen and returns it with
/// `context.pop(int)`. Same palette and HEX UI as the Colors destination, but it never touches
/// a feed. Going back returns nothing, so the caller keeps its previous color.
class ColorPickerScreen extends ConsumerStatefulWidget {
  const ColorPickerScreen({this.initialColor, super.key});

  /// Color currently set by the caller (a palette color, or any color that is mapped to one).
  final int? initialColor;

  @override
  ConsumerState<ColorPickerScreen> createState() => _ColorPickerScreenState();
}

class _ColorPickerScreenState extends ConsumerState<ColorPickerScreen> {
  int? _selected;
  int? _requested;
  bool _initialised = false;

  void _initFrom(List<int> palette) {
    if (_initialised) return;
    _initialised = true;
    final initial = widget.initialColor;
    if (initial == null) return;
    _requested = initial;
    _selected = palette.contains(initial)
        ? initial
        : ref.read(colorMatcherProvider).nearest(palette, initial)?.matched;
  }

  void _leave([int? result]) {
    if (context.canPop()) {
      context.pop(result);
    } else {
      context.go(Routes.search);
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final MorphThemeData theme = MorphTheme.of(context);
    final info = ref.watch(activeProviderProvider);
    final palette = info?.descriptor.capabilities.colorPalette;
    final name = info?.descriptor.displayName ?? '';
    if (palette != null) _initFrom(palette);
    final selected = _selected;

    return Scaffold(
      backgroundColor: theme.colorScheme.surface,
      body: SafeArea(
        bottom: false,
        child: Column(
          children: [
            Padding(
              padding: const EdgeInsetsDirectional.fromSTEB(
                SpacingTokens.space4,
                SpacingTokens.space8,
                colorsMargin,
                0,
              ),
              child: Row(
                children: [
                  MorphIconButton.standard(
                    icon: Icon(AppIcons.back.regular),
                    semanticLabel: l10n.actionBack,
                    tooltip: l10n.actionBack,
                    onPressed: _leave,
                  ),
                  Expanded(
                    child: Semantics(
                      header: true,
                      child: Text(
                        l10n.colorPickerTitle,
                        style: theme.typeScale.titleLarge.copyWith(
                          color: theme.colorScheme.onSurface,
                        ),
                      ),
                    ),
                  ),
                ],
              ),
            ),
            Expanded(
              child: palette == null || palette.isEmpty
                  ? const Center(child: MorphLoadingIndicator())
                  : ListView(
                      keyboardDismissBehavior:
                          ScrollViewKeyboardDismissBehavior.onDrag,
                      children: [
                        Padding(
                          padding: const EdgeInsets.symmetric(
                            horizontal: colorsMargin,
                          ),
                          child: Text(
                            l10n.colorPickerNote(name),
                            style: theme.typeScale.bodyMedium.copyWith(
                              color: theme.colorScheme.onSurfaceVariant,
                            ),
                          ),
                        ),
                        ColorSelector(
                          palette: palette,
                          providerName: name,
                          selected: selected,
                          requested: _requested,
                          applyLabel: l10n.colorPickerUse,
                          onSwatch: (rgb) => setState(() {
                            _selected = rgb;
                            _requested = rgb;
                          }),
                          onApplyMatch: (m) => _leave(m.matched),
                        ),
                      ],
                    ),
            ),
            DecoratedBox(
              decoration: BoxDecoration(
                color: theme.colorScheme.surfaceContainer,
                border: Border(
                  top: BorderSide(color: theme.colorScheme.outlineVariant),
                ),
              ),
              child: SafeArea(
                top: false,
                child: Padding(
                  padding: const EdgeInsets.all(colorsMargin),
                  child: Row(
                    children: [
                      Expanded(
                        child: MorphButton.filled(
                          size: MorphButtonSize.md,
                          onPressed: selected == null
                              ? null
                              : () => _leave(selected),
                          label: Text(
                            selected == null
                                ? l10n.colorPickerUse
                                : l10n.colorPickerUseNamed(
                                    colorDescription(l10n, selected),
                                  ),
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
