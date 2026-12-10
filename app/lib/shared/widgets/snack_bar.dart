import 'package:flutter/widgets.dart';
import 'package:material_ui/material_ui.dart'
    show
        ScaffoldFeatureController,
        ScaffoldMessenger,
        ScaffoldMessengerState,
        SnackBar,
        SnackBarAction,
        SnackBarClosedReason;
import 'package:morph_expressive/morph_expressive.dart' show MorphTheme;

/// An optional action shown at the end of a snackbar (for example "Undo").
class AppSnackBarAction {
  const AppSnackBarAction({required this.label, required this.onPressed});

  /// Localized label.
  final String label;

  final VoidCallback onPressed;
}

/// Shows a snackbar on the nearest [ScaffoldMessenger], replacing the one that
/// is currently visible instead of queueing behind it.
///
/// Colours, shape and text style come from the theme built by `AppTheme`
/// (`inverseSurface`, `onInverseSurface`, `inversePrimary`), so nothing is
/// styled here. Content is announced to screen readers by the Material
/// SnackBar semantics.
///
/// Without an action the duration is Morph's `snackBarTheme.defaultDuration`.
/// A snackbar with an action persists until it is dismissed or replaced (the
/// Material default), so the action cannot vanish before it can be read and
/// used; an explicit [duration] overrides both.
ScaffoldFeatureController<SnackBar, SnackBarClosedReason> showAppSnackBar(
  BuildContext context,
  String message, {
  AppSnackBarAction? action,
  Duration? duration,
}) {
  final ScaffoldMessengerState messenger = ScaffoldMessenger.of(context);
  messenger.hideCurrentSnackBar();
  return messenger.showSnackBar(
    SnackBar(
      content: Text(message),
      duration:
          duration ?? MorphTheme.of(context).snackBarTheme.defaultDuration,
      action: action == null
          ? null
          : SnackBarAction(label: action.label, onPressed: action.onPressed),
    ),
  );
}
