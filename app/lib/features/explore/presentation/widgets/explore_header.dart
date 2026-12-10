import 'package:flutter/widgets.dart';
import 'package:material_ui/material_ui.dart' show Scaffold;
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/explore/presentation/widgets/explore_search_field.dart';
import 'package:app/features/explore/presentation/widgets/quick_filters.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';

/// Title row, search surface and quick chips. Opaque so a floating header never shows wallpapers
/// through it.
class ExploreHeader extends StatelessWidget {
  const ExploreHeader({
    required this.title,
    required this.searchText,
    required this.query,
    required this.capabilities,
    required this.onRefresh,
    required this.onClear,
    required this.onChanged,
    super.key,
  });

  final String title;
  final TextEditingController searchText;
  final SearchQuery query;
  final Capabilities capabilities;
  final VoidCallback onRefresh;
  final VoidCallback onClear;
  final ValueChanged<SearchQuery> onChanged;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = MorphTheme.of(context);
    final hasText = query.text.isNotEmpty;
    return ColoredBox(
      color: theme.colorScheme.surface,
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Padding(
            padding: const EdgeInsets.symmetric(
              horizontal: SpacingTokens.space4,
            ),
            child: Row(
              children: [
                MorphIconButton.standard(
                  icon: Icon(AppIcons.menu.regular),
                  tooltip: l10n.exploreMenuTooltip,
                  onPressed: () => Scaffold.maybeOf(context)?.openDrawer(),
                ),
                Expanded(
                  child: Semantics(
                    header: true,
                    child: Text(
                      title,
                      overflow: TextOverflow.ellipsis,
                      style: theme.typeScale.titleLarge.copyWith(
                        color: theme.colorScheme.onSurface,
                      ),
                    ),
                  ),
                ),
                MorphIconButton.standard(
                  icon: Icon(AppIcons.refresh.regular),
                  tooltip: l10n.exploreRefresh,
                  onPressed: onRefresh,
                ),
              ],
            ),
          ),
          Padding(
            padding: const EdgeInsets.symmetric(
              horizontal: SpacingTokens.screenMarginCompact,
              vertical: SpacingTokens.space8,
            ),
            child: ExploreSearchField(
              controller: searchText,
              providerName: title,
              hasText: hasText,
              onClear: onClear,
            ),
          ),
          Padding(
            padding: const EdgeInsets.only(bottom: SpacingTokens.space8),
            child: QuickFilters(
              query: query,
              capabilities: capabilities,
              onChanged: onChanged,
            ),
          ),
        ],
      ),
    );
  }
}
