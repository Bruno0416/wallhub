# 0008. HTTP stack: reqwest and tokio in Rust, rustls with bundled roots, in-house rate limiter

- **Status:** Accepted
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Related:** [networking](../networking.md), [security](../security.md), ADR-0002, ADR-0018, NFR-SECURITY-003, NFR-RELIABILITY-002, NFR-COMPLIANCE-002

## Context

All provider traffic (JSON, thumbnails, originals) is made by the Rust core through one client with
timeouts, limits, cancellation and redaction. Facts checked on 2026-12-10: `reqwest` 0.13.5
(MIT OR Apache-2.0, MSRV 1.85) has 24 feature flags; its default TLS (`default-tls` -> `rustls`)
enables `rustls-platform-verifier` and the `aws-lc-rs` provider; `rustls-platform-verifier`
documents that on Android it needs a Kotlin component, Gradle wiring and JNI initialisation
(<https://docs.rs/rustls-platform-verifier/latest/rustls_platform_verifier/>); `webpki-roots`
1.0.12 (CDLA-Permissive-2.0) bundles Mozilla roots; `tokio` 1.54.1; `ring` 0.17.14 last released
2025-03-11; `governor` 0.10.4.

## Decision

1. `reqwest` 0.13 on `tokio`, **default features off**; features: a rustls backend, `http2`, `gzip`,
   `stream`, `json` (exact set fixed in the v0.1.0 spike). No OpenSSL, no `native-tls`.
2. **TLS roots**: a pre-configured rustls client using bundled `webpki-roots`, to avoid the
   JNI/Kotlin requirement of `rustls-platform-verifier`. Crypto provider `aws-lc-rs`; `ring` only as
   a documented fallback if the NDK build fails (cross-compiling `aws-lc-rs` needs cmake/clang from the NDK; this is a v0.1.0 spike risk).
3. HTTPS only, host allow-list from provider descriptors, no cookies, no system proxy, no
   cross-host redirects for credentialed requests, body-size limits while streaming.
4. **Rate limiting**: a small in-house token bucket with `blocked_until` and daily quota
   ([networking](../networking.md#rate-limiting)), not `governor`.
5. Retries, timeouts and backoff as specified in [networking](../networking.md).

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Dart `http`/`dio` per provider | Violates "no per-provider HTTP clients in Flutter" and would bypass the Rust limiter, cache and cancellation |
| `hyper` directly | More code for the same result; reqwest gives redirects, decompression, pooling |
| `ureq` (blocking) | Blocking I/O needs threads per request; poor fit for cancellation and many concurrent thumbnail fetches |
| `isahc`/libcurl | Native dependency to cross-compile |
| reqwest with `native-tls`/OpenSSL | Cross-compiling OpenSSL for Android adds toolchain weight; prohibited by the stack decision |
| reqwest default (platform verifier) | Requires JNI plus Kotlin component and Gradle repository setup; contradicts the "no JNI crates" goal. Trade-off accepted below |
| `governor` rate limiter | No external block (429), no daily quota, no peek for prefetch policy; the bucket is about 120 lines |

## Consequences

- Positive: one policy point for all traffic, deterministic tests with a fixture server, no JNI.
- Negative / costs: user-installed CA certificates and TLS-intercepting proxies are not trusted;
  root certificates only refresh with app updates (acceptable for a periodically updated private app,
  to be revisited if a root-store incident occurs); `aws-lc-rs` needs cmake and clang (via the NDK) on CI and is a
  v0.1.0 spike risk ([R-18](../../roadmap/risks.md)); the documented fallback is the `ring` crypto provider.
- Follow-ups: v0.1.0 spike confirms the exact reqwest feature set, the preconfigured-TLS API name
  and the cross-compile with NDK 28.2; add `webpki-roots` (CDLA-Permissive-2.0, accepted by the owner:
  licence policy updated) to the `deny.toml` allow-list.
