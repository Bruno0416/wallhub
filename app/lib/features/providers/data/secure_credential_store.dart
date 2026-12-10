import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:app/features/providers/domain/credential_store.dart';

/// Provider credentials in Android Keystore-backed storage (ADR-0009). Never in SQLite or logs.
class SecureCredentialStore implements CredentialStore {
  SecureCredentialStore([FlutterSecureStorage? storage])
    : _storage = storage ?? const FlutterSecureStorage();

  final FlutterSecureStorage _storage;

  String _key(String providerId) => 'credential.$providerId';

  @override
  Future<String?> read(String providerId) =>
      _storage.read(key: _key(providerId));

  @override
  Future<void> write(String providerId, String secret) =>
      _storage.write(key: _key(providerId), value: secret);

  @override
  Future<void> delete(String providerId) =>
      _storage.delete(key: _key(providerId));
}
