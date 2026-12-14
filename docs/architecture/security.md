# Security architecture and threat model

Threat model and controls for WallHub. Binding rules:
[`.agents/rules/security.md`](../../.agents/rules/security.md). Credential decision:
[ADR-0009](decisions/0009-credential-storage.md). Reporting: [`SECURITY.md`](../../SECURITY.md).
Requirement areas: NFR-SECURITY, NFR-PRIVACY ([requirements](../product/requirements.md)). Planned for v0.1.0.

## 1. Assets and actors

| Asset | Why it matters |
|---|---|
| Provider API keys (Wallhaven optional key; Alpha Coders key later) | Tied to the user's provider account and its settings (Wallhaven keys expose the user's saved browsing settings and NSFW access) |
| Library data (favorites, folders, history, colour palettes) | Reveals personal taste; includes searches |
| Downloaded images in shared storage | Visible to other apps with media access |
| Signing key and release pipeline | Integrity of what users install (owned by [release docs](../release/secrets.md)) |

| Actor | Capability assumed |
|---|---|
| Network attacker (public Wi-Fi) | Observe/alter traffic not protected by TLS |
| Malicious or compromised provider/CDN | Return crafted JSON, oversized or malformed images, redirects, huge bodies |
| Other apps on the device | Read shared storage, query MediaStore; cannot read app-private files on a non-rooted device |
| Malicious dependency/build tool | Supply-chain compromise |
| Device thief / forensic access | Access to unlocked device only; app does not defend against root |
| The user (mistakes) | Pasting a key into the wrong field, sharing a log |

Out of scope: rooted devices, hostile OS, targeted attacks against Keystore, DRM.

## 2. Controls by area

### Credentials

- Keys are entered by the user, stored only via `KeystoreSecretStore` (AES-256-GCM key in Android Keystore;
  Kotlin side), passed to Rust per session and held in an in-memory `CredentialStore` as
  `Redacted<String>` (`Debug`/`Display` print `***`). Rust never writes them to SQLite, files, logs
  or caches. SQLite may hold only a boolean "credential configured" (`provider_preferences`).
- No developer/shared key in the APK or repository; fake keys in tests (`test-api-key-000`).
- Sent as a header (`X-API-Key`), never in the URL; only to hosts the descriptor marks as
  credentialed; cross-host redirects with credentials are refused ([networking](networking.md)).
- A rejected key (401) is not resent until the user changes it, preventing repeated failures and
  accidental leakage via retries.
- Manifest: `android:allowBackup="false"` and data-extraction rules excluding everything, because a
  restored backup would neither restore Keystore keys nor should it copy the library to cloud
  backups (WallHub has no cloud sync by design).
- OAuth accounts ([ADR-0027](decisions/0027-oauth-account-tokens.md); DeviantArt, implemented
  behind a closed gate): Authorization Code + PKCE S256 as a public client, no client secret
  anywhere; authorization in a Custom Tab (never a WebView); private-use redirect scheme equal to
  the stable application id, received by an activity that is disabled while the gate is closed;
  exact redirect match and constant-time `state` check in the engine. The engine holds tokens in
  memory (`Redacted`, redacted `Debug`) and sends them only as an `Authorization` header to the
  provider's API origin, never to image hosts or in URLs; Kotlin keeps the only persistent copy
  in `KeystoreSecretStore` (`oauth.<provider>`). Disconnect revokes best effort and always forgets
  the grant. Tests use fake tokens (`test-access-000`).

### Logs and diagnostics

- `tracing` with a redaction layer: forbidden fields and parameter names are masked at the
  formatter; URLs logged as host+path; no provider response bodies, no library content (titles,
  queries beyond provider/class) in release logs; file paths reduced to relative names.
- The debug log export is generated on demand from an in-memory ring buffer (last 2,000 events),
  shown to the user and shared only by their action ([observability](../engineering/observability.md)).
- No crash-reporting service or analytics SDK.

### Storage

- SQLite and caches live in app-private storage. No secrets, no image BLOBs
  ([schema](../data/schema.md)). Deleting data: "Clear cache", "Reset local data" (confirmation).
- Hidden tags (v0.7.0, table `hidden_tags`) are personal preferences kept in the same private SQLite
  database; they are never logged and reach a provider only inside a search that provider filters
  itself (Wallhaven `-tag` terms). "Clear all" asks for confirmation ([ADR-0029](decisions/0029-hidden-tags.md)).
- Downloads land in MediaStore/SAF and are, by nature, readable by other apps; the settings screen says so.
- Temp files in `cache_dir/tmp/downloads` are removed on completion, failure, cancel and at startup.
- Permissions: `INTERNET` and `ACCESS_NETWORK_STATE` only; no storage permission of any kind
  (`minSdk` 29, [android-integration](android-integration.md)).

### Network and untrusted input

- HTTPS only, host allow-list per provider, size and time limits, no cookies, redirect rules,
  no certificate pinning (pinning third-party CDN certificates would break on routine rotation
  and offers little for public wallpaper data).
- All provider JSON is parsed by `serde` into strict normalisation structs inside the provider
  module; unknown fields ignored, required ones validated; URLs from JSON must be `https` and on an
  allowed host or the item is dropped with a logged reason.
- Images: validated by magic bytes and size before use. Colour analysis decodes with the `image`
  crate (memory-safe Rust) under `Limits` (max dimensions 8,192, max allocation 64 MiB) after the
  body-size cap; Coil decodes the cached files, so a malformed image fails to decode and is
  evicted rather than crashing the core.
- Opening links: provider/source URLs open in the system browser or a Custom Tab only when the
  scheme is `https`/`http`; the app shows the host before opening because provider fields such as
  Wallhaven's `source` are uploader-controlled. No in-app WebView ([android-integration](android-integration.md)).
- No deep links or custom URL schemes in v0.1.0, no exported components besides the launcher
  activity, no content provider, no `FileProvider` unless sharing is added.

### Supply chain

- `Cargo.lock` and the Gradle version catalog committed; Cargo runs with `--locked`; the `jni` crate is pinned exactly.
- `cargo deny` (licences, advisories, bans such as `openssl-sys`) and `cargo audit` run before each
  release and in a scheduled workflow once adopted; OSV/dependency-update review for Gradle dependencies. Findings are
  triaged in the PR, not ignored ([dependency strategy](dependency-strategy.md)).
- No third-party source code is vendored; the colour engine is written in WallHub
  ([ADR-0021](decisions/0021-independent-colour-engine.md)).
- GitHub Actions pinned by commit SHA ([`.agents/rules/ci-cd.md`](../../.agents/rules/ci-cd.md)).
- Release APK signed only in the `release-signing` environment; verification in the release workflow.

## 3. Threat table

| ID | Threat | Likelihood / impact | Mitigation | Test |
|---|---|---|---|---|
| T1 | API key leaks in logs/URLs/cache | M / H | Header-only, `Redacted`, redaction layer, cache keys carry presence only | Unit tests on redaction; grep test over a captured debug log for the fake key |
| T2 | Key sent to wrong host via redirect or crafted URL | L / H | Host allow-list, no cross-host redirects with credentials | Fixture server redirect test |
| T3 | TLS interception on hostile Wi-Fi | M / M | HTTPS only, rustls verification with bundled roots | Test that http URL is refused |
| T4 | Oversized/malformed response exhausts memory | M / M | Streaming size caps, timeouts, decode limits | Fixture tests for oversize and truncated bodies |
| T5 | Malicious image exploits decoder | L / H | Magic-byte checks, Rust `image` limits, Android platform decoders (updated with the OS) and Coil kept current in the version catalog | Corrupt-image tests; keep Coil updated |
| T6 | SQL injection via search text | L / M | Bound parameters only, no `format!` in SQL | Query tests with hostile strings; lint check |
| T7 | Library exposed via backup/other apps | L / M | `allowBackup=false`, app-private DB | Manifest test |
| T8 | Malicious `source` URL phishing | M / L | Show host before open, `https` only | UI test |
| T9 | Compromised dependency | L / H | Lockfiles, deny/audit, minimal deps, pinned CI actions | CI gates |
| T10 | Provider terms violation (scraping, key sharing) | M / M | Official APIs only, per-provider compliance checklist, no embedded key | Provider compliance review |
| T11 | Secret committed by mistake | M / H | Secret scanning in CI; process in rules (stop, rotate) | CI scan job |
| T13 | OAuth code or token interception (another app claims the redirect, forged callback) | L / H | PKCE S256, 256-bit `state` compared in constant time, exact redirect match, one pending flow with TTL, public client without secret | `deviantart_oauth.rs` (wrong state, wrong redirect, expiry, verifier/challenge), `AccountPlumbingTest` |
| T12 | NSFW content shown unintentionally | M / M | Off by default; gated by key and descriptor; cleared when key removed | Pagination case 13 test |

## 4. Review triggers

Security reviewer role ([`roles.md`](../../.agents/roles/roles.md)) is required for changes to
credentials, OAuth, permissions, file writes, signing, logging, workflows with secrets.

## Related

[networking](networking.md) · [android-integration](android-integration.md) · [`docs/engineering/observability.md`](../engineering/observability.md)
