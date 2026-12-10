import 'package:app/app/theme/theme.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:flutter/widgets.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// A labelled single-choice list. Rows wrap their text, so it stays readable at any text size,
/// and the selected row shows a check (never colour alone).
class SettingsChoiceGroup<T> extends StatelessWidget {
  const SettingsChoiceGroup({
    required this.label,
    required this.options,
    required this.selected,
    required this.onChanged,
    super.key,
  });

  final String label;
  final List<(T, String)> options;
  final T selected;
  final ValueChanged<T> onChanged;

  @override
  Widget build(BuildContext context) {
    final theme = MorphTheme.of(context);
    return Semantics(
      container: true,
      label: label,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Padding(
            padding: const EdgeInsetsDirectional.fromSTEB(
              SpacingTokens.screenMarginCompact,
              SpacingTokens.space8,
              SpacingTokens.screenMarginCompact,
              SpacingTokens.space4,
            ),
            child: Text(
              label,
              style: theme.typeScale.titleSmall.copyWith(
                color: theme.colorScheme.onSurface,
              ),
            ),
          ),
          for (final (value, text) in options)
            Semantics(
              inMutuallyExclusiveGroup: true,
              selected: value == selected,
              child: MorphListItem(
                headline: text,
                selected: value == selected,
                trailing: value == selected
                    ? Icon(AppIcons.check.regular)
                    : null,
                onTap: () => onChanged(value),
              ),
            ),
        ],
      ),
    );
  }
}
