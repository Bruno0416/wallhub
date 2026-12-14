# 0009. Credential storage: Keystore-backed secure storage in Dart, memory-only in Rust

- **Status:** Accepted; amended by [ADR-0026](0026-native-android-frontend.md) (the Dart-side `flutter_secure_storage` is replaced by the native Kotlin `KeystoreSecretStore`; Rust still keeps credentials in memory only); point 6 extended by [ADR-0027](0027-oauth-account-tokens.md) (OAuth accounts).
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Related:** [security](../security.md), [rust-integration](../rust-integration.md), NFR-SECURITY-001, NFR-SECURITY-002, NFR-COMPLIANCE-005, FR-SETTINGS-002

## Context

Some providers accept or require a per-user API key (Wallhaven optional, Alpha Coders required in
v0.2.0); OAuth tokens may follow (DeviantArt, conditional). Keys must never reach source, logs,
SQLite, SharedPreferences or artifacts, and no shared developer key may be embedded in the APK
(provider terms). Rust performs the requests, so it needs the key at call time. Rust cannot reach
the Android Keystore without JNI, which the architecture avoids ([ADR-0008](0008-http-stack-reqwest-tokio.md)).

## Decision

1. Users enter keys in Settings. Dart stores them with `flutter_secure_storage` (11.x), which keeps
   them encrypted with Android Keystore-backed keys.
2. At startup and after every edit Dart calls `set_credential(provider, secret)`; Rust keeps the
   value only in an in-memory `CredentialStore` as `Redacted<String>` and attaches it per request
   as a header to hosts the descriptor marks as credentialed. Rust **never persists** it.
3. SQLite stores at most a boolean "credential configured" flag in `provider_preferences`.
4. A changed or removed key bumps a credential epoch: in-flight requests are cancelled, the
   provider's query cache is purged and auth-gated results are cleared
   ([pagination case 13](../pagination.md#case-13-api-key-changed-or-removed)). A key that returns 401
   is not resent until changed.
5. The Android manifest sets `allowBackup="false"` so Keystore-wrapped data and the library are not
   restored half-way onto another device.
6. OAuth (future): Authorization Code + PKCE S256 as a public client, no client secret in the APK;
   tokens follow the same storage path; a new ADR is required when the first OAuth provider is accepted.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Rust stores the key (SQLite, file) encrypted with its own key | Key management inside the app is weaker than Keystore; the key would sit next to the data it protects |
| Rust talks to Keystore via JNI | JNI crate and init complexity; contradicts the no-JNI stance |
| SQLCipher with a Keystore-wrapped passphrase | Encrypts the whole DB (not needed for non-secret data), adds a native dependency, still needs Keystore from Dart |
| Plain `SharedPreferences` or SQLite columns | Explicitly forbidden by the security rules |
| Do not persist; ask on every launch | Poor usability; keys are long strings |
| Embed a developer key in the APK | Forbidden by provider terms and security rules |

## Consequences

- Positive: standard, audited-by-community storage; Rust code has no persistence surface for
  secrets; one bridge call to rotate keys.
- Negative / costs: the key exists transiently in the Dart heap as a `String` (cannot be zeroised);
  accepted for a private on-device app. Dart and Rust both need redaction discipline.
- Follow-ups: confirm the plugin's minimum SDK and behaviour on API 29 in the v0.1.0 spike; test
  that the fake key never appears in logs ([observability](../../engineering/observability.md)).
