import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/downloads/presentation/state/downloads_state.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Download records for the Downloads tab, newest first. Null until the records have loaded.
final downloadsListProvider = Provider<List<DownloadRecord>?>((ref) {
  final records = ref.watch(downloadsProvider).value;
  if (records == null) return null;
  final list = records.values.toList()
    ..sort((a, b) {
      final byTime = b.createdAt.compareTo(a.createdAt);
      return byTime != 0 ? byTime : b.id.compareTo(a.id);
    });
  return list;
});
