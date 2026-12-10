# 0017. Common pagination model owned by Rust feed sessions

- **Status:** Accepted
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Related:** [pagination](../pagination.md), [provider-system](../provider-system.md), ADR-0003, FR-PAGINATION-001..009, FR-EXPLORE-008, NFR-RELIABILITY-002

## Context

Providers paginate differently: Wallhaven by page number (24 per page, totals known, seeded random),
Alpha Coders by page without totals and with a 200-page cap, DeviantArt by offset or cursor,
CalyxOS as a static index, Wallpapers.com with no paging
([capabilities matrix](../../providers/capabilities.md)). The product requires per-provider and
per-query independent state, protection from stale responses, bounded retries, preservation of
visible items on errors and 15 concurrency/failure cases (owner list). Doing this in Dart per
provider would repeat logic and invite races between async calls and scroll events.

## Decision

1. A common abstraction in Rust: `PageCursor` (`Page{n}`, `Offset{offset}`, `Cursor{token}`,
   `Seeded{seed,page}`, `Static`, `None`), `PageRequest`, and `PageResult { items, raw_count, next,
   has_more: Yes|No|Unknown, total?, seed? }`. Providers translate to and from it.
2. **Rust owns the feed state.** A `FeedSession` per `(provider_id, query_key)` is a single task with
   a command channel holding items, dedup set, cursor, seed, generation and load state; Dart renders
   events from a `StreamSink` and keeps only presentation state.
3. A `generation` id is assigned by Rust per session open/refresh; every request, result and event
   carries it; stale results are dropped in Rust and again in Dart.
4. Content state and load state are separate: `ContentState = EmptyInitial | Items | NoResults`;
   `LoadState = Idle | InitialLoading | LoadingMore | Refreshing | Error(kind, retryable,
   retry_after, failed_cursor) | EndReached(reason)`; error kinds `Offline, RateLimited,
   Unauthorized, AuthRequired, Server, InvalidQuery`.
5. Mechanisms: single flight per cursor, dedup by `(provider_id, external_id)`, cancellation tokens,
   controlled retries and backoff, keep items on error, one-page bounded prefetch, look-ahead budget of
   3 requests per user action for local refinement, loop prevention, quota protection through the
   rate limiter.
6. Sessions retained per [provider-system](../provider-system.md#expiry-and-memory-limits): 5 per
   provider, 500 items each, memory-pressure drop of pages.
7. The 15 mandatory cases are specified with mechanism and test in [pagination](../pagination.md#4-cases).

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Stateless `get_page(n)` in Rust, state in Dart | Duplicates dedup, generation, retry and look-ahead in Dart; races between scroll and responses surface in UI code |
| Single integer `page` abstraction | Cannot express cursor tokens, offsets, seeds or static lists; leaks provider details into UI |
| Per-provider pagination logic in the provider module only | Misses cross-cutting rules (dedup, refinement look-ahead, retry); inconsistent behaviour per provider |
| Poll-based feed (Dart asks for a snapshot) | More bridge traffic and no ordering guarantee; streams give ordered events |
| Third-party paging library (Flutter `infinite_scroll_pagination`) | Dart-side state again; cannot know provider semantics; adds a dependency |
| Merge multiple providers into one paginated feed | Forbidden by ADR-0003 |

## Consequences

- Positive: one tested state machine for all providers; UI becomes a pure function of events;
  deterministic tests with a manual clock and property tests; adding a provider needs only cursor
  translation.
- Negative / costs: the bridge needs stream and cancellation plumbing; sessions use memory (bounded);
  Dart must handle snapshot and event application correctly.
- Follow-ups: implement the case tests in `pagination_cases.rs`; confirm Wallhaven accepts a
  Rust-generated `seed` on page 1 with the first live contract test; revisit session limits after
  device measurements ([performance](../performance.md)).
