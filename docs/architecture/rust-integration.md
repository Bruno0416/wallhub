# Rust integration (Kotlin to engine)

How the native Android app talks to the Rust engine. Decision record:
[ADR-0024](decisions/0024-kotlin-rust-jni-bridge.md).

## Components

| Piece | Location |
|---|---|
| JNI crate (`libengine_jni.so`) | `rust/crates/engine_jni` |
| Method dispatch (pure Rust) | `engine_jni/src/dispatch.rs` |
| Registry, cancellation, event queue | `engine_jni/src/{bridge,registry,events}.rs` |
| JNI exports (only unsafe code) | `engine_jni/src/jni_shim.rs` |
| Kotlin bridge | `android/.../core/bridge` (`NativeEngine`, `EngineClient`, `NativeEngineClient`, `EngineApi`, `Envelope`) |
| Kotlin data model | `android/.../core/model` |
| Golden fixtures | `rust/crates/engine_jni/tests/fixtures/*.json` |

## JNI contract

Class `io.github.bruno0416.app.core.bridge.NativeEngine`:

| Function | Contract |
|---|---|
| `nativeInit(configJson): String` | Config `{data_dir, cache_dir, user_agent, debug_base_urls?}`. Idempotent. Envelope with `CoreInfo`. `debug_base_urls` (provider id to URL) is ignored in release engine builds. |
| `nativeCall(requestId: Long, method, payloadJson): String` | Blocking, `Dispatchers.IO` only. Envelope result. Empty payload is `{}`. |
| `nativeCancel(requestId: Long)` | Aborts that request; it returns the `Cancelled` envelope. Unknown ids are remembered once. |
| `nativeNextEvent(timeoutMs: Long): String?` | Next `DownloadEvent` JSON, `null` on timeout. |

Envelope: `{"ok": <value>}` or `{"err": {"kind": "<ErrorKind>", "retry_after_ms": <u64|null>}}`.
`ErrorKind` values are listed in `fixtures/ErrorKind.all.json`. Invalid JSON, a missing
required parameter or an unknown method return `InvalidInput`. A panic returns `Unexpected`.
Calling before `nativeInit` returns `Unexpected`.

Request ids must be unique per process (Kotlin uses an `AtomicLong`).

## Method table

Payload keys are the parameter names. `()` results are `null`; `Option` results are `null` when
absent; optional parameters may be omitted. The engine exposes 57 methods (`dispatch::METHODS`);
`provider_collections`, `catalog_status` and `catalog_refresh` were removed in v0.5.0 with the
curated catalogues (D-0501) and now answer `InvalidInput` like any unknown method.

| Method | Payload | Result |
|---|---|---|
| `set_credential` | `provider_id`, `secret?` | `()` |
| `validate_credential` | `provider_id`, `secret` | `bool` |
| `oauth_start` | `provider_id` | `OAuthStart` (authorize URL; replaces a pending flow) |
| `oauth_complete` | `provider_id`, `callback_uri` | `OAuthStatus` |
| `oauth_status` | `provider_id` | `OAuthStatus` |
| `oauth_cancel` | `provider_id` | `OAuthStatus` |
| `oauth_disconnect` | `provider_id` | `OAuthStatus` (revokes best effort, always forgets) |
| `oauth_tokens` | `provider_id` | `OAuthTokens?` (secret; for `SecretStore` only, [ADR-0027](decisions/0027-oauth-account-tokens.md)) |
| `oauth_restore` | `provider_id`, `tokens?` | `OAuthStatus` |
| `get_preferences` | none | `Preferences` |
| `set_preferences` | `preferences` | `()` |
| `get_provider_settings` | `provider_id` | `ProviderSettings` |
| `set_provider_settings` | `settings` | `()` |
| `feed_open` | `provider_id`, `context`, `query` | `FeedHandle` |
| `feed_next_page` | `feed_id`, `generation` | `FeedPage` |
| `feed_close` | `feed_id` | `()` |
| `favorite_set` | `summary`, `favorite` | `bool` |
| `favorite_keys` | none | `[WallpaperKey]` |
| `favorites_list` | `sort`, `offset`, `limit` | `[LibraryItem]` |
| `folders_list` | none | `[Folder]` |
| `folder_create` | `name` | `Folder` |
| `folder_rename` | `folder_id`, `name` | `Folder` |
| `folder_delete` | `folder_id` | `()` |
| `folder_items` | `folder_id`, `sort`, `offset`, `limit` | `[LibraryItem]` |
| `folder_add` | `folder_id`, `summary` | `()` |
| `folder_remove` | `folder_id`, `key` | `()` |
| `folders_containing` | `key` | `[i64]` |
| `history_add` | `provider_id`, `text` | `()` |
| `history_list` | `provider_id`, `limit` | `[SearchHistoryEntry]` |
| `history_delete` | `id` | `()` |
| `history_clear` | none | `()` |
| `download_start` | `summary` | `DownloadRecord`; `DownloadNotAuthorized` when the provider's `capabilities.download` is not `Authorized` |
| `download_cancel` | `download_id` | `()` |
| `download_retry` | `download_id` | `DownloadRecord` |
| `downloads_list` | none | `[DownloadRecord]` |
| `download_find` | `key` | `DownloadRecord?` |
| `downloads_pending_commits` | none | `[CommitRequest]` |
| `download_commit_done` | `download_id`, `content_uri` | `DownloadRecord` |
| `download_commit_failed` | `download_id`, `kind` (`ErrorKind`) | `DownloadRecord` |
| `download_mark_missing` | `download_id` | `DownloadRecord` |
| `download_remove_record` | `download_id` | `()` |
| `list_providers` | none | `[ProviderInfo]` |
| `wallpaper_detail` | `provider_id`, `external_id` | `WallpaperDetail` (retired providers: the saved library snapshot, `NotFound` otherwise; never a request to the former API) |
| `image_file` | `provider_id`, `url`, `kind` (`ImageKind`) | `String` (absolute path); `ContentRestricted` for a URL outside the provider's image hosts (retired NexWall has none) |
| `tag_suggestions` | `provider_id`, `term`, `catalog?` | `[TagSuggestion]` |
| `provider_quota` | `provider_id` | `QuotaStatus?` |
| `provider_quota_refresh` | `provider_id` | `QuotaStatus?` |
| `provider_names` | none | `{provider_id: display name}` of active and retired providers (library origin labels) |
| `provider_session_get` | `provider_id` | `ProviderSession?` |
| `provider_session_set` | `session` | `()` |
| `wallpaper_palette` | `summary` | palette of the item (cached) |
| `library_duplicates` | `summary` | `DuplicateHint?` |
| `saved_searches_list` | `provider_id` | `[SavedSearch]` |
| `saved_search_save` | `provider_id`, `name`, `query` | `SavedSearch` |
| `saved_search_delete` | `id` | `()` |
| `saved_palettes_list` | none | `[SavedPalette]` |
| `saved_palette_save` | `id?`, `name`, `colors` | `SavedPalette` |
| `saved_palette_delete` | `id` | `()` |
| `cache_stats` | none | `CacheStats` |
| `cache_clear` | none | `()` |
| `color_parse_hex` | `input` | `u32?` |
| `color_format_hex` | `rgb` | `String` |
| `color_nearest` | `palette` (`[u32]`), `rgb` | `ColorMatch?` |
| `fit_evaluate` | `image_width`, `image_height`, `screen` | `FitResult?` |

The former FRB stream `download_events` is replaced by `nativeNextEvent`.

## Threading rules

- Kotlin calls `nativeCall` and `nativeNextEvent` only from `Dispatchers.IO`; never from the main
  thread.
- The engine has one runtime. Each call is a spawned task; slow calls do not block each other.
  `nativeCall` waits on a channel, not on the runtime.
- `feed_next_page` is cancel-safe: pagination state is committed synchronously after each await.
- Cancellation is cooperative at await points; blocking SQLite work already running in
  `spawn_blocking` finishes and its result is discarded.

## Evolving the contract

1. Change the Rust type or method; update `dispatch.rs` and the method table above.
2. Regenerate fixtures: `cd rust && UPDATE_FIXTURES=1 cargo test -p engine_jni --test fixtures`.
3. Mirror the change in `core/model` (and `EngineApi` for a new method). The Kotlin
   `ContractFixturesTest` fails until the model matches.
4. Commit fixtures, Rust and Kotlin together.

New fields should be additive with `#[serde(default)]` in Rust and a default in Kotlin, as done
for `Preferences.dynamic_color`.
