import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/errors/error_text.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/l10n/app_localizations.dart';
import 'package:app/shared/widgets/section_header.dart';
import 'package:app/shared/widgets/snack_bar.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:morph_expressive/morph_expressive.dart';

/// Content type switches from the provider's declared ratings. A rating that needs an API key
/// cannot be turned on without one, and at least one rating always stays on.
class ContentRatingsSection extends ConsumerWidget {
  const ContentRatingsSection({required this.provider, super.key});

  final ProviderInfo provider;

  static String ratingLabel(AppLocalizations l10n, ContentRating rating) =>
      switch (rating) {
        ContentRating.safe => l10n.providerScreenRatingSafe,
        ContentRating.sketchy => l10n.providerScreenRatingSketchy,
        ContentRating.restricted => l10n.providerScreenRatingRestricted,
      };

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final id = provider.descriptor.id;
    final ratings = provider.descriptor.capabilities.ratings;
    final settings = ref.watch(providerSettingsProvider(id)).value;
    if (ratings.isEmpty || settings == null) return const SizedBox.shrink();
    final enabled = settings.enabledRatings;

    Future<void> change(ContentRating rating, bool on) async {
      final next = [
        for (final r in ContentRating.values)
          if (r == rating ? on : enabled.contains(r)) r,
      ];
      try {
        await ref
            .read(providerSettingsProvider(id).notifier)
            .save(ProviderSettings(providerId: id, enabledRatings: next));
      } catch (e) {
        if (context.mounted) showAppSnackBar(context, errorText(l10n, e));
      }
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SectionHeader(title: l10n.providerScreenRatingsSection),
        for (final capability in ratings)
          Builder(
            builder: (context) {
              final rating = capability.rating;
              final isOn = enabled.contains(rating);
              final needsKey =
                  capability.requiresAuth && !provider.hasCredential;
              final isLast = isOn && enabled.length == 1;
              final locked = (needsKey && !isOn) || isLast;
              final label = ratingLabel(l10n, rating);
              return MorphListItem(
                headline: label,
                supportingText: needsKey
                    ? l10n.providerScreenRestrictedNeedsKey
                    : (isLast ? l10n.providerScreenKeepOne : null),
                enabled: !locked,
                trailing: MorphSwitch(
                  value: isOn,
                  semanticLabel: label,
                  onChanged: locked ? null : (value) => change(rating, value),
                ),
                onTap: locked ? null : () => change(rating, !isOn),
              );
            },
          ),
      ],
    );
  }
}
