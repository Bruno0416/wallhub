import 'package:flutter/widgets.dart';
import 'package:go_router/go_router.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/navigation/router.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';

/// Read-only search surface of Explore: opens the search screen, shows the active text with a
/// clear button, and offers the filters entry point.
class ExploreSearchField extends StatelessWidget {
  const ExploreSearchField({
    required this.controller,
    required this.providerName,
    required this.hasText,
    required this.onClear,
    super.key,
  });

  final TextEditingController controller;
  final String providerName;
  final bool hasText;
  final VoidCallback onClear;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return MorphSearchBar(
      controller: controller,
      readOnly: true,
      expandOnFocus: false,
      hintText: l10n.exploreSearchHint(providerName),
      leading: Icon(AppIcons.search.regular),
      onTap: () => context.push(Routes.search),
      trailing: [
        if (hasText)
          MorphIconButton.standard(
            icon: Icon(AppIcons.close.regular),
            tooltip: l10n.exploreClearSearch,
            onPressed: onClear,
          ),
        MorphIconButton.standard(
          icon: Icon(AppIcons.filter.regular),
          tooltip: l10n.exploreSearchFilters,
          onPressed: () => context.push(Routes.search),
        ),
      ],
    );
  }
}
