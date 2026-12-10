import 'package:app/core/bridge/generated/api/mirror.dart';

abstract interface class PreferencesRepository {
  Future<Preferences> load();
  Future<void> save(Preferences preferences);
}
