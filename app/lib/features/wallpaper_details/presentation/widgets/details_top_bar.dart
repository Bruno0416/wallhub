import 'package:app/app/theme/theme.dart';
import 'package:app/features/wallpaper_details/presentation/widgets/chrome_scrim.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:flutter/widgets.dart';

/// Back, share link and open source page, over a top scrim.
class DetailsTopBar extends StatelessWidget {
  const DetailsTopBar({
    required this.onBack,
    required this.onShare,
    required this.onOpenSource,
    super.key,
  });

  final VoidCallback onBack;
  final VoidCallback onShare;
  final VoidCallback onOpenSource;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return DecoratedBox(
      decoration: imageScrimDecoration(context, top: true),
      child: Padding(
        padding: EdgeInsets.fromLTRB(
          SpacingTokens.space4,
          MediaQuery.viewPaddingOf(context).top + SpacingTokens.space8,
          SpacingTokens.space4,
          SpacingTokens.space24,
        ),
        child: Row(
          children: [
            ChromeButton(
              icon: AppIcons.back,
              label: l10n.actionBack,
              onPressed: onBack,
            ),
            const Spacer(),
            ChromeButton(
              icon: AppIcons.share,
              label: l10n.detailShareLink,
              onPressed: onShare,
            ),
            ChromeButton(
              icon: AppIcons.openExternal,
              label: l10n.detailOpenSource,
              onPressed: onOpenSource,
            ),
          ],
        ),
      ),
    );
  }
}
