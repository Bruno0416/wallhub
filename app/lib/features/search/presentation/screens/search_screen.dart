import 'package:flutter/services.dart' show TextInputAction;
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart' show Scaffold;
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/navigation/router.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/features/feed/domain/search_query_copy.dart';
import 'package:app/features/search/domain/search_rules.dart';
import 'package:app/features/search/presentation/state/search_state.dart';
import 'package:app/features/search/presentation/widgets/search_advanced_section.dart';
import 'package:app/features/search/presentation/widgets/search_basic_sections.dart';
import 'package:app/features/search/presentation/widgets/search_color_section.dart';
import 'package:app/features/search/presentation/widgets/search_display_section.dart';
import 'package:app/features/search/presentation/widgets/search_recent_section.dart';
import 'package:app/features/search/presentation/widgets/search_resolution_section.dart';
import 'package:app/features/search/presentation/widgets/search_widgets.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/features/feed/presentation/state/feed_state.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Edits a draft copy of the Explore query. Nothing is requested while editing; "Search" applies
/// the draft to the Explore feed in one operation and returns. Going back keeps the previous query.
/// Every section is built from the active provider's declared capabilities.
class SearchScreen extends ConsumerStatefulWidget {
  const SearchScreen({super.key});

  @override
  ConsumerState<SearchScreen> createState() => _SearchScreenState();
}

class _SearchScreenState extends ConsumerState<SearchScreen> {
  late final TextEditingController _text = TextEditingController(
    text: ref.read(searchDraftProvider).text,
  );
  int _resetEpoch = 0;
  bool _applying = false;

  @override
  void dispose() {
    _text.dispose();
    super.dispose();
  }

  void _leave() {
    if (context.canPop()) {
      context.pop();
    } else {
      context.go(Routes.explore);
    }
  }

  Future<void> _apply(ProviderInfo info) async {
    if (_applying) return;
    _applying = true;
    final caps = info.descriptor.capabilities;
    final settings = ref
        .read(providerSettingsProvider(info.descriptor.id))
        .value;
    final available = {
      for (final r in caps.ratings)
        if (ratingAvailability(
              r,
              hasCredential: info.hasCredential,
              settings: settings,
            ) ==
            RatingAvailability.available)
          r.rating,
    };
    final query = normaliseQuery(
      ref.read(searchDraftProvider),
      caps,
      availableRatings: available,
    );
    await ref.read(searchDraftProvider.notifier).apply(query);
    if (mounted) _leave();
  }

  void _reset(Capabilities caps) {
    ref
        .read(searchDraftProvider.notifier)
        .replace(defaultQuery(caps).copyWith(text: _text.text));
    setState(() => _resetEpoch++);
  }

  void _pickRecent(String text) {
    _text.value = TextEditingValue(
      text: text,
      selection: TextSelection.collapsed(offset: text.length),
    );
    ref
        .read(searchDraftProvider.notifier)
        .update((q) => q.copyWith(text: text));
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final MorphThemeData theme = MorphTheme.of(context);
    final info = ref.watch(activeProviderProvider);
    final caps = info?.descriptor.capabilities;
    final name = info?.descriptor.displayName ?? '';

    return Scaffold(
      backgroundColor: theme.colorScheme.surface,
      body: SafeArea(
        bottom: false,
        child: Column(
          children: [
            Padding(
              padding: const EdgeInsetsDirectional.fromSTEB(
                SpacingTokens.space4,
                SpacingTokens.space8,
                searchMargin,
                0,
              ),
              child: Row(
                children: [
                  MorphIconButton.standard(
                    icon: Icon(AppIcons.back.regular),
                    semanticLabel: l10n.actionBack,
                    tooltip: l10n.actionBack,
                    onPressed: _leave,
                  ),
                  Expanded(
                    child: MorphTextField(
                      controller: _text,
                      autofocus: true,
                      placeholder: l10n.searchFieldHint,
                      label: l10n.searchFieldLabel,
                      showClearButton: true,
                      clearButtonSemanticsLabel: l10n.actionClear,
                      textInputAction: TextInputAction.search,
                      onChanged: (v) => ref
                          .read(searchDraftProvider.notifier)
                          .update((q) => q.copyWith(text: v)),
                      onSubmitted: info == null ? null : (_) => _apply(info),
                    ),
                  ),
                ],
              ),
            ),
            Expanded(
              child: info == null || caps == null
                  ? const Center(child: MorphLoadingIndicator())
                  : ListView(
                      keyboardDismissBehavior:
                          ScrollViewKeyboardDismissBehavior.onDrag,
                      padding: const EdgeInsets.only(
                        bottom: SpacingTokens.space16,
                      ),
                      children: [
                        _ProviderLine(name: name),
                        KeyedSubtree(
                          key: ValueKey(_resetEpoch),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              if (caps.categories.isNotEmpty)
                                CategoriesSection(caps: caps),
                              if (caps.ratings.isNotEmpty)
                                ContentSection(info: info),
                              if (caps.sorts.isNotEmpty)
                                SortSection(caps: caps),
                              if (caps.minResolution || caps.exactResolutions)
                                ResolutionSection(caps: caps),
                              DisplaySection(caps: caps),
                              if (caps.colorPalette.isNotEmpty)
                                const SearchColorSection(),
                              AdvancedSection(caps: caps),
                            ],
                          ),
                        ),
                        RecentSearchesSection(onPick: _pickRecent),
                      ],
                    ),
            ),
            _BottomBar(
              onReset: caps == null ? null : () => _reset(caps),
              onSearch: info == null ? null : () => _apply(info),
            ),
          ],
        ),
      ),
    );
  }
}

class _ProviderLine extends StatelessWidget {
  const _ProviderLine({required this.name});

  final String name;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final MorphThemeData theme = MorphTheme.of(context);
    return Padding(
      padding: const EdgeInsets.fromLTRB(
        searchMargin,
        SpacingTokens.space12,
        searchMargin,
        0,
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            l10n.searchProviderTitle(name),
            style: theme.typeScale.titleMedium.copyWith(
              color: theme.colorScheme.primary,
            ),
          ),
          Text(
            l10n.searchProviderNote(name),
            style: theme.typeScale.bodyMedium.copyWith(
              color: theme.colorScheme.onSurfaceVariant,
            ),
          ),
        ],
      ),
    );
  }
}

/// Reset and the primary action, kept above the keyboard and the system navigation bar.
class _BottomBar extends StatelessWidget {
  const _BottomBar({required this.onReset, required this.onSearch});

  final VoidCallback? onReset;
  final VoidCallback? onSearch;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final MorphColorScheme colors = MorphTheme.of(context).colorScheme;
    return DecoratedBox(
      decoration: BoxDecoration(
        color: colors.surfaceContainer,
        border: Border(top: BorderSide(color: colors.outlineVariant)),
      ),
      child: SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.all(searchMargin),
          child: Row(
            children: [
              MorphButton.outlined(
                onPressed: onReset,
                size: MorphButtonSize.md,
                label: Text(l10n.actionReset),
              ),
              const SizedBox(width: SpacingTokens.space12),
              Expanded(
                child: MorphButton.filled(
                  onPressed: onSearch,
                  size: MorphButtonSize.md,
                  icon: Icon(AppIcons.search.regular),
                  label: Text(l10n.searchApply),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
