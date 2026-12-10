import 'package:flutter/services.dart' show TextInputAction;
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/features/feed/domain/search_query_copy.dart';
import 'package:app/features/search/presentation/state/search_state.dart';
import 'package:app/features/search/presentation/widgets/search_widgets.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Collapsed by default: required/excluded tags, uploader and file type.
class AdvancedSection extends ConsumerStatefulWidget {
  const AdvancedSection({required this.caps, super.key});

  final Capabilities caps;

  @override
  ConsumerState<AdvancedSection> createState() => _AdvancedSectionState();
}

class _AdvancedSectionState extends ConsumerState<AdvancedSection> {
  bool _expanded = false;
  late final TextEditingController _uploader;

  @override
  void initState() {
    super.initState();
    _uploader = TextEditingController(
      text: ref.read(searchDraftProvider).uploader ?? '',
    );
  }

  @override
  void dispose() {
    _uploader.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final caps = widget.caps;
    final hasAny =
        caps.tagFilters || caps.uploaderFilter || caps.fileTypes.isNotEmpty;
    if (!hasAny) return const SizedBox.shrink();

    final MorphThemeData theme = MorphTheme.of(context);
    final query = ref.watch(searchDraftProvider);
    final notifier = ref.read(searchDraftProvider.notifier);

    return Padding(
      padding: const EdgeInsets.only(bottom: SpacingTokens.space8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          MorphTappable(
            onTap: () => setState(() => _expanded = !_expanded),
            semanticLabel: l10n.searchSectionAdvanced,
            semanticToggled: _expanded,
            excludeSemantics: true,
            builder: (context, state) => ConstrainedBox(
              constraints: const BoxConstraints(
                minHeight: SpacingTokens.touchTarget,
              ),
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: searchMargin),
                child: Row(
                  children: [
                    Expanded(
                      child: Text(
                        l10n.searchSectionAdvanced,
                        style: theme.typeScale.titleSmall.copyWith(
                          color: theme.colorScheme.onSurfaceVariant,
                        ),
                      ),
                    ),
                    RotatedBox(
                      quarterTurns: _expanded ? 1 : 0,
                      child: Icon(
                        AppIcons.chevronRight.regular,
                        size: IconSizeTokens.medium,
                        color: theme.colorScheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
          if (_expanded)
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: searchMargin),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  if (caps.tagFilters) ...[
                    TagEditor(
                      label: l10n.searchRequiredTags,
                      tags: query.requiredTags,
                      onChanged: (t) =>
                          notifier.update((q) => q.copyWith(requiredTags: t)),
                    ),
                    const SizedBox(height: SpacingTokens.space8),
                    TagEditor(
                      label: l10n.searchExcludedTags,
                      tags: query.excludedTags,
                      onChanged: (t) =>
                          notifier.update((q) => q.copyWith(excludedTags: t)),
                    ),
                  ],
                  if (caps.uploaderFilter) ...[
                    const SizedBox(height: SpacingTokens.space8),
                    MorphTextField(
                      controller: _uploader,
                      label: l10n.searchUploader,
                      showClearButton: true,
                      clearButtonSemanticsLabel: l10n.actionClear,
                      onChanged: (v) => notifier.update(
                        (q) => q.copyWith(
                          uploader: () => v.trim().isEmpty ? null : v.trim(),
                        ),
                      ),
                    ),
                  ],
                  if (caps.fileTypes.isNotEmpty) ...[
                    SubLabel(l10n.searchFileType),
                    ChoiceWrap(
                      options: [
                        ChoiceOption(
                          label: l10n.searchFileTypeAny,
                          selected: query.fileType == null,
                          onPressed: () => notifier.update(
                            (q) => q.copyWith(fileType: () => null),
                          ),
                        ),
                        for (final t in caps.fileTypes)
                          ChoiceOption(
                            label: switch (t) {
                              FileType.png => l10n.searchFileTypePng,
                              FileType.jpeg => l10n.searchFileTypeJpeg,
                            },
                            selected: query.fileType == t,
                            onPressed: () => notifier.update(
                              (q) => q.copyWith(fileType: () => t),
                            ),
                          ),
                      ],
                    ),
                  ],
                ],
              ),
            ),
        ],
      ),
    );
  }
}

/// A text field that turns entered text into removable tag chips.
class TagEditor extends StatefulWidget {
  const TagEditor({
    required this.label,
    required this.tags,
    required this.onChanged,
    super.key,
  });

  final String label;
  final List<String> tags;
  final ValueChanged<List<String>> onChanged;

  @override
  State<TagEditor> createState() => _TagEditorState();
}

class _TagEditorState extends State<TagEditor> {
  final TextEditingController _controller = TextEditingController();

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  void _add() {
    final tag = _controller.text.trim();
    if (tag.isEmpty) return;
    _controller.clear();
    if (widget.tags.contains(tag)) return;
    widget.onChanged([...widget.tags, tag]);
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        MorphTextField(
          controller: _controller,
          label: widget.label,
          textInputAction: TextInputAction.done,
          onSubmitted: (_) => _add(),
          trailing: MorphIconButton.standard(
            icon: Icon(AppIcons.add.regular),
            semanticLabel: l10n.searchTagAdd,
            tooltip: l10n.searchTagAdd,
            onPressed: _add,
          ),
        ),
        if (widget.tags.isNotEmpty)
          Padding(
            padding: const EdgeInsets.only(top: SpacingTokens.space8),
            child: Wrap(
              spacing: SpacingTokens.space8,
              runSpacing: SpacingTokens.space4,
              children: [
                for (final tag in widget.tags)
                  MorphChip.input(
                    label: tag,
                    onDeleted: () => widget.onChanged(
                      widget.tags.where((t) => t != tag).toList(),
                    ),
                  ),
              ],
            ),
          ),
      ],
    );
  }
}
