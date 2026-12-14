# Error handling

How failures are typed, converted, logged and shown. Rules:
[`.agents/rules/general.md`](../../.agents/rules/general.md) §Errors and
[`.agents/rules/rust.md`](../../.agents/rules/rust.md) §Errors. Planned for v0.1.0.

## 1. Layers of error types

```mermaid
flowchart LR
    Mod["Module errors (thiserror):<br/>ProviderError, StorageError, DownloadError, CacheError, NetworkError, ColorError"] --> Core["CoreError (engine)"]
    Core --> Bridge["BridgeError (stable codes)"]
    Bridge --> Kotlin["Kotlin: BridgeException(kind) -> ErrorUiKind -> localised message + action"]
```

- Each module has its own enum with context fields; no `anyhow` in library code, no `Box<dyn Error>`
  in public APIs. `From` conversions live in `error`.
- `CoreError` aggregates and adds a `kind()` returning the stable `ErrorKind` used for state
  machines (`Offline`, `RateLimited`, `Unauthorized`, `AuthRequired`, `Server`, `InvalidQuery`, ...).
- `BridgeError` (the only error type the bridge exposes, serialised as `{"err": {"kind", "retry_after_ms"}}` by `engine_jni`; design-time variants): `Network`, `RateLimited{retry_after_ms}`,
  `Unauthorized`, `NotFound`, `InvalidInput{field}`, `Storage`, `Cancelled`, `Unsupported`,
  `Internal`. Each carries a short redacted `detail` for logs/support, never shown verbatim.

## 2. Mapping table

| Source | CoreError kind | Bridge code | Retryable | UI action |
|---|---|---|---|---|
| Connect/DNS failure | `Offline` | `Network` | yes (manual) | "No connection" + retry |
| Timeout / reset | `Network` | `Network` | yes (auto then manual) | retry |
| HTTP 429 | `RateLimited` | `RateLimited` | after `retry_after` | countdown + retry |
| HTTP 401/403 | `Unauthorized` | `Unauthorized` | no | "API key rejected": edit/remove key |
| Feature needs key | `AuthRequired` | `Unauthorized` (with `requires_key=true` field) | no | "Add API key" |
| HTTP 400 | `InvalidQuery` | `InvalidInput` | no | adjust filters |
| HTTP 404 | `NotFound` | `NotFound` | no | item unavailable |
| HTTP 5xx | `Server` | `Network` | yes | retry |
| Malformed provider JSON | `ProviderProtocol` | `Internal` (logged with provider id and endpoint, no payload) | no | "Provider returned unexpected data" |
| SQLite busy/IO/corrupt | `Storage` | `Storage` | busy: auto retry via `busy_timeout`; others no | recovery screen for corrupt |
| Download validation | `Download(kind)` | `InvalidInput`/`Storage` as applicable | per kind | specific message |
| Cancellation | `Cancelled` | `Cancelled` | n/a | no message |
| Unsupported capability value | `Unsupported` | `Unsupported` | no | should not happen (UI renders from capabilities) |
| Panic | `Internal` | `Internal` | no | generic message, log export offered |

## 3. Rules

- Every failure path has: a typed error, a log entry (redacted), and a user-visible state or an
  explicit reason it is invisible (cancellation, superseded generation).
- Errors in background work (prefetch, thumbnails, cache eviction) are logged and surface only as
  degraded state (placeholder tile), never as modal errors.
- A failed page never discards loaded results ([pagination](pagination.md)).
- Provider response bodies are never logged. Malformed-data errors log the provider id, endpoint
  name, HTTP status and the serde error path.
- Kotlin maps the `ErrorKind` of a `BridgeException` to an `ErrorUiKind` once, in `shared/components`; composables never inspect raw codes.
  User strings come from l10n, keyed by code.
- Panics are caught by `engine_jni` (`catch_unwind`) and returned as `Unexpected`; the core logs the panic location and continues. Repeated panics in one
  session show a "restart recommended" notice.
- Startup failures (migration, DB open) block the app with a recovery screen offering log export and
  "reset local data" behind a confirmation; they are never silently ignored.

## Related

[rust-integration](rust-integration.md) · [networking](networking.md) · [observability](../engineering/observability.md)
