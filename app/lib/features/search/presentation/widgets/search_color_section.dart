import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/navigation/router.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/features/colors/presentation/widgets/color_names.dart';
import 'package:app/features/feed/domain/search_query_copy.dart';
import 'package:app/features/search/presentation/state/search_state.dart';
import 'package:app/features/search/presentation/widgets/search_widgets.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/color_swatch_button.dart';
import 'package:app/shared/widgets/app_icons.dart';

/// The color filter: shows the current palette color and opens the color picker to change it.
/// The picker returns a color of the provider's palette; it never touches a feed.
class SearchColorSection extends ConsumerWidget {
  const SearchColorSection({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final MorphThemeData theme = MorphTheme.of(context);
    final color = ref.watch(searchDraftProvider.select((q) => q.color));
    final notifier = ref.read(searchDraftProvider.notifier);

    Future<void> change() async {
      final picked = await context.push<int?>(
        Routes.colorPicker,
        extra: ref.read(searchDraftProvider).color,
      );
      if (picked != null) {
        notifier.update((q) => q.copyWith(color: () => picked));
      }
    }

    return FilterSection(
      title: l10n.searchSectionColor,
      child: Row(
        children: [
          if (color != null)
            ColorSwatchButton(
              color: Color(0xFF000000 | color),
              selected: false,
              onPressed: change,
              semanticLabel: l10n.searchColorChangeCurrent(
                colorDescription(l10n, color),
              ),
            ),
          Expanded(
            child: Text(
              color == null
                  ? l10n.searchColorNone
                  : colorDescription(l10n, color),
              style: theme.typeScale.bodyLarge.copyWith(
                color: theme.colorScheme.onSurface,
              ),
            ),
          ),
          MorphButton.tonal(
            onPressed: change,
            label: Text(
              color == null ? l10n.searchColorPick : l10n.searchColorChange,
            ),
          ),
          if (color != null)
            Padding(
              padding: const EdgeInsetsDirectional.only(
                start: SpacingTokens.space8,
              ),
              child: MorphIconButton.standard(
                icon: Icon(AppIcons.close.regular),
                semanticLabel: l10n.searchColorRemove,
                tooltip: l10n.searchColorRemove,
                onPressed: () =>
                    notifier.update((q) => q.copyWith(color: () => null)),
              ),
            ),
        ],
      ),
    );
  }
}
