import 'package:app/core/bridge/generated/api/mirror.dart';

/// Wallpaper providers known to the engine, their settings and in-memory credentials.
abstract interface class ProviderRepository {
  Future<List<ProviderInfo>> list();
  Future<ProviderSettings> settings(String providerId);
  Future<void> saveSettings(ProviderSettings settings);

  /// Hands the credential to the engine (memory only); null removes it.
  Future<void> applyCredential(String providerId, String? secret);

  /// Asks the provider whether [secret] is accepted.
  Future<bool> validateCredential(String providerId, String secret);
}
