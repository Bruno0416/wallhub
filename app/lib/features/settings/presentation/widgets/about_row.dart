import 'package:app/app/config/product.dart';
import 'package:app/app/navigation/router.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:flutter/widgets.dart';
import 'package:go_router/go_router.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// Settings entry that opens the About screen.
class AboutRow extends StatelessWidget {
  const AboutRow({super.key});

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SectionHeader(title: l10n.settingsSectionAbout),
        MorphListItem(
          headline: l10n.settingsAboutRow(Product.name),
          supportingText: l10n.settingsAboutRowHint,
          leading: Icon(AppIcons.info.regular),
          trailing: Icon(AppIcons.chevronRight.regular),
          onTap: () => context.push(Routes.about),
        ),
      ],
    );
  }
}
