import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:app/core/bridge/engine.dart';
import 'package:app/features/preferences/domain/preferences_repository.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

final preferencesRepositoryProvider = Provider<PreferencesRepository>(
  (ref) => throw UnimplementedError('bound in app/bootstrap/dependencies.dart'),
);

/// App preferences persisted in SQLite through the core.
class PreferencesNotifier extends AsyncNotifier<Preferences> {
  @override
  Future<Preferences> build() async {
    await ref.watch(engineProvider.future);
    return ref.read(preferencesRepositoryProvider).load();
  }

  /// Applies immediately, persists, and rolls back if saving fails.
  Future<void> change(Preferences Function(Preferences current) change) async {
    final current = state.value;
    if (current == null) return;
    final next = change(current);
    state = AsyncData(next);
    try {
      await ref.read(preferencesRepositoryProvider).save(next);
    } catch (e) {
      state = AsyncData(current);
      rethrow;
    }
  }
}

final preferencesProvider =
    AsyncNotifierProvider<PreferencesNotifier, Preferences>(
      PreferencesNotifier.new,
    );

extension PreferencesCopy on Preferences {
  Preferences copyWith({
    ThemePreference? theme,
    String? Function()? locale,
    GridDensity? density,
    bool? searchHistoryEnabled,
    DuplicatePolicy? duplicatePolicy,
  }) => Preferences(
    theme: theme ?? this.theme,
    locale: locale != null ? locale() : this.locale,
    density: density ?? this.density,
    searchHistoryEnabled: searchHistoryEnabled ?? this.searchHistoryEnabled,
    duplicatePolicy: duplicatePolicy ?? this.duplicatePolicy,
  );
}
