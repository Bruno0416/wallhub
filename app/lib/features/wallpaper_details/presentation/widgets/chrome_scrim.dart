import 'package:app/app/theme/theme.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:flutter/widgets.dart';
import 'package:material_ui/material_ui.dart'
    show InkResponse, Material, MaterialType, Tooltip;

/// Gradient scrim behind chrome drawn over the wallpaper: [top] fades out downwards, otherwise
/// upwards. Strength comes from the image-scrim tokens, so text and icons stay legible over
/// white, black and saturated images alike.
BoxDecoration imageScrimDecoration(BuildContext context, {required bool top}) {
  final extra = ExtraColorRoles.of(context);
  final strong = extra.imageScrim.withValues(
    alpha: top ? OpacityTokens.imageScrimTop : OpacityTokens.imageScrimStrong,
  );
  final clear = extra.imageScrim.withValues(alpha: 0);
  return BoxDecoration(
    gradient: LinearGradient(
      begin: top ? Alignment.topCenter : Alignment.bottomCenter,
      end: top ? Alignment.bottomCenter : Alignment.topCenter,
      stops: top ? const [0, 1] : const [0.35, 1],
      colors: [strong, clear],
    ),
  );
}

/// Round control over the wallpaper: a translucent scrim disc with an `onImage` icon, 48 dp hit
/// area.
class ChromeButton extends StatelessWidget {
  const ChromeButton({
    required this.icon,
    required this.label,
    required this.onPressed,
    super.key,
  });

  final AppIcon icon;
  final String label;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    final extra = ExtraColorRoles.of(context);
    return Semantics(
      button: true,
      label: label,
      excludeSemantics: true,
      child: Tooltip(
        message: label,
        child: Material(
          type: MaterialType.transparency,
          child: InkResponse(
            onTap: onPressed,
            radius: SpacingTokens.touchTarget / 2,
            child: SizedBox.square(
              dimension: SpacingTokens.touchTarget,
              child: Center(
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    shape: BoxShape.circle,
                    color: extra.imageScrim.withValues(
                      alpha: OpacityTokens.imageScrimMedium,
                    ),
                  ),
                  child: SizedBox.square(
                    dimension: SpacingTokens.space40,
                    child: Icon(
                      icon.regular,
                      size: IconSizeTokens.medium,
                      color: extra.onImage,
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
