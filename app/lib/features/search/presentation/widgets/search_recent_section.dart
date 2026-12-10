import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/features/search/presentation/state/search_state.dart';
import 'package:app/features/search/presentation/widgets/search_widgets.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Recent searches of the active provider (stored on this device). Tap fills the field; swipe or
/// the delete icon removes one; "Clear all" empties the history.
class RecentSearchesSection extends ConsumerStatefulWidget {
  const RecentSearchesSection({required this.onPick, super.key});

  final ValueChanged<String> onPick;

  @override
  ConsumerState<RecentSearchesSection> createState() =>
      _RecentSearchesSectionState();
}

class _RecentSearchesSectionState extends ConsumerState<RecentSearchesSection> {
  final Set<int> _removed = {};
  bool _cleared = false;

  Future<void> _delete(SearchHistoryEntry entry) async {
    setState(() => _removed.add(entry.id));
    await deleteRecentSearch(ref, entry.id);
  }

  Future<void> _clear() async {
    setState(() => _cleared = true);
    await clearRecentSearches(ref);
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final MorphThemeData theme = MorphTheme.of(context);
    final recent = ref.watch(recentSearchesProvider);

    return recent.when(
      loading: () => const SizedBox.shrink(),
      error: (e, _) => Padding(
        padding: const EdgeInsets.all(searchMargin),
        child: Text(
          errorText(l10n, e),
          style: theme.typeScale.bodyMedium.copyWith(
            color: theme.colorScheme.error,
          ),
        ),
      ),
      data: (all) {
        final entries = _cleared
            ? const <SearchHistoryEntry>[]
            : all.where((e) => !_removed.contains(e.id)).toList();
        if (entries.isEmpty) return const SizedBox.shrink();
        return Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            SectionHeader(
              title: l10n.searchSectionRecent,
              padding: const EdgeInsetsDirectional.fromSTEB(
                searchMargin,
                SpacingTokens.space16,
                searchMargin,
                0,
              ),
              trailing: MorphButton.text(
                onPressed: _clear,
                child: Text(l10n.searchRecentClear),
              ),
            ),
            for (final entry in entries)
              Dismissible(
                key: ValueKey('recent-${entry.id}'),
                onDismissed: (_) => _delete(entry),
                child: _RecentRow(
                  text: entry.text,
                  onTap: () => widget.onPick(entry.text),
                  onDelete: () => _delete(entry),
                ),
              ),
          ],
        );
      },
    );
  }
}

class _RecentRow extends StatelessWidget {
  const _RecentRow({
    required this.text,
    required this.onTap,
    required this.onDelete,
  });

  final String text;
  final VoidCallback onTap;
  final VoidCallback onDelete;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final MorphThemeData theme = MorphTheme.of(context);
    return Row(
      children: [
        Expanded(
          child: MorphTappable(
            onTap: onTap,
            semanticLabel: text,
            excludeSemantics: true,
            builder: (context, state) => ConstrainedBox(
              constraints: const BoxConstraints(
                minHeight: SpacingTokens.touchTarget,
              ),
              child: Padding(
                padding: const EdgeInsetsDirectional.only(start: searchMargin),
                child: Row(
                  children: [
                    Icon(
                      AppIcons.history.regular,
                      size: IconSizeTokens.medium,
                      color: theme.colorScheme.onSurfaceVariant,
                    ),
                    const SizedBox(width: SpacingTokens.space16),
                    Expanded(
                      child: Text(
                        text,
                        style: theme.typeScale.bodyLarge.copyWith(
                          color: theme.colorScheme.onSurface,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
        MorphIconButton.standard(
          icon: Icon(AppIcons.close.regular),
          semanticLabel: l10n.searchRecentDelete(text),
          tooltip: l10n.searchRecentDelete(text),
          onPressed: onDelete,
        ),
      ],
    );
  }
}
