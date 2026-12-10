import 'package:flutter/widgets.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:app/shared/widgets/app_icons.dart';

/// Horizontal screen margin shared by every block of the Search screen.
const double searchMargin = SpacingTokens.screenMarginCompact;

/// A titled block of the Search screen. [child] gets the screen margin on both sides.
class FilterSection extends StatelessWidget {
  const FilterSection({
    required this.title,
    required this.child,
    this.note,
    super.key,
  });

  final String title;
  final Widget child;

  /// Optional short explanation shown under the controls.
  final Widget? note;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: SpacingTokens.space8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          SectionHeader(
            title: title,
            padding: const EdgeInsetsDirectional.fromSTEB(
              searchMargin,
              SpacingTokens.space16,
              searchMargin,
              SpacingTokens.space4,
            ),
          ),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: searchMargin),
            child: child,
          ),
          if (note != null)
            Padding(
              padding: const EdgeInsets.fromLTRB(
                searchMargin,
                SpacingTokens.space8,
                searchMargin,
                0,
              ),
              child: note,
            ),
        ],
      ),
    );
  }
}

/// One option of a [ChoiceWrap].
class ChoiceOption {
  const ChoiceOption({
    required this.label,
    required this.selected,
    required this.onPressed,
  });

  final String label;
  final bool selected;

  /// Null renders the chip disabled.
  final VoidCallback? onPressed;
}

/// Chips that wrap onto as many lines as needed (never clipped, also at large text scale).
class ChoiceWrap extends StatelessWidget {
  const ChoiceWrap({required this.options, super.key});

  final List<ChoiceOption> options;

  @override
  Widget build(BuildContext context) {
    return Wrap(
      spacing: SpacingTokens.space8,
      runSpacing: SpacingTokens.space4,
      children: <Widget>[
        for (final o in options)
          MorphChip.filter(
            label: o.label,
            selected: o.selected,
            onPressed: o.onPressed,
          ),
      ],
    );
  }
}

/// A short informational note with an icon, used for "applies to loaded results only" and for
/// explanations of disabled options.
class NoteBanner extends StatelessWidget {
  const NoteBanner({required this.text, this.action, super.key});

  final String text;
  final Widget? action;

  @override
  Widget build(BuildContext context) {
    final MorphThemeData theme = MorphTheme.of(context);
    final MorphColorScheme colors = theme.colorScheme;
    return DecoratedBox(
      decoration: BoxDecoration(
        color: colors.secondaryContainer,
        borderRadius: BorderRadius.circular(ShapeTokens.medium),
      ),
      child: Padding(
        padding: const EdgeInsets.all(SpacingTokens.space12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: <Widget>[
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: <Widget>[
                ExcludeSemantics(
                  child: Icon(
                    AppIcons.info.regular,
                    size: IconSizeTokens.small,
                    color: colors.onSecondaryContainer,
                  ),
                ),
                const SizedBox(width: SpacingTokens.space8),
                Expanded(
                  child: Text(
                    text,
                    style: theme.typeScale.bodyMedium.copyWith(
                      color: colors.onSecondaryContainer,
                    ),
                  ),
                ),
              ],
            ),
            ?action,
          ],
        ),
      ),
    );
  }
}

/// A small label above a group of controls inside a [FilterSection].
class SubLabel extends StatelessWidget {
  const SubLabel(this.text, {super.key});

  final String text;

  @override
  Widget build(BuildContext context) {
    final MorphThemeData theme = MorphTheme.of(context);
    return Padding(
      padding: const EdgeInsets.only(
        top: SpacingTokens.space8,
        bottom: SpacingTokens.space4,
      ),
      child: Text(
        text,
        style: theme.typeScale.labelLarge.copyWith(
          color: theme.colorScheme.onSurfaceVariant,
        ),
      ),
    );
  }
}

/// Toggles [value] in [current] keeping at least one entry (a filter that must not be empty).
List<T> toggleKeepingOne<T>(List<T> current, T value, List<T> order) {
  final has = current.contains(value);
  if (has && current.length == 1) return current;
  final next = has
      ? current.where((e) => e != value).toSet()
      : {...current, value};
  return order.where(next.contains).toList(growable: false);
}

/// Small supporting text under a control.
class HintText extends StatelessWidget {
  const HintText(this.text, {super.key});

  final String text;

  @override
  Widget build(BuildContext context) {
    final MorphThemeData theme = MorphTheme.of(context);
    return Padding(
      padding: const EdgeInsets.only(top: SpacingTokens.space4),
      child: Text(
        text,
        style: theme.typeScale.bodySmall.copyWith(
          color: theme.colorScheme.onSurfaceVariant,
        ),
      ),
    );
  }
}
