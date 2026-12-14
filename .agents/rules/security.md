# Security rules

Reference: [`docs/architecture/security.md`](../../docs/architecture/security.md),
[`docs/release/secrets.md`](../../docs/release/secrets.md), [`SECURITY.md`](../../SECURITY.md).

## Secrets and credentials

- No secret ever in: source, Git history, docs, logs, SQLite, SharedPreferences, crash output,
  artifacts, release manifests or test reports.
- User provider credentials (API keys, OAuth tokens) are stored with Android Keystore-backed
  secure storage (`KeystoreSecretStore`, AES-256-GCM, ADR-0009) and passed to Rust per call or held in
  memory only. Rust never persists them.
- No shared/developer API key embedded in the APK. Providers that require a key get the user's
  own key.
- Tests use obviously fake values (`test-api-key-000`).
- Production signing material lives only in the GitHub `release-signing` environment secrets
  (see `docs/release/android-signing.md`). Disposable test keystores are generated at test time
  in a temp dir and deleted.
- If a secret is committed by mistake: stop, tell the owner, rotate it. Do not try to hide it by
  rewriting shared history without the owner's authorization.

## Redaction

- Wrap secrets in a redacting type (Rust `Redacted<T>`, Kotlin class with a redacted `toString()`).
- HTTP logging strips `Authorization`, `X-API-Key`, cookies, and query params named
  `apikey|api_key|key|token|access_token|code`.

## Network and platform

- HTTPS only; no cleartext traffic (`usesCleartextTraffic=false`), except the debug-only fixture
  server on localhost in tests.
- Request the minimum Android permissions. No storage permission when MediaStore/SAF suffice.
- Open external links with the system browser / Custom Tabs; never in an in-app WebView that
  could capture credentials, except the OAuth flow per its ADR.
- OAuth (future DeviantArt): Authorization Code + PKCE S256, public client, no client secret in
  the APK.

## Supply chain

- Lockfiles committed. New dependencies reviewed (licence, maintenance, size) per `general.md`.
- GitHub Actions pinned by full commit SHA (with a `# vX.Y.Z` comment).
- Run available audits (`cargo audit`/`cargo deny` when adopted, dependency-update and OSV review for Gradle dependencies) before a
  release; findings are triaged, not ignored.

## Reviews

Changes touching credentials, OAuth, storage permissions, file writes, signing, workflows with
secrets, or logging require the security reviewer role (`roles/roles.md`).
