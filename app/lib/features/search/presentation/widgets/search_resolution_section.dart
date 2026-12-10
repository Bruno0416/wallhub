import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/features/feed/domain/search_query_copy.dart';
import 'package:app/features/search/presentation/state/search_state.dart';
import 'package:app/features/search/presentation/widgets/search_labels.dart';
import 'package:app/features/search/presentation/widgets/search_widgets.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/core/display/device_screen.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Resolutions offered as one-tap presets.
const resolutionPresets = <Resolution>[
  Resolution(width: 1920, height: 1080),
  Resolution(width: 2560, height: 1440),
  Resolution(width: 3840, height: 2160),
];

/// Largest width or height accepted from the custom input.
const maxResolutionSide = 20000;

/// Parses one side of a custom resolution; null when empty, not a whole number or out of range.
int? parseResolutionSide(String input) {
  final v = int.tryParse(input.trim());
  if (v == null || v < 1 || v > maxResolutionSide) return null;
  return v;
}

enum _ResolutionMode { atLeast, exact }

/// Minimum resolution and/or exact resolutions, depending on the provider's capabilities.
class ResolutionSection extends ConsumerStatefulWidget {
  const ResolutionSection({required this.caps, super.key});

  final Capabilities caps;

  @override
  ConsumerState<ResolutionSection> createState() => _ResolutionSectionState();
}

class _ResolutionSectionState extends ConsumerState<ResolutionSection> {
  late _ResolutionMode _mode;
  bool _customOpen = false;

  @override
  void initState() {
    super.initState();
    final q = ref.read(searchDraftProvider);
    _mode = q.exactResolutions.isNotEmpty || !widget.caps.minResolution
        ? _ResolutionMode.exact
        : _ResolutionMode.atLeast;
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final caps = widget.caps;
    final min = ref.watch(searchDraftProvider.select((q) => q.minResolution));
    final exact = ref.watch(
      searchDraftProvider.select((q) => q.exactResolutions),
    );
    final notifier = ref.read(searchDraftProvider.notifier);
    final screen = deviceScreen(context);
    final mine = Resolution(width: screen.widthPx, height: screen.heightPx);
    final both = caps.minResolution && caps.exactResolutions;

    bool isPreset(Resolution r) => resolutionPresets.contains(r) || r == mine;
    final customMin = min != null && !isPreset(min);
    final showCustomInput =
        _mode == _ResolutionMode.exact || _customOpen || customMin;

    final presets = <(String, Resolution)>[
      for (final r in resolutionPresets) (resolutionText(r.width, r.height), r),
      if (!resolutionPresets.contains(mine))
        (
          l10n.searchResolutionMyScreen(
            resolutionText(mine.width, mine.height),
          ),
          mine,
        ),
    ];

    final List<ChoiceOption> options;
    if (_mode == _ResolutionMode.atLeast) {
      options = [
        ChoiceOption(
          label: l10n.searchResolutionAny,
          selected: min == null && !_customOpen,
          onPressed: () {
            setState(() => _customOpen = false);
            notifier.update((q) => q.copyWith(minResolution: () => null));
          },
        ),
        for (final (label, r) in presets)
          ChoiceOption(
            label: label,
            selected: min == r,
            onPressed: () {
              setState(() => _customOpen = false);
              notifier.update((q) => q.copyWith(minResolution: () => r));
            },
          ),
        ChoiceOption(
          label: l10n.searchResolutionCustom,
          selected: customMin || _customOpen,
          onPressed: () => setState(() => _customOpen = true),
        ),
      ];
    } else {
      final extras = exact.where((r) => !presets.any((p) => p.$2 == r));
      options = [
        for (final (label, r) in presets)
          ChoiceOption(
            label: label,
            selected: exact.contains(r),
            onPressed: () => notifier.update(
              (q) =>
                  q.copyWith(exactResolutions: _toggle(q.exactResolutions, r)),
            ),
          ),
        for (final r in extras)
          ChoiceOption(
            label: resolutionText(r.width, r.height),
            selected: true,
            onPressed: () => notifier.update(
              (q) =>
                  q.copyWith(exactResolutions: _toggle(q.exactResolutions, r)),
            ),
          ),
      ];
    }

    return FilterSection(
      title: l10n.searchSectionResolution,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (both) ...[
            ChoiceWrap(
              options: [
                ChoiceOption(
                  label: l10n.searchResolutionModeAtLeast,
                  selected: _mode == _ResolutionMode.atLeast,
                  onPressed: () {
                    setState(() => _mode = _ResolutionMode.atLeast);
                    notifier.update(
                      (q) => q.copyWith(exactResolutions: const []),
                    );
                  },
                ),
                ChoiceOption(
                  label: l10n.searchResolutionModeExact,
                  selected: _mode == _ResolutionMode.exact,
                  onPressed: () {
                    setState(() {
                      _mode = _ResolutionMode.exact;
                      _customOpen = false;
                    });
                    notifier.update(
                      (q) => q.copyWith(minResolution: () => null),
                    );
                  },
                ),
              ],
            ),
            const SizedBox(height: SpacingTokens.space8),
          ],
          ChoiceWrap(options: options),
          if (showCustomInput) ...[
            const SizedBox(height: SpacingTokens.space8),
            CustomResolutionInput(
              key: ValueKey(_mode),
              initial: _mode == _ResolutionMode.atLeast && customMin
                  ? min
                  : null,
              actionLabel: _mode == _ResolutionMode.atLeast
                  ? l10n.searchResolutionSet
                  : l10n.searchResolutionAdd,
              onSubmit: (r) {
                if (_mode == _ResolutionMode.atLeast) {
                  notifier.update((q) => q.copyWith(minResolution: () => r));
                } else {
                  notifier.update(
                    (q) => q.copyWith(
                      exactResolutions: q.exactResolutions.contains(r)
                          ? q.exactResolutions
                          : [...q.exactResolutions, r],
                    ),
                  );
                }
              },
            ),
          ],
        ],
      ),
    );
  }

  List<Resolution> _toggle(List<Resolution> list, Resolution r) =>
      list.contains(r) ? list.where((e) => e != r).toList() : [...list, r];
}

/// Width and height fields validated as whole numbers; submits only valid values.
class CustomResolutionInput extends StatefulWidget {
  const CustomResolutionInput({
    required this.actionLabel,
    required this.onSubmit,
    this.initial,
    super.key,
  });

  final String actionLabel;
  final Resolution? initial;
  final ValueChanged<Resolution> onSubmit;

  @override
  State<CustomResolutionInput> createState() => _CustomResolutionInputState();
}

class _CustomResolutionInputState extends State<CustomResolutionInput> {
  late final TextEditingController _width = TextEditingController(
    text: widget.initial?.width.toString() ?? '',
  );
  late final TextEditingController _height = TextEditingController(
    text: widget.initial?.height.toString() ?? '',
  );
  bool _attempted = false;

  @override
  void dispose() {
    _width.dispose();
    _height.dispose();
    super.dispose();
  }

  void _submit() {
    final w = parseResolutionSide(_width.text);
    final h = parseResolutionSide(_height.text);
    if (w == null || h == null) {
      setState(() => _attempted = true);
      return;
    }
    setState(() => _attempted = false);
    widget.onSubmit(Resolution(width: w, height: h));
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final wBad =
        (_attempted || _width.text.isNotEmpty) &&
        parseResolutionSide(_width.text) == null;
    final hBad =
        (_attempted || _height.text.isNotEmpty) &&
        parseResolutionSide(_height.text) == null;
    final formatters = [FilteringTextInputFormatter.digitsOnly];

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Expanded(
              child: MorphTextField(
                controller: _width,
                label: l10n.searchResolutionWidth,
                keyboardType: TextInputType.number,
                inputFormatters: formatters,
                textInputAction: TextInputAction.next,
                errorText: wBad ? l10n.searchResolutionInvalid : null,
                onChanged: (_) => setState(() {}),
              ),
            ),
            const Padding(
              padding: EdgeInsets.symmetric(
                horizontal: SpacingTokens.space8,
                vertical: SpacingTokens.space16,
              ),
              child: Text('×'),
            ),
            Expanded(
              child: MorphTextField(
                controller: _height,
                label: l10n.searchResolutionHeight,
                keyboardType: TextInputType.number,
                inputFormatters: formatters,
                textInputAction: TextInputAction.done,
                errorText: hBad ? l10n.searchResolutionInvalid : null,
                onChanged: (_) => setState(() {}),
                onSubmitted: (_) => _submit(),
              ),
            ),
          ],
        ),
        const SizedBox(height: SpacingTokens.space8),
        MorphButton.tonal(onPressed: _submit, label: Text(widget.actionLabel)),
      ],
    );
  }
}
