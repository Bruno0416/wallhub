import 'package:app/core/bridge/generated/api/core.dart' as bridge;
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/preferences/domain/preferences_repository.dart';

class BridgePreferencesRepository implements PreferencesRepository {
  const BridgePreferencesRepository();

  @override
  Future<Preferences> load() => bridge.getPreferences();

  @override
  Future<void> save(Preferences preferences) =>
      bridge.setPreferences(preferences: preferences);
}
