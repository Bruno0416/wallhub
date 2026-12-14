# 0027. OAuth provider accounts: public client with PKCE, engine-held tokens, Keystore copy

- **Status:** Accepted (implementation behind a closed gate; see [DeviantArt](../../providers/deviantart.md))
- **Date:** 2026-12-12
- **Deciders:** owner / orchestrator
- **Related:** [ADR-0009](0009-credential-storage.md) (extends point 6), [ADR-0003](0003-single-active-provider.md), [ADR-0024](0024-kotlin-rust-jni-bridge.md), [security](../security.md), [rust-integration](../rust-integration.md), R-04

## Context

DeviantArt is the first provider that needs a user account instead of an API key. Its API is
OAuth 2.1 only: Authorization Code with PKCE (`S256`), exact redirect URI matching, bearer tokens
only in the `Authorization` header or a POST body, access tokens of about one hour plus a refresh
token. Public clients are documented (no `client_secret`, PKCE as proof of possession), so a
mobile app needs no embedded secret. ADR-0009 point 6 reserved this path and asked for an ADR
before the first OAuth provider.

Constraints: no secret in the APK; tokens never in logs, SQLite, URLs or artifacts; Rust owns
HTTP, so it must hold the access token at call time; only Kotlin can reach the Android Keystore;
refreshes happen inside the engine while the user browses.

## Decision

1. **Public client, PKCE S256** (RFC 7636, RFC 8252). The engine generates a CSPRNG verifier
   (48 random bytes, 64 base64url characters) and a 256-bit `state`, builds the authorize URL and
   keeps one pending flow per provider in memory with a 10-minute TTL. Starting again replaces it.
2. **Browser, not WebView.** Kotlin opens the URL in a Custom Tab (`androidx.browser`).
3. **Private-use redirect scheme** = the stable application id: `io.github.bruno0416.wallhub:/oauth/<provider>`.
   A dedicated activity, disabled in the manifest unless the provider's gate is open, receives it,
   hands the URI to the engine and finishes. Kotlin pre-filters on the exact redirect URI; the
   engine validates it again (exact match, no fragment, single `state`/`code`/`error`), compares
   `state` in constant time, maps `access_denied` to `Cancelled` and a missing code to a failure.
4. **Engine holds the grant** (`Redacted`, memory only) and attaches it only to the provider's API
   origin as an `Authorization: Bearer` header. Image hosts never receive it (downloads go through
   the generic image client). Tokens are refreshed 60 s before expiry, refreshes are serialised,
   a 401/`invalid_token` triggers one refresh and one retry; a second rejection or a refused
   refresh drops the grant and reports `ReconnectRequired`.
5. **Kotlin keeps the only persistent copy** in `SecretStore` (Keystore AES-GCM, ADR-0009) under
   the id `oauth.<provider>`, as the JSON of `OAuthTokens`. The bridge exposes `oauth_tokens` and
   `oauth_restore`; `OAuthStatus.token_revision` changes on every grant change, and Kotlin writes
   the copy when the revision moved: after completion, after disconnect and when the process
   goes to the background. At start-up Kotlin restores the stored grant; an unreadable or
   rejected record is deleted (the user connects again).
6. **Disconnect** revokes best effort (`/oauth2/revoke` with the refresh token) and always forgets
   the grant locally, in the engine and in `SecretStore`.
7. **Gate.** A provider that needs an account is registered by the engine only when its client id
   is non-empty AND an explicit licence-gate flag is true (`project.toml`, plumbed to
   `BuildConfig` and `InitConfig`). Otherwise it is absent from every list and its redirect
   activity cannot receive intents.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Confidential client with the secret in the APK | A shipped secret is public; forbidden by the security rules |
| Client Credentials grant (no user login) | Needs a client secret; DeviantArt documents it for confidential apps |
| Rust persists tokens (file or SQLite) encrypted with its own key | Weaker than Keystore; the key would sit next to the data (same reasoning as ADR-0009) |
| Kotlin attaches tokens and calls the API | Contradicts "HTTP lives in Rust"; Kotlin would parse provider JSON |
| WebView login | RFC 8252 forbids embedded user agents for OAuth; the app could read the password |
| Claimed `https` App Link redirect | Needs a hosted `assetlinks.json` (no WallHub backend) |

## Consequences

- Positive: no secret anywhere; the grant survives restarts in Keystore-backed storage only;
  Kotlin never sees provider JSON; refreshes need no Kotlin round trip.
- Negative / costs: the stored copy can lag a refresh if the process is killed before it goes to
  the background (the next start then refreshes or asks to reconnect); a debug and a release
  build installed together share the redirect scheme, so only one should hold the open gate.
- Follow-ups: record the real DeviantArt responses once a client id exists and the gate opens;
  re-evaluate if DeviantArt publishes Schedule 1 attribution or app-review rules.

## Amendment 2026-12-12 (session 10)

Accepted by the owner's session-10 brief; supersedes points 3, 5 and 7 where they differ.

- **Redirect spelling.** DeviantArt returns the registered `scheme:/path` as `scheme://path` and
  adds `iss` (RFC 9207). Both spellings are the same URI; any other authority, path, query or
  fragment is refused. `iss`, when present, must equal the authorization server's origin.
- **Pending flow persistence.** The engine exports the pending flow (`oauth_pending`) and
  restores it (`oauth_restore_pending`), refusing expired, malformed, superseded and ended flows.
  Kotlin stores it in `SecretStore` under `oauth.pending.<provider>` while it is pending.
- **Persistence on every grant change.** The engine publishes `account_changed` (provider id and
  token revision, never a token) on the event queue; Kotlin writes the stored copy on each event.
  `onStop` remains a fallback. A grant that cannot be stored is revoked.
- **Redirect activity.** Disabled in the manifest and enabled at runtime only while the
  installation has a pending flow, so installed variants never compete for a redirect.
- **Separate gates.** The account gate (`client_id` and (`licence_gate_open` or
  `account_testing`)) is separate from the content gate (`client_id` and `licence_gate_open`).
  An account-only provider exposes only `oauth_*` operations. `account_testing` is honoured only
  by debug and review builds.
