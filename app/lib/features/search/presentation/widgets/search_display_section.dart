import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:app/features/feed/domain/search_query_copy.dart';
import 'package:app/features/search/presentation/state/search_state.dart';
import 'package:app/features/search/presentation/widgets/search_labels.dart';
import 'package:app/features/search/presentation/widgets/search_widgets.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/core/display/device_screen.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Aspect ratios offered as presets (when the provider filters by ratio).
const ratioPresets = <AspectRatioSpec>[
  AspectRatioSpec(width: 16, height: 9),
  AspectRatioSpec(width: 16, height: 10),
  AspectRatioSpec(width: 21, height: 9),
  AspectRatioSpec(width: 4, height: 3),
  AspectRatioSpec(width: 3, height: 2),
  AspectRatioSpec(width: 9, height: 16),
];

const _fitChoices = [
  FitClass.any,
  FitClass.perfect,
  FitClass.excellent,
  FitClass.compatible,
  FitClass.flexible,
];

/// Fit to this device, orientation and aspect ratio. Controls the provider cannot honour are not
/// built; local-only ones say they apply to loaded results.
class DisplaySection extends ConsumerWidget {
  const DisplaySection({required this.caps, super.key});

  final Capabilities caps;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final fit = ref.watch(searchDraftProvider.select((q) => q.fit));
    final orientation = ref.watch(
      searchDraftProvider.select((q) => q.orientation),
    );
    final ratios = ref.watch(searchDraftProvider.select((q) => q.ratios));
    final notifier = ref.read(searchDraftProvider.notifier);
    final screen = deviceScreen(context);

    final showFit = caps.fitScreen != FilterSupport.unsupported;
    final showOrientation = caps.orientation != FilterSupport.unsupported;
    final showRatios = caps.ratios;
    if (!showFit && !showOrientation && !showRatios) {
      return const SizedBox.shrink();
    }

    final fitClass = fit?.maxClass ?? FitClass.any;
    return FilterSection(
      title: l10n.searchSectionDisplay,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (showFit) ...[
            SubLabel(l10n.searchFitTitle),
            ChoiceWrap(
              options: [
                for (final c in _fitChoices)
                  ChoiceOption(
                    label: fitClassLabel(l10n, c),
                    selected: fitClass == c,
                    onPressed: () => notifier.update(
                      (q) => q.copyWith(
                        fit: () => c == FitClass.any
                            ? null
                            : FitFilter(
                                screen: screen,
                                maxClass: c,
                                allowUpscaling: q.fit?.allowUpscaling ?? false,
                              ),
                      ),
                    ),
                  ),
              ],
            ),
            HintText(
              l10n.searchFitHelp(
                resolutionText(screen.widthPx, screen.heightPx),
              ),
            ),
            if (fit != null) ...[
              const SizedBox(height: 4),
              ChoiceWrap(
                options: [
                  ChoiceOption(
                    label: l10n.searchFitUpscaling,
                    selected: fit.allowUpscaling,
                    onPressed: () => notifier.update(
                      (q) => q.copyWith(
                        fit: () => FitFilter(
                          screen: fit.screen,
                          maxClass: fit.maxClass,
                          allowUpscaling: !fit.allowUpscaling,
                        ),
                      ),
                    ),
                  ),
                ],
              ),
            ],
            if (caps.fitScreen == FilterSupport.localRefinement)
              HintText(l10n.searchLocalNote),
          ],
          if (showOrientation) ...[
            SubLabel(l10n.searchOrientationTitle),
            ChoiceWrap(
              options: [
                for (final o in OrientationFilter.values)
                  ChoiceOption(
                    label: orientationLabel(l10n, o),
                    selected: orientation == o,
                    onPressed: () =>
                        notifier.update((q) => q.copyWith(orientation: o)),
                  ),
              ],
            ),
            if (caps.orientation == FilterSupport.localRefinement)
              HintText(l10n.searchLocalNote),
          ],
          if (showRatios) ...[
            SubLabel(l10n.searchRatioTitle),
            ChoiceWrap(
              options: [
                for (final r in ratioPresets)
                  ChoiceOption(
                    label: '${r.width}:${r.height}',
                    selected: ratios.contains(r),
                    onPressed: () => notifier.update(
                      (q) => q.copyWith(
                        ratios: q.ratios.contains(r)
                            ? q.ratios.where((e) => e != r).toList()
                            : [...q.ratios, r],
                      ),
                    ),
                  ),
              ],
            ),
          ],
        ],
      ),
    );
  }
}
