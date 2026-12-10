import 'package:app/app/theme/theme.dart';
import 'package:app/app/navigation/router.dart' show LibraryTab;
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:flutter/widgets.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// Title row (with the Settings action) and the three-way section switch.
class LibraryHeader extends StatelessWidget {
  const LibraryHeader({
    required this.tab,
    required this.onTabChanged,
    required this.onOpenSettings,
    super.key,
  });

  final LibraryTab tab;
  final ValueChanged<LibraryTab> onTabChanged;
  final VoidCallback onOpenSettings;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = MorphTheme.of(context);
    return ColoredBox(
      color: theme.colorScheme.surface,
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Padding(
            padding: const EdgeInsetsDirectional.only(
              start: SpacingTokens.screenMarginCompact,
              end: SpacingTokens.space4,
            ),
            child: Row(
              children: [
                Expanded(
                  child: Semantics(
                    header: true,
                    child: Text(
                      l10n.libraryTitle,
                      overflow: TextOverflow.ellipsis,
                      style: theme.typeScale.headlineSmall.copyWith(
                        color: theme.colorScheme.onSurface,
                      ),
                    ),
                  ),
                ),
                MorphIconButton.standard(
                  icon: Icon(AppIcons.settings.regular),
                  tooltip: l10n.librarySettingsTooltip,
                  onPressed: onOpenSettings,
                ),
              ],
            ),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(
              SpacingTokens.screenMarginCompact,
              SpacingTokens.space8,
              SpacingTokens.screenMarginCompact,
              SpacingTokens.space12,
            ),
            child: _tabs(context, l10n),
          ),
        ],
      ),
    );
  }

  String _label(AppLocalizations l10n, LibraryTab t) => switch (t) {
    LibraryTab.favorites => l10n.libraryTabFavorites,
    LibraryTab.collections => l10n.libraryTabCollections,
    LibraryTab.downloads => l10n.libraryTabDownloads,
  };

  Widget _tabs(BuildContext context, AppLocalizations l10n) {
    // Large text does not fit a fixed-height segmented control: switch to wrapping chips.
    final largeText = MediaQuery.textScalerOf(context).scale(14) > 20;
    if (largeText) {
      return MorphChipGroup(
        groupLabel: l10n.libraryTabsLabel,
        child: Wrap(
          spacing: SpacingTokens.space8,
          runSpacing: SpacingTokens.space8,
          children: [
            for (final t in LibraryTab.values)
              MorphChip.filter(
                label: _label(l10n, t),
                selected: t == tab,
                onPressed: () => onTabChanged(t),
              ),
          ],
        ),
      );
    }
    return MorphSegmentedToggle<LibraryTab>(
      label: l10n.libraryTabsLabel,
      selected: tab,
      onChanged: onTabChanged,
      options: [
        for (final t in LibraryTab.values)
          MorphSegmentedToggleOption(value: t, label: _label(l10n, t)),
      ],
    );
  }
}
