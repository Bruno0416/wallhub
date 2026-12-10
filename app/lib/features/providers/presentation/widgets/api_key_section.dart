import 'package:app/app/theme/theme.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/providers/presentation/state/api_key_state.dart';
import 'package:app/shared/widgets/confirm_dialog.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/app_icons.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:app/shared/widgets/snack_bar.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// Add, replace or remove the API key of one provider. A saved key is never shown again: the
/// screen only says that a key was added.
class ApiKeySection extends ConsumerStatefulWidget {
  const ApiKeySection({required this.provider, super.key});

  final ProviderInfo provider;

  @override
  ConsumerState<ApiKeySection> createState() => _ApiKeySectionState();
}

class _ApiKeySectionState extends ConsumerState<ApiKeySection> {
  final _controller = TextEditingController();

  String get _id => widget.provider.descriptor.id;

  @override
  void initState() {
    super.initState();
    _controller.addListener(() => setState(() {}));
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  Future<void> _paste() async {
    final data = await Clipboard.getData(Clipboard.kTextPlain);
    final text = data?.text?.trim();
    if (text != null && text.isNotEmpty) _controller.text = text;
  }

  Future<void> _remove() async {
    final l10n = AppLocalizations.of(context);
    final confirmed = await showConfirmDialog(
      context,
      title: l10n.providerScreenRemoveTitle,
      body: l10n.providerScreenRemoveBody,
      confirmLabel: l10n.providerScreenRemove,
    );
    if (!confirmed || !mounted) return;
    try {
      await ref.read(apiKeyProvider(_id).notifier).remove();
    } catch (e) {
      if (mounted) showAppSnackBar(context, errorText(l10n, e));
      return;
    }
    if (mounted) showAppSnackBar(context, l10n.providerScreenRemoved);
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = MorphTheme.of(context);
    final name = widget.provider.descriptor.displayName;
    final hasKey = widget.provider.hasCredential;
    final key = ref.watch(apiKeyProvider(_id));
    ref.listen(apiKeyProvider(_id), (previous, next) {
      if (next.phase == ApiKeyPhase.saved) _controller.clear();
    });
    final validating = key.phase == ApiKeyPhase.validating;
    final canSave = _controller.text.trim().isNotEmpty && !validating;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SectionHeader(title: l10n.providerScreenKeySection),
        MorphListItem(
          headline: hasKey
              ? l10n.providerScreenKeyAdded
              : l10n.providerScreenKeyNone,
          supportingText: l10n.providerScreenKeyIntro(name),
          leading: Icon(AppIcons.key.regular),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(
            horizontal: SpacingTokens.screenMarginCompact,
            vertical: SpacingTokens.space8,
          ),
          child: MorphTextField(
            controller: _controller,
            label: hasKey
                ? l10n.providerScreenKeyFieldNew
                : l10n.providerScreenKeyField,
            obscureText: true,
            enabled: !validating,
            textInputAction: TextInputAction.done,
            onSubmitted: (_) =>
                ref.read(apiKeyProvider(_id).notifier).submit(_controller.text),
            trailing: MorphButton(
              style: MorphButtonStyle.text,
              onPressed: validating ? null : _paste,
              label: Text(l10n.providerScreenPaste),
            ),
          ),
        ),
        _Status(state: key),
        Padding(
          padding: const EdgeInsets.symmetric(
            horizontal: SpacingTokens.screenMarginCompact,
            vertical: SpacingTokens.space8,
          ),
          child: Wrap(
            spacing: SpacingTokens.space8,
            runSpacing: SpacingTokens.space8,
            children: [
              MorphButton(
                onPressed: canSave
                    ? () => ref
                          .read(apiKeyProvider(_id).notifier)
                          .submit(_controller.text)
                    : null,
                label: Text(l10n.providerScreenSave),
              ),
              if (hasKey)
                MorphButton(
                  style: MorphButtonStyle.text,
                  onPressed: validating ? null : _remove,
                  label: Text(l10n.providerScreenRemove),
                ),
            ],
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(
            horizontal: SpacingTokens.screenMarginCompact,
            vertical: SpacingTokens.space8,
          ),
          child: Text(
            l10n.providerScreenPrivacyNote(name),
            style: theme.typeScale.bodySmall.copyWith(
              color: theme.colorScheme.onSurfaceVariant,
            ),
          ),
        ),
      ],
    );
  }
}

class _Status extends StatelessWidget {
  const _Status({required this.state});

  final ApiKeyState state;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = MorphTheme.of(context);
    final extra = ExtraColorRoles.of(context);
    final (String? text, Color color) = switch (state.phase) {
      ApiKeyPhase.idle => (null, theme.colorScheme.onSurfaceVariant),
      ApiKeyPhase.validating => (
        l10n.providerScreenValidating,
        theme.colorScheme.onSurfaceVariant,
      ),
      ApiKeyPhase.saved => (l10n.providerScreenValid, extra.onSuccessContainer),
      ApiKeyPhase.rejected => (
        l10n.providerScreenRejected,
        theme.colorScheme.error,
      ),
      ApiKeyPhase.offline => (
        l10n.providerScreenOffline,
        theme.colorScheme.error,
      ),
      ApiKeyPhase.failed => (
        errorText(l10n, state.error ?? const Object()),
        theme.colorScheme.error,
      ),
    };
    if (text == null) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.symmetric(
        horizontal: SpacingTokens.screenMarginCompact,
      ),
      child: Semantics(
        liveRegion: true,
        child: Text(
          text,
          style: theme.typeScale.bodyMedium.copyWith(color: color),
        ),
      ),
    );
  }
}
