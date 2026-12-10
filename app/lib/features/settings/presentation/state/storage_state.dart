import 'package:app/core/bridge/engine.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/images/image_file_source.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Size of the on-device image cache; invalidate after clearing it.
final imageCacheStatsProvider = FutureProvider.autoDispose<CacheStats>((
  ref,
) async {
  await ref.watch(engineProvider.future);
  return ref.read(imageFileSourceProvider).stats();
});
