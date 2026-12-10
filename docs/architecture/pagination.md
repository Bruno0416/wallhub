# Pagination

Common pagination and feed-loading model for every provider: abstraction, state model, mechanisms
and the 15 mandatory failure/concurrency cases with their tests. Decision record:
[ADR-0017](decisions/0017-pagination-model.md). Binding rules:
[`.agents/rules/providers.md`](../../.agents/rules/providers.md) §Pagination. Requirement area:
FR-PAGINATION (exact ids in [`docs/product/requirements.md`](../product/requirements.md)). Planned for v0.1.0.

## 1. Common abstraction

```rust
// conceptual
pub enum PageCursor {                 // opaque continuation owned by the provider module
    Page { n: u32 },                  // Wallhaven, Alpha Coders (page + fixed size)
    Offset { offset: u32 },           // offset + limit providers (limit in PageRequest)
    Cursor { token: String },         // server-issued next token
    Seeded { seed: String, page: u32 },// random order stable per seed
    Static,                           // everything came in one response; paged locally
    None,                             // no pagination (single response, e.g. random/daily endpoints)
}
pub struct PageRequest { pub query: NormalizedQuery, pub cursor: PageCursor, pub limit: u32, pub reason: LoadReason }
pub enum LoadReason { Initial, UserMore, Prefetch, Retry, Refresh, LookAhead }

pub struct PageResult {
    pub items: Vec<WallpaperSummary>,   // normalised, in provider order
    pub raw_count: u32,                 // items the provider returned (before dedup/refinement)
    pub next: Option<PageCursor>,       // None = provider says no further page
    pub has_more: HasMore,              // Yes | No | Unknown
    pub total: Option<u64>,             // only if the provider reports it
    pub seed: Option<String>,
}
```

How provider behaviour maps onto the abstraction:

| Provider behaviour | Representation |
|---|---|
| Page number, known `last_page` (Wallhaven) | `Page`, `has_more = (n < last_page)`, `total` set |
| Offset + limit | `Offset`; end when a page returns fewer than `limit` **and** the provider offers no flag, otherwise trust the flag |
| Cursor token | `Cursor`; end when `next = None` |
| Unknown total (Alpha Coders: no totals) | `has_more = Unknown` until an empty or short page; `total = None` |
| Random with seed | `Seeded`; the seed is part of the session and of the query-cache key |
| No pagination / single response | `None`; `has_more = No` after the first page; "load more" is not offered |
| Static list (curated index, later providers) | `Static`; Rust slices pages locally, zero requests after the first |
| Partial page (fewer items than page size but more pages exist) | Trust `has_more`/`next` from the provider, never `items.len()` when the provider gives a flag |
| Last page | `next = None`, `has_more = No` |
| Empty page | With no refinement: end of results. With refinement: see [case 8](#case-8-local-filter-empties-a-page) |
| Duplicates across pages | Dropped by `(provider_id, external_id)` ([dedup](#3-mechanisms)) |
| Provider maximum depth (Alpha Coders 200 pages; Wallhaven "not actually infinite") | `ProviderLimits.max_depth`; reaching it ends the feed with `endReached(reason=ProviderLimit)` |

## 2. State model

Content and load state are separate so an error never erases results.

```text
ContentState = EmptyInitial                       // nothing requested yet
             | Items(list)                        // >= 1 visible item
             | NoResults                          // a query finished with 0 visible items and no more to load

LoadState    = Idle
             | InitialLoading                     // first page of a new generation
             | LoadingMore                        // next page
             | Refreshing                         // user refresh or stale revalidation; old items stay
             | Error{ kind, retryable, retry_after, failed_cursor }
             | EndReached{ reason }               // NoMoreResults | ProviderLimit | SessionLimit | RefinementExhausted
ErrorKind    = Offline | RateLimited | Unauthorized | AuthRequired | Server | InvalidQuery
```

Valid combinations (UI contract; the generic grid renders only from these):

| Content | Load | Render |
|---|---|---|
| EmptyInitial | InitialLoading | Skeleton grid |
| EmptyInitial | Error | Full-screen error with retry |
| Items | Idle | Grid |
| Items | LoadingMore | Grid + footer spinner |
| Items | Refreshing | Grid + top progress, items remain |
| Items | Error | Grid + footer error with retry (items kept) |
| Items | EndReached | Grid + end footer |
| NoResults | Idle/EndReached | Empty state with query summary and refinement hint |

Transitions are owned by the Rust `FeedSession` and emitted as events; Dart never infers state
from a Future's completion.

## State ownership

- Rust `FeedManager` keeps `FeedSession` per `(provider_id, query_key)` where `query_key` is the
  hash of the normalised native query (refinements excluded, random seed excluded but stored).
  Fields: `generation`, `refinement_revision`, loaded items (post-dedup), `seen: HashSet<ExternalId>`,
  `cursor`, `seed`, `LoadState`, in-flight map `cursor -> JobId`, `fetched_at`, `cred_epoch`.
- A session is a single task with an `mpsc` command channel (`LoadMore`, `Retry`, `Refresh`,
  `SetRefinement`, `Close`, `Invalidate`, internal `PageDone`). All state transitions happen on
  that task, so no locks and no races between transitions ([concurrency](concurrency.md)).
- Dart keeps, per provider id, the draft query, the `FeedId`/`generation` it currently displays,
  scroll position and the last `FeedOpened.seed`. Limits and expiry (5 sessions per provider, 500 items): see
  [provider-system](provider-system.md#expiry-and-memory-limits).

## 3. Mechanisms

| Mechanism | Definition |
|---|---|
| **Generation** | `u64` assigned by the `FeedManager` whenever a session is opened or refreshed (native query change, refresh, credential change). Every request, result and event carries it. A result whose generation differs from the session's current one is dropped without side effects. `refinement_revision` does the same for local refinement changes. |
| **Cancellation** | Each page request owns a child `CancelToken` of the session token. Query change, `feed_close`, credential change and shutdown cancel it. The HTTP future is dropped at its next await; a response already read is still checked against the generation. |
| **Dedup** | `seen` set keyed `external_id` (provider is implied by the session). New items = page items not in `seen`. Counters `dropped_duplicates` are logged at debug level. |
| **Single-flight per page** | In-flight map keyed by cursor. A second `LoadMore` for a cursor already in flight is a no-op (the caller's future completes immediately). Only one page request is in flight per session. |
| **Controlled retries and backoff** | Automatic retry only for transient transport errors (timeout, connection reset): max 2 retries, delay 1 s then 2 s, +-20 % jitter, only for `UserMore`/`Initial`/`Refresh` (never for `Prefetch`). HTTP 5xx: 1 retry after 2 s. 429: no automatic retry. 401/403/400/404: none. Manual retry is always allowed once the limiter and any `blocked_until` permit. |
| **Keep visible results on error** | An error changes `LoadState` only; loaded items and cursor stay. The error records `failed_cursor`; retry targets exactly that cursor. |
| **Bounded prefetch** | Dart asks for more when the last visible index is about 1.5 screens from the end (NFR-PERFORMANCE-004). Rust accepts `Prefetch` only if: Dart's `RuntimeHints` allow it (no Battery Saver, not metered with Wi-Fi-only on; NFR-ENERGY-004), state is `Idle`, no error/backoff, `has_more != No`, the limiter has at least 50 % of its tokens, and the session is under its item cap. Depth is one page. Prefetch is dropped, never queued. |
| **Loop prevention** | Per user action budget of at most 3 automatic requests (look-ahead). A page with `raw_count > 0` but zero new items counts as "no progress"; two consecutive no-progress pages end the feed with `EndReached(NoMoreResults)`. `LoadMore` while in `Error` is ignored (only explicit `Retry` proceeds), so scroll events at the end of a list cannot spin. |
| **Quota protection** | Per-provider limiter ([networking](networking.md#rate-limiting)), minimum 5 s between refreshes of one session, `blocked_until` after 429, daily counters for providers with daily quotas, no request when blocked. |
| **Local refinement look-ahead** | See case 8. |

## 4. Cases

Each case lists the scenario, the mechanism and the test (Rust integration test against the
fixture server unless marked UI; names are the planned test ids in
`wallhub_core/tests/pagination_cases.rs`). The fixture server supports scripted delay, status,
truncated body and `Retry-After`.

### Case 1: typing while a request is pending
- Scenario: the user edits the query (or filters) while page 1 of the previous query is loading.
- Mechanism: Dart debounces submission (300 ms for as-you-type surfaces; none for explicit
  submit) and calls `feed_open` with the new query: new generation, previous request's token
  cancelled, previous session kept for [return](#case-4-returning-to-an-explored-provider) but its in-flight work cancelled.
  Autocomplete requests are latest-wins with the same cancellation.
- Test `typing_while_pending`: query A delayed 2 s, open B after 100 ms. Expect: only B's items
  emitted, A's request cancelled (server sees connection closed or response discarded), no event
  with A's generation after B opened, `LoadState` of B ends `Idle`.

### Case 2: switching provider before the response
- Scenario: page for provider A is on the wire; the user selects provider B.
- Mechanism: sessions are per provider, so B starts independently. A request already sent is
  allowed to finish (quota already spent) and its items go into A's session; requests still
  waiting for the limiter are cancelled. Dart displays only the active provider's feed; A's
  events update A's state silently. Thumbnail interest of A's tiles is released.
- Test `provider_switch_before_response`: A delayed 2 s, switch to B (own fixture), B completes. Expect: B's
  state never contains A items, A's session holds its page after 2 s, exactly one request each,
  limiter buckets independent.

### Case 3: filter change during a page load
- Scenario: a native filter (sorting, category, colour) changes while `LoadingMore`.
- Mechanism: a native change alters `query_key`, so it is a new session/generation and cancels the
  in-flight request; the late response is dropped by generation. A local-refinement change does not
  cancel: it bumps `refinement_revision` and the arriving page is shown through the new refinement.
- Test `filter_change_during_page_load`: page 2 delayed; change sorting; expect: no item from the old
  sorting appears, new session starts at page 1, old session keeps its pages. Variant with a
  refinement change: page 2 arrives and is filtered by the new refinement only.

### Case 4: returning to an explored provider
- Scenario: the user leaves provider A after 5 pages, explores B, returns (FR-PROVIDER-008, FR-PAGINATION-009).
- Mechanism: A's session is retained for the app session (LRU limits). Dart restores scroll and the
  loaded count; Rust re-emits a `Snapshot` (items, cursor, state). If the session is older than
  the page TTL it is `stale` ([case 12](#case-12-stale-cache)). If evicted, Rust rebuilds from the query cache
  (consecutive cached pages, max 10, using the stored seed) and continues from the network.
- Test `return_to_explored_provider`: load 3 pages A, switch to B and back: no request for the
  restored pages, same item order, cursor continues at page 4. Evicted variant: pages served
  from cache, then page 4 from network.

### Case 5: connection lost during pagination
- Scenario: page 3 request fails (no route, reset, timeout).
- Mechanism: classify error as `Offline` (connect error) or transient (timeout/reset: up to 2
  automatic retries); then `LoadState=Error(offline, retryable, failed_cursor=Page 3)`. Items and
  cursor unchanged; `LoadMore` ignored; `Retry` fetches only page 3.
- Test `connection_lost_during_pagination`: server resets page 3 connection. Expect: pages 1-2 intact, error
  state with `failed_cursor=Page3`, retry after server recovers yields page 3 once, then page 4
  continues; no skipped or duplicated page.

### Case 6: HTTP 429
- Scenario: provider answers 429 (Wallhaven: over 45/min), possibly with `Retry-After`.
- Mechanism: limiter sets `blocked_until = now + Retry-After` (parsed seconds or HTTP-date; capped
  at 10 min; default 60 s when absent). State `Error(rateLimited, retry_after)`; items kept; no
  automatic retry; while blocked every request attempt fails fast locally without touching the
  network; the UI shows a countdown and enables `Retry` at expiry. Thumbnail requests to other
  hosts are not blocked by an API 429.
- Test `http_429`: server returns 429 with `Retry-After: 30` on page 2. Expect: error kind
  `RateLimited` with 30 s, zero further requests during the block (manual clock), retry after 30 s
  succeeds, daily counter not double-counted. Variant without header: 60 s default.

### Case 7: the same image on several pages
- Scenario: new uploads shift offsets in `date_added` order, or the provider repeats items.
- Mechanism: dedup by `(provider, external_id)`; `raw_count` vs new count tracked; two consecutive
  no-progress pages stop the loop. Known limitation: a shift can also *skip* items; this cannot be
  detected and is accepted for date-ordered feeds. Random feeds use the seed to avoid repeats.
- Test `repeated_images_across_pages`: pages 1 and 2 overlap by 5 ids. Expect: 5 dropped, no
  duplicate tile, counters correct; page 2 fully duplicate twice in a row ends the feed without a
  third request.

### Case 8: local filter empties a page
- Scenario: a `LocalRefinement` (for example orientation or a non-allowed colour) removes every
  item of the fetched page.
- Mechanism: look-ahead: fetch the next page automatically, at most 3 pages per user action;
  then stop with `EndReached(RefinementExhausted)` and a notice "no more matching items in the
  loaded results" with an explicit "keep looking" action that resets the budget. This is never
  presented as end of the catalogue.
- Test `local_filter_empties_page`: pages 1-3 contain no match, page 4 does. Expect: exactly 3 automatic
  requests, then the exhausted state; "keep looking" fetches page 4 and shows the match. With the
  refinement removed, loaded items reappear without requests.

### Case 9: random seed preservation
- Scenario: random sorting across pages, and return to the same query later.
- Mechanism: the core generates a 6-character seed when a random query opens (Wallhaven accepts
  `seed`, [provider-system](provider-system.md#2-wallhaven-descriptor-v010)), sends it on every
  page, stores it in the session and returns it in `FeedOpened`; Dart keeps it, so a rebuilt
  session reuses it. "Shuffle again" is a refresh with a new seed. Seed is in the cache key.
- Test `random_seed_preservation`: pages 1-3 requested with identical `seed`; evict the session, reopen with
  the stored seed, expect identical requests; shuffle changes the seed and clears dedup state.

### Case 10: end of results
- Scenario: the last page is reached (flag, short page, empty page, provider depth limit,
  session limit).
- Mechanism: `has_more=No`/`next=None` yields `EndReached`; `LoadMore` becomes a no-op without a
  request; zero visible items and no more pages yields `NoResults`.
- Test `end_of_results`: `last_page` reached with total known; unknown-total provider ends on an empty
  page; depth-limit variant at page 200. Expect: exactly one request past the last known page
  for unknown totals, none for known totals.

### Case 11: retry after error
- Scenario: user taps retry on a failed page.
- Mechanism: `Retry` re-issues `failed_cursor` with `LoadReason::Retry`, passes the limiter, clears
  the error on success; non-retryable errors (`InvalidQuery`) do not offer retry. Repeated manual
  retries are throttled by the limiter and `blocked_until`.
- Test `retry_after_error`: 500 then 200 on the same page. Expect: one automatic retry after 2 s,
  error surfaced, manual retry succeeds, request count and cursor correct; 400 is not retryable.

### Case 12: stale cache
- Scenario: a cached page or retained session is older than its TTL ([cache](cache.md)).
- Mechanism: for a returned-to session older than the page TTL, show the retained items with an
  "updated N min ago" hint (after 30 min), run one background revalidation of page 1 in `Refreshing`;
  if its first ids match, only `updated_at` changes, otherwise offer a "new results" pill. The list is
  never replaced under the user; replacement happens on pull-to-refresh (FR-PROVIDER-009). Offline: stale content
  stays with a "may be outdated" indicator and `Error(offline)` on refresh. Later pages beyond the
  TTL are re-fetched on demand, not replaced in bulk.
- Test `stale_cache`: advance the manual clock past TTL: stale items shown, one revalidation request,
  changed first page shows the pill; offline variant keeps items.

### Case 13: API key changed or removed
- Scenario: the user edits, removes or the provider rejects the key (401).
- Mechanism: `set_credential` bumps `cred_epoch`: cancel in-flight requests of that provider, purge
  its query cache, invalidate its sessions. Active session refreshes with a new generation;
  items fetched with a key whose query included auth-gated content (NSFW-like rating) are cleared
  immediately when the key is removed. A 401 sets `Error(unauthorized)`, stops attaching the
  rejected key until it changes (an invalid key returns 401 even for SFW calls) and never retries
  automatically. Cache keys carry credential *presence*, never the value.
- Test `api_key_changed_or_removed`: load pages with key, remove key: cache purged, NSFW items gone, next
  request has no key header, in-flight old request dropped; 401 fixture: exactly one request,
  `Unauthorized`, no retry loop.

### Case 14: out-of-order cancelled response
- Scenario: response of generation 1 arrives after generation 2 was opened (or after cancellation).
- Mechanism: generation comparison in the session task before any state change; dropped results
  are logged with both generations. Dart repeats the check on every event.
- Test `out_of_order_cancelled_response`: g1 delayed 1.5 s, g2 100 ms. Property test with random delay
  permutations over 3 generations: the final visible items always equal the last generation's
  response.

### Case 15: simultaneous scroll events
- Scenario: scroll notifications fire dozens of times while near the end.
- Mechanism: Dart triggers only when `LoadState==Idle && has_more`; Rust single-flight per cursor
  and command-channel coalescing make extra `LoadMore` commands no-ops; prefetch rules above.
- Test `simultaneous_scroll_events`: 50 concurrent `load_more` calls, 3 pages scripted. Expect: exactly
  one request per page, order preserved, final item count equals unique ids. Dart widget test:
  a burst of scroll notifications yields at most one bridge call.

## 5. Sequence diagrams

Load more with stale and duplicate protection:

```mermaid
sequenceDiagram
    participant D as Dart notifier
    participant S as FeedSession task
    participant N as net (limiter)
    participant P as Provider
    D->>S: LoadMore(g=4)
    S->>S: state Idle, cursor Page 3, no in-flight
    S-->>D: LoadChanged(LoadingMore)
    D->>S: LoadMore(g=4)  (burst)
    S->>S: single-flight: no-op
    S->>N: acquire(budget=UserMore)
    N->>P: GET page 3
    P-->>S: PageDone(g=4, items)
    S->>S: g == 4, dedup, refine
    S-->>D: ItemsAppended(g=4, items), LoadChanged(Idle)
```

429 handling and recovery:

```mermaid
sequenceDiagram
    participant D as Dart
    participant S as FeedSession
    participant L as RateLimiter
    participant P as Provider
    S->>P: GET page 2
    P-->>S: 429 Retry-After: 30
    S->>L: block(provider, 30 s)
    S-->>D: LoadChanged(Error(rateLimited, 30 s)), items kept
    D->>S: LoadMore
    S-->>D: ignored (Error state), no network
    Note over D,S: countdown reaches 0
    D->>S: Retry
    S->>L: acquire
    L-->>S: ok
    S->>P: GET page 2 (failed_cursor)
    P-->>S: 200
    S-->>D: ItemsAppended, LoadChanged(Idle)
```

Credential change:

```mermaid
sequenceDiagram
    participant D as Dart
    participant C as CredentialStore
    participant F as FeedManager
    participant S as Sessions of provider
    D->>C: set_credential(provider, None)
    C->>F: epoch++ (provider)
    F->>S: cancel in-flight, Invalidate(reason=CredentialChanged)
    F->>F: purge query cache rows of provider
    S-->>D: Snapshot(cleared gated items), then refresh with new generation
```

## 6. Test strategy

- State machine: a `proptest` model of `FeedSession` (commands: load, retry, refresh, close,
  refinement change, credential change; responses: ok, empty, duplicate-heavy, error kinds, delays)
  checks invariants: items unique, items only from current generation, at most one in-flight request,
  cursor never skips a successfully loaded page, `Error` never reduces items, no request while
  `blocked_until` is in the future.
- Deterministic time: manual clock and `tokio::time::pause`; fixture server scripted per case.
- Dart: notifier tests with a mocked `RustLibApi` for event ordering, stale-generation rejection and
  scroll-burst throttling; widget tests for each content/load combination.
- A case is not done until its test exists; the requirement traceability table in
  [testing strategy](../engineering/testing-strategy.md#traceability) lists them.

## Related

[provider-system](provider-system.md) · [networking](networking.md) · [cache](cache.md) · [concurrency](concurrency.md) · [error-handling](error-handling.md)
