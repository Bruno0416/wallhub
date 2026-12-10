import 'package:flutter/widgets.dart';
import 'package:morph_expressive/morph_expressive.dart';

import '../../app/theme/theme.dart';
import 'app_icons.dart';

/// The situation a [StateMessage] describes. Chooses a default icon and tone;
/// the texts always come from the caller (localized).
enum StateMessageKind {
  /// Nothing to show yet (no results, empty library).
  empty,

  /// A failed operation the user can retry.
  error,

  /// No network connection.
  offline,

  /// The provider asked the app to slow down.
  rateLimited,
}

/// A centred icon, title, optional body and optional action for empty, error,
/// offline and rate-limited states.
///
/// No text is hard-coded: pass localized [title] and [body]. The action is a
/// tonal Morph button shown only when both [actionLabel] and [onAction] are set.
class StateMessage extends StatelessWidget {
  const StateMessage({
    required this.title,
    this.kind = StateMessageKind.empty,
    this.icon,
    this.body,
    this.actionLabel,
    this.onAction,
    super.key,
  });

  /// Short headline, for example "No wallpapers found".
  final String title;

  /// Explanation or next step.
  final String? body;

  /// Defaults the icon and tone.
  final StateMessageKind kind;

  /// Overrides the default icon of [kind].
  final AppIcon? icon;

  /// Label of the optional action button (for example "Retry").
  final String? actionLabel;

  /// Called when the action button is pressed.
  final VoidCallback? onAction;

  static AppIcon _defaultIcon(StateMessageKind kind) => switch (kind) {
    StateMessageKind.empty => AppIcons.search,
    StateMessageKind.error => AppIcons.error,
    StateMessageKind.offline => AppIcons.wifiOff,
    StateMessageKind.rateLimited => AppIcons.warning,
  };

  @override
  Widget build(BuildContext context) {
    final MorphThemeData theme = MorphTheme.of(context);
    final MorphColorScheme colors = theme.colorScheme;
    final MorphTypeScale type = theme.typeScale;
    final bool isProblem = kind == StateMessageKind.error;
    final Color iconColor = isProblem ? colors.error : colors.onSurfaceVariant;
    final bool hasAction =
        actionLabel != null && onAction != null && actionLabel!.isNotEmpty;

    return Center(
      child: SingleChildScrollView(
        padding: const EdgeInsets.all(SpacingTokens.space24),
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 360),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: <Widget>[
              ExcludeSemantics(
                child: Icon(
                  (icon ?? _defaultIcon(kind)).regular,
                  size: IconSizeTokens.hero,
                  color: iconColor,
                ),
              ),
              const SizedBox(height: SpacingTokens.space16),
              Text(
                title,
                textAlign: TextAlign.center,
                style: type.headlineSmall.copyWith(color: colors.onSurface),
              ),
              if (body != null && body!.isNotEmpty) ...<Widget>[
                const SizedBox(height: SpacingTokens.space8),
                Text(
                  body!,
                  textAlign: TextAlign.center,
                  style: type.bodyMedium.copyWith(
                    color: colors.onSurfaceVariant,
                  ),
                ),
              ],
              if (hasAction) ...<Widget>[
                const SizedBox(height: SpacingTokens.space24),
                MorphButton(
                  style: MorphButtonStyle.tonal,
                  onPressed: onAction,
                  label: Text(actionLabel!),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
