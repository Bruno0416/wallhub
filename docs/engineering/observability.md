# Observability

What the app records about itself, how secrets are kept out, and how a user can export diagnostics.
WallHub has no telemetry, analytics or crash-reporting service (NFR-PRIVACY-001); observability is
local and user-controlled. Rules: [`.agents/rules/general.md`](../../.agents/rules/general.md) §Errors and
logging, [`.agents/rules/security.md`](../../.agents/rules/security.md) §Redaction. Planned for v0.1.0.

## Logging in Rust

- `tracing` with structured key/value fields; `tracing-subscriber` with two layers:
  1. a **ring buffer layer** keeping the last 2,000 events in memory;
  2. in debug builds only, a console layer (logcat) at `debug`.
- Release default level `info`; the user can switch to `debug` in settings for a session
  (still redacted). No log file is written in release builds.
- A **span per bridge call** (`bridge.feed_open`, `bridge.download_start`, ...) and per provider
  request, carrying `provider`, `generation`, `feed_id`, `job_id`, `endpoint_class`
  (`search|detail|thumb|original|autocomplete`), `status`, `elapsed_ms`, `bytes`, `error_kind`.
- Naming: targets by module (`engine::infrastructure::net`, `::pagination`, ...); event messages are static
  strings, variable data are fields.

## Redaction

Redaction happens in three places so one failure is not enough to leak:

1. **Types**: secrets are `Redacted<T>`; `Debug`/`Display` print `***`.
2. **Formatter layer**: a field-name and value filter masks keys named
   `apikey|api_key|key|token|access_token|code|authorization|x-api-key|cookie`, and URLs are reduced
   to `host + path` (queries dropped) unless at `debug` where known secret parameter names are masked.
3. **Export time**: the exported text is re-scanned for the currently configured credentials (by
   value, kept only in memory) and any hit is replaced; a hit is itself logged as a redaction defect.

Never logged at any level: API keys and tokens, `Authorization`/`X-API-Key` headers, provider
response bodies, user-entered query text beyond a hash, titles or tags of library items, file paths
containing user names. Tests: `T-RU-REDACTION` asserts a fake key (`test-api-key-000`) is absent from
captured logs, errors, DTOs and the database ([testing strategy](testing-strategy.md)).

## Kotlin side

Kotlin code logs through `android.util.Log` with short, code-only messages (error kinds, never
paths, URIs, secrets or response bodies), as `DownloadCommitter` does. Messages are never built
from user input. Uncaught errors are mapped to typed `ErrorKind`s at the bridge and platform
boundaries and are never shown raw to the user ([error handling](../architecture/error-handling.md)).
Forwarding Kotlin logs into the Rust ring buffer is not implemented in v0.1.0.

## Debug log export

Settings > About > "Export diagnostics" (FR-SETTINGS-009 area):

1. Rust renders the ring buffer to text with header (app version, build, Android API level, ABI,
   locale, core version, schema version, enabled providers with capability summary, cache sizes).
2. The text is shown in-app for review and shared only through the Android share sheet by the
   user's action.
3. It contains no credentials and no library content (see above). It may contain provider ids,
   HTTP status codes and hosts.

## Metrics for developers

Not shipped to a server. Counters (requests per provider, cache hits/misses, dropped stale
generations, duplicates dropped, limiter waits, download outcomes) are held in memory, appear in the
diagnostics export and in debug builds' log at shutdown, and are asserted in tests (for example
"exactly one request per page" uses the fixture server counters, not production metrics).

## Related

[security](../architecture/security.md) · [networking](../architecture/networking.md) · [troubleshooting](troubleshooting.md)
