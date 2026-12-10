import 'package:flutter/widgets.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/features/explore/domain/explore_query.dart';
import 'package:app/features/explore/presentation/widgets/explore_labels.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/core/display/device_screen.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Horizontally scrolling quick filters of Explore. Every control comes from the provider's
/// declared capabilities; changes apply immediately through [onChanged].
class QuickFilters extends StatelessWidget {
  const QuickFilters({
    required this.query,
    required this.capabilities,
    required this.onChanged,
    super.key,
  });

  final SearchQuery query;
  final Capabilities capabilities;
  final ValueChanged<SearchQuery> onChanged;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final caps = capabilities;
    final standaloneMin = query.standaloneMinResolution;
    final chips = <Widget>[
      if (caps.sorts.length > 1)
        MorphChip.assist(
          label: l10n.sortLabel(query.sort),
          leading: Icon(AppIcons.sort.regular),
          selected: query.sort != caps.defaultSort,
          onPressed: () => _pickSort(context),
        ),
      if (caps.categories.length > 1)
        for (final category in caps.categories)
          MorphChip.filter(
            label: l10n.categoryLabel(category),
            selected: query.categories.contains(category),
            onPressed: () => onChanged(query.withCategoryToggled(category)),
          ),
      if (caps.orientation != FilterSupport.unsupported)
        MorphChip.assist(
          label: query.orientation == OrientationFilter.any
              ? l10n.exploreOrientationChip
              : l10n.orientationLabel(query.orientation),
          selected: query.orientation != OrientationFilter.any,
          onPressed: () => _pickOrientation(context),
        ),
      if (caps.fitScreen != FilterSupport.unsupported)
        MorphChip.filter(
          label: l10n.exploreFitChip,
          selected: query.fit != null,
          onPressed: () => onChanged(
            query.withFitMyScreen(
              query.fit == null,
              deviceScreen(context),
              caps,
            ),
          ),
        ),
      if (query.color != null)
        MorphChip.input(
          label: l10n.exploreFilterColor(hexOfColor(query.color!)),
          selected: true,
          avatar: _Dot(color: Color(0xFF000000 | query.color!)),
          onDeleted: () => onChanged(query.edit(color: () => null)),
        ),
      if (standaloneMin != null)
        MorphChip.input(
          label: l10n.exploreFilterMinResolution(
            standaloneMin.width,
            standaloneMin.height,
          ),
          selected: true,
          onDeleted: () => onChanged(query.edit(minResolution: () => null)),
        ),
    ];
    return Semantics(
      container: true,
      label: l10n.exploreChipsLabel,
      child: SingleChildScrollView(
        scrollDirection: Axis.horizontal,
        padding: const EdgeInsets.symmetric(
          horizontal: SpacingTokens.screenMarginCompact,
        ),
        child: Row(
          children: [
            for (var i = 0; i < chips.length; i++) ...[
              if (i > 0) const SizedBox(width: SpacingTokens.space8),
              chips[i],
            ],
          ],
        ),
      ),
    );
  }

  Future<void> _pickSort(BuildContext context) async {
    final result =
        await MorphBottomSheet.show<({SortKey sort, TimeRange? range})>(
          context,
          builder: (_) => _SortSheet(
            capabilities: capabilities,
            sort: query.sort,
            range: query.timeRange ?? capabilities.defaultTimeRange,
          ),
        );
    if (result == null) return;
    onChanged(query.withSort(result.sort, capabilities, range: result.range));
  }

  Future<void> _pickOrientation(BuildContext context) async {
    final l10n = AppLocalizations.of(context);
    final result = await MorphBottomSheet.show<OrientationFilter>(
      context,
      builder: (sheetContext) => _OptionSheet<OrientationFilter>(
        title: l10n.exploreOrientationTitle,
        options: [
          for (final o in OrientationFilter.values)
            (value: o, label: l10n.orientationLabel(o)),
        ],
        selected: query.orientation,
      ),
    );
    if (result != null) onChanged(query.edit(orientation: result));
  }
}

class _Dot extends StatelessWidget {
  const _Dot({required this.color});

  final Color color;

  @override
  Widget build(BuildContext context) => SizedBox.square(
    dimension: IconSizeTokens.small,
    child: DecoratedBox(
      decoration: BoxDecoration(
        shape: BoxShape.circle,
        color: color,
        border: Border.all(color: MorphTheme.of(context).colorScheme.outline),
      ),
    ),
  );
}

typedef _Option<T> = ({T value, String label});

class _OptionSheet<T> extends StatelessWidget {
  const _OptionSheet({
    required this.title,
    required this.options,
    required this.selected,
    this.onSelected,
    this.footer,
  });

  final String title;
  final List<_Option<T>> options;
  final T selected;
  final ValueChanged<T>? onSelected;
  final Widget? footer;

  @override
  Widget build(BuildContext context) {
    final theme = MorphTheme.of(context);
    return SafeArea(
      top: false,
      child: SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(
          SpacingTokens.space12,
          SpacingTokens.space0,
          SpacingTokens.space12,
          SpacingTokens.space16,
        ),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(
                SpacingTokens.space16,
                SpacingTokens.space0,
                SpacingTokens.space16,
                SpacingTokens.space8,
              ),
              child: Semantics(
                header: true,
                child: Text(
                  title,
                  style: theme.typeScale.titleMedium.copyWith(
                    color: theme.colorScheme.onSurface,
                  ),
                ),
              ),
            ),
            for (final option in options)
              MorphListItem(
                headline: option.label,
                selected: option.value == selected,
                trailing: option.value == selected
                    ? Icon(AppIcons.check.regular)
                    : null,
                onTap: () {
                  if (onSelected != null) {
                    onSelected!(option.value);
                  } else {
                    Navigator.of(context).pop(option.value);
                  }
                },
              ),
            ?footer,
          ],
        ),
      ),
    );
  }
}

/// Sort choice; picking the top list asks for its time range in the same sheet.
class _SortSheet extends StatefulWidget {
  const _SortSheet({
    required this.capabilities,
    required this.sort,
    required this.range,
  });

  final Capabilities capabilities;
  final SortKey sort;
  final TimeRange? range;

  @override
  State<_SortSheet> createState() => _SortSheetState();
}

class _SortSheetState extends State<_SortSheet> {
  late SortKey _sort = widget.sort;

  void _finish(SortKey sort, TimeRange? range) =>
      Navigator.of(context).pop((sort: sort, range: range));

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final caps = widget.capabilities;
    final ranges = caps.timeRanges;
    final showRanges = _sort == SortKey.toplist && ranges.isNotEmpty;
    return _OptionSheet<SortKey>(
      title: l10n.exploreSortTitle,
      options: [
        for (final s in caps.sorts) (value: s, label: l10n.sortLabel(s)),
      ],
      selected: _sort,
      onSelected: (s) {
        if (s == SortKey.toplist && ranges.isNotEmpty) {
          setState(() => _sort = s);
        } else {
          _finish(s, null);
        }
      },
      footer: showRanges
          ? Padding(
              padding: const EdgeInsets.only(top: SpacingTokens.space8),
              child: _OptionSheet<TimeRange?>(
                title: l10n.exploreTimeRangeTitle,
                options: [
                  for (final r in ranges)
                    (value: r, label: l10n.timeRangeLabel(r)),
                ],
                selected: widget.range,
                onSelected: (r) => _finish(SortKey.toplist, r),
              ),
            )
          : null,
    );
  }
}
