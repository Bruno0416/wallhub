import 'package:app/core/bridge/generated/api/core.dart' as bridge;
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/bridge/generated/api/providers.dart' as bridge;
import 'package:app/features/providers/domain/provider_repository.dart';

class BridgeProviderRepository implements ProviderRepository {
  const BridgeProviderRepository();

  @override
  Future<List<ProviderInfo>> list() => bridge.listProviders();

  @override
  Future<ProviderSettings> settings(String providerId) =>
      bridge.getProviderSettings(providerId: providerId);

  @override
  Future<void> saveSettings(ProviderSettings settings) =>
      bridge.setProviderSettings(settings: settings);

  @override
  Future<void> applyCredential(String providerId, String? secret) =>
      bridge.setCredential(providerId: providerId, secret: secret);

  @override
  Future<bool> validateCredential(String providerId, String secret) =>
      bridge.validateCredential(providerId: providerId, secret: secret);
}
