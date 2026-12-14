# Networking

How the Rust core talks to the network: one shared client, TLS, timeouts, rate limiting, retries,
size limits and redaction. Decision record: [ADR-0008](decisions/0008-http-stack-reqwest-tokio.md).
Rules: [`.agents/rules/rust.md`](../../.agents/rules/rust.md) §Networking and
[`.agents/rules/security.md`](../../.agents/rules/security.md). Planned for v0.1.0.

## Client

One `reqwest::Client` (0.13, `rustls`, HTTP/2, gzip, connection pooling) lives in
`engine::infrastructure::net::HttpClient`. Providers, the image cache and downloads receive it; nobody builds
another. The Kotlin app makes no provider requests.

| Setting | Value | Why |
|---|---|---|
| TLS | rustls with bundled Mozilla roots (`webpki-roots`), pre-configured `ClientConfig`; no OpenSSL, no `native-tls` | reqwest's default `rustls` feature uses `rustls-platform-verifier`, which on Android needs a Kotlin component, JNI initialisation and Gradle wiring; avoiding JNI keeps the core pure Rust. Trade-off: user-installed CAs and MITM proxies are not trusted; roots update with app releases ([ADR-0008](decisions/0008-http-stack-reqwest-tokio.md)) |
| Crypto provider | `aws-lc-rs` (reqwest/rustls default; `aws-lc-rs` 1.19.0 released 2026-10-28) unless the v0.1.0 spike shows it cannot be cross-compiled with the NDK in CI; fallback `ring` 0.17.14, whose last release is 2025-03-11 (older than the 12-month maintenance rule, so it needs a documented exception) | Maintenance status checked on crates.io, 2026-12-10 |
| Cleartext | refused. Only `https` URLs accepted; debug builds may allow `http://127.0.0.1`/`10.0.2.2` for the fixture server | [security](security.md) |
| Cookies, system proxy | off | No sessions; no proxy env on Android |
| Redirects | max 5; **cross-host redirects are refused** for any request carrying a credential; image/download requests carry none | Custom headers such as `X-API-Key` are not guaranteed to be stripped on redirect (not verified), so we do not rely on it |
| User-Agent | `WallHub/<version> (Android)` | Identifiable, no device data |
| Host allow-list | `ProviderDescriptor.hosts` plus the debug override; any other host fails with `Unsupported` | Prevents a malicious redirect/URL in provider JSON from reaching arbitrary hosts |
| Credentials | Attached by the provider module as headers (`X-API-Key`), never as query parameters, never on CDN hosts unless the descriptor lists the host as credentialed | Keeps keys out of URLs and logs |

## Timeouts and size limits

| Request class | Connect | Read (inactivity) | Total | Max body |
|---|---|---|---|---|
| Provider JSON | 8 s | 15 s | 20 s | 2 MiB (limit enforced while streaming) |
| Thumbnail | 8 s | 15 s | 30 s | 3 MiB |
| Preview (original shown in detail) | 8 s | 20 s | 90 s | 40 MiB |
| Download | 8 s | 20 s | 10 min | 100 MiB |
| Autocomplete | 5 s | 5 s | 8 s | 256 KiB |

Limits are constants in `net/limits.rs`, tested. Exceeding a limit aborts with
`NetworkError::TooLarge`. `Content-Length` over the limit fails early.

## Rate limiting

Decision: a small in-house limiter (about 120 lines, no dependency) instead of `governor`.

| Need | `governor` | In-house |
|---|---|---|
| Per-provider sustained rate with burst | yes | yes |
| Externally imposed block (`Retry-After` after 429) | no (would need wrapper state) | `blocked_until` field |
| Daily quota counter (Alpha Coders 500/day, planned) | no | counter persisted in `provider_preferences` |
| "Peek" available fraction for prefetch policy | awkward | `available_fraction()` |
| Cancellation-aware wait | via `until_ready` future | same, explicit `CancelToken` |
| Deterministic tests | fake clock available | injected `Clock` |

`RateLimiter { capacity, refill_per_sec, blocked_until, daily: Option<DailyQuota> }` is a token
bucket guarded by a short `std::sync::Mutex`; `acquire(cancel, priority)` returns after the wait or
`Cancelled`; `try_acquire` supports `Prefetch` (never waits). Priorities: `User` before `Prefetch`.

| Provider | Documented limit | Configured budget |
|---|---|---|
| Wallhaven API | 45/min | capacity 6, refill 40/min (about 0.67/s), leaves headroom for clock skew and parallel app instances |
| Alpha Coders (v0.2.0) | 30/min, 500/day, 200 pages | capacity 4, 25/min, daily counter 450 |
| Image hosts | not documented | no rate, concurrency cap 6 for thumbnails, 2 for downloads, 2 for previews |

Image hosts are separate limiter keys from API hosts, so a 429 on the API does not stall thumbnails
already requested, and thumbnail load does not consume API quota. If an image host answers 429/503,
its concurrency drops to 2 for 60 s.

## Retry and backoff

| Outcome | Behaviour |
|---|---|
| Connect failure / DNS | `Offline`, no automatic retry |
| Timeout, connection reset | up to 2 retries, 1 s then 2 s, +-20 % jitter, only when `LoadReason` is not `Prefetch` |
| 5xx | 1 retry after 2 s |
| 429 | no retry; `blocked_until = now + Retry-After` (seconds or HTTP-date, capped 10 min, default 60 s) |
| 401, 403 | `Unauthorized`, no retry, rejected credential not re-sent until changed |
| 400, 404 | `InvalidQuery` / `NotFound`, no retry |
| Redirect to another host | refused |

All waits are cancellable and use the injected clock. Rules for pagination-level retries are in
[pagination](pagination.md#3-mechanisms).

## Redaction

`net::redact` is used by every log call: query parameters named
`apikey|api_key|key|token|access_token|code` and headers `Authorization|X-API-Key|Cookie` are
replaced by `***`; URLs are logged as `host + path` unless debug-level and redacted. Error values
from `reqwest` are mapped to our enums with their URL stripped (`without_url()`) before logging.

## Observability and tests

Each request logs `provider`, `class`, `status`, `elapsed_ms`, `bytes`, `generation`
([observability](../engineering/observability.md)). Tests use the in-process fixture server
(delay, status, truncation, `Retry-After`) and the manual clock; no live network in deterministic suites.

## Related

[provider-system](provider-system.md) · [cache](cache.md) · [downloads](downloads.md) · [security](security.md)
