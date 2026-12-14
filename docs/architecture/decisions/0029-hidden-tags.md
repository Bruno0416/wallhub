# 0029. Hidden tags: stored locally, applied by the engine at feed open

- **Status:** Accepted
- **Date:** 2026-12-12
- **Deciders:** owner / orchestrator
- **Related:** [ADR-0003](0003-single-active-provider.md) (one provider per context),
  [hidden tags](../../product/hidden-tags.md), [schema](../../data/schema.md) (migration 6),
  [capabilities](../../providers/capabilities.md) (`tag_exclusion`)

## Context

v0.7.0 lets the user hide wallpapers carrying tags they do not want to see (UX-08). The two
active providers differ:

- **Wallhaven** excludes tags natively with `-tag` / `-"multi word"` terms in `q`. Verified live
  2026-12-12: 30 exclusion terms (268 characters) are accepted and combine with category, purity,
  resolution, ratio and colour URL parameters; an exact tag search (`q=id:N`) combined with any
  exclusion returns zero results, so it cannot be combined. Wallhaven listings carry no tags.
- **Alpha Coders** has no exclusion parameter, but every listing item carries its tags
  (`tags: [{id, name}]`, 30/30 items in the captured keyless listing).

The list is personal data; there is no backend (AGENTS.md §4), and only the Rust core opens SQLite.

## Decision

1. Hidden tags live in SQLite (`hidden_tags`, schema v6): display name, normalised form (trimmed,
   single spaces, lowercase), optional provider scope, optional provider tag id (kept only for
   provider-scoped entries), enabled flag. Unique per (normalised name, scope). At most 200 entries,
   1..=64 characters, no control characters or `"`. A master switch is the preference
   `hidden_tags_enabled` (default on). The app ships no default exclusions.
2. Matching is exact on the normalised name (or the provider tag id). Never a substring:
   `model` does not hide `model kit` or `supermodel`.
3. The engine applies them **when a feed is opened** (`feed_open` reads the list for the
   provider); the saved `SearchQuery` never contains them, so saved searches and sessions stay
   clean and a change of the list applies everywhere once feeds reopen.
4. Per provider capability `Capabilities.tag_exclusion`:
   - `Native` (Wallhaven): merged into the effective query's `excluded_tags`, at most 30 terms
     and 268 characters, the verified limits (more → status `Partial`); with an exact tag id search → `NotApplicable` (no exclusion sent).
   - `LocalRefinement` (Alpha Coders): items whose listing tags match are dropped in the existing
     local-refinement step; items without tags pass. Dropped items count as discarded, so the
     bounded look-ahead budget, back-off and the manual "scan more" recovery apply unchanged — an
     all-hidden catalogue never loops.
   - `Unsupported`: `NotApplicable`.
5. A tag the user explicitly searches (query text, required tag or tag search) is **lifted** for
   that search and reported, so a search is never emptied by its own exclusion; the UI says so and
   offers to edit the list.
6. Every page reports `FeedPage.exclusions` (`active`, `mode`, `lifted`), or nothing when no hidden
   tag applies to the provider.
7. Favourites, collections and downloads are never filtered: they are the user's own library.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Store exclusions inside each saved query | Saved searches would carry stale lists; one change would need rewriting every query |
| Filter in Kotlin | Business logic belongs to the Rust core (AGENTS.md); pagination and look-ahead live there |
| Substring or stem matching | Hides unrelated wallpapers (`model` → `model kit`); surprising and unexplainable |
| Fetch each Wallhaven detail to filter locally | One request per item: violates the provider's rate limits and the bulk-request rule |
| Ship default exclusions | Not the app's choice to make; the owner asked for none |

## Consequences

- Positive: one list, applied consistently to Explore, Search, tag, colour and similar results,
  saved searches and the viewer pager; no remote state; exact and explainable matching.
- Negative / costs: Wallhaven receives the hidden tags as part of the search query (documented in
  the privacy text); Alpha Coders filtering is bounded to loaded pages (documented as local
  refinement); more than 30 Wallhaven exclusions apply partially.
- Follow-ups: none required. A per-search "show hidden" toggle can be added later if requested.
