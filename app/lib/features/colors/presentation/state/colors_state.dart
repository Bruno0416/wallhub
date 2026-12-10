import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:app/features/feed/domain/search_query_copy.dart';
import 'package:app/features/feed/presentation/state/feed_state.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Feed context of the Colors destination (independent of Explore).
const colorsContext = 'colors';

/// The color the user asked for and the provider palette color actually used as the filter.
class ColorSelection {
  const ColorSelection({
    required this.requested,
    required this.matched,
    required this.quality,
  });

  factory ColorSelection.fromMatch(ColorMatch m) => ColorSelection(
    requested: m.requested,
    matched: m.matched,
    quality: m.quality,
  );

  final int requested;
  final int matched;
  final ColorMatchQuality quality;
}

/// Color picked on the Colors destination, per provider. Null means "pick a color" (nothing
/// is requested). Selecting opens the provider's colors feed with the matched palette color.
class ColorsSelectionNotifier extends Notifier<ColorSelection?> {
  ColorsSelectionNotifier(this.providerId);

  final String providerId;

  @override
  ColorSelection? build() => null;

  FeedKey get _key => (providerId: providerId, context: colorsContext);

  void select(ColorMatch match) {
    state = ColorSelection.fromMatch(match);
    final caps = ref.read(activeProviderProvider)?.descriptor.capabilities;
    final feed = ref.read(feedProvider(_key));
    if (feed.query.color == match.matched &&
        feed.initialised &&
        feed.load != FeedLoad.error) {
      return; // same filter already on screen
    }
    final query = defaultQuery(caps).copyWith(color: () => match.matched);
    unawaited(
      ref.read(feedProvider(_key).notifier).open(query).catchError((Object e) {
        debugPrint('colors feed could not open: ${e.runtimeType}');
      }),
    );
  }

  void clear() => state = null;
}

final colorsSelectionProvider =
    NotifierProvider.family<ColorsSelectionNotifier, ColorSelection?, String>(
      ColorsSelectionNotifier.new,
    );
