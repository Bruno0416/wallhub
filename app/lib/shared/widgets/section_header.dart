import 'package:flutter/widgets.dart';
import 'package:morph_expressive/morph_expressive.dart';

import '../../app/theme/theme.dart';

/// A section title with an optional trailing widget (for example a text
/// button). Marked as a semantic header so screen readers can jump between
/// sections.
class SectionHeader extends StatelessWidget {
  const SectionHeader({
    required this.title,
    this.trailing,
    this.padding = const EdgeInsetsDirectional.fromSTEB(
      SpacingTokens.space16,
      SpacingTokens.space16,
      SpacingTokens.space16,
      SpacingTokens.space8,
    ),
    super.key,
  });

  final String title;

  /// Optional widget aligned to the end, kept at least 48 dp tall by the caller.
  final Widget? trailing;

  final EdgeInsetsGeometry padding;

  @override
  Widget build(BuildContext context) {
    final MorphThemeData theme = MorphTheme.of(context);
    return Padding(
      padding: padding,
      child: Row(
        children: <Widget>[
          Expanded(
            child: Semantics(
              header: true,
              child: Text(
                title,
                style: theme.typeScale.titleSmall.copyWith(
                  color: theme.colorScheme.onSurfaceVariant,
                ),
              ),
            ),
          ),
          ?trailing,
        ],
      ),
    );
  }
}
