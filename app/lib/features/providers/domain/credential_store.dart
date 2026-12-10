/// Persistent, encrypted storage for provider credentials (never SQLite, never logs).
abstract interface class CredentialStore {
  Future<String?> read(String providerId);
  Future<void> write(String providerId, String secret);
  Future<void> delete(String providerId);
}
