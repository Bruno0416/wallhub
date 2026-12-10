# 0003. One active remote provider per exploration context (permanent)

- **Status:** Accepted (permanent; may only be reversed by an explicit owner decision recorded in a superseding ADR)
- **Date:** 2026-12-10
- **Deciders:** owner (product principle), orchestrator
- **Related:** [`AGENTS.md`](../../../AGENTS.md) §4, [`.agents/rules/providers.md`](../../../.agents/rules/providers.md), FR-PROVIDER-006, FR-PROVIDER-007, FR-SEARCH-017, FR-PAGINATION-001, [product scope](../../product/scope.md), [provider overview](../../providers/overview.md)

## Context

WallHub aggregates several independent wallpaper sources, each with its own query language,
filters, sorts, pagination model, rate limits, authentication, content rules and licence terms
(see [capabilities matrix](../../providers/capabilities.md)). A "search everywhere" experience looks
attractive but cannot be built honestly:

- Capabilities differ: Wallhaven filters by 29 colours, exact resolutions and purity; Alpha Coders by
  width/height/ratio only; Wallpapers.com has keyword lists with no paging; static catalogues have no
  server-side search. A merged filter set would either be the lowest common denominator or would
  silently apply filters to a subset of sources.
- Pagination models are incompatible (page, offset, cursor, seed, static, none). Merging pages means
  fetching N providers per scroll, multiplying requests against quotas (Wallhaven 45/min, Alpha Coders
  personal 30/min and 500/day) and making stable ordering, deduplication and "has more" impossible.
- There is no meaningful cross-provider ranking: "popular", "top rated" and "relevance" are
  incomparable numbers defined per provider. Any blend would be invented by WallHub and would
  misrepresent the source.
- Provider terms (attribution, personal-use limits, caching) are per provider; mixed feeds make it
  unclear whose rules apply to which tile and whether WallHub acts like a scraper/aggregator, which
  several terms forbid (see [excluded providers](../../providers/excluded-providers.md)).
- The owner's product principles require per-provider search experience, results that are never mixed,
  and an origin that is always identifiable.

## Decision

1. At any moment an exploration context (the Explore and Search screens) shows content from exactly
   **one remote provider**, the *active provider*, selected in the navigation drawer.
2. WallHub never provides: federated or global search, an "All providers" option, merged or
   interleaved remote feeds, cross-provider ranking or scoring, "search this query on every provider"
   shortcuts, or cross-provider recommendation lists.
3. Filters, chips, sorts, categories and actions displayed are derived from the active provider's
   declared capabilities. Switching provider replaces all of them; nothing is carried over implicitly.
   State (query, filters, sort, seed, pagination, scroll position) is kept **per provider** and is
   never shared or translated between providers.
4. Pagination state is independent per `(provider_id, normalized query)`.
5. The **local library** (favorites, folders, download history) is not a remote exploration context.
   It may contain items from many providers in one list, and every item must display its provider of
   origin. Local queries over the library are local operations, never remote searches.
6. Identity of a remote wallpaper is `(provider_id, external_id)`.
7. Code review rejects any change that violates 1-6, including "temporary" or "experimental" variants.
   Features that look similar but are allowed: per-provider search history, a provider switcher that
   re-runs nothing, a library view filtered by origin.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Federated search with merged feed | Capability, pagination, quota, ranking and legal problems above; violates owner principle. |
| "All providers" as a drawer entry limited to the common filter subset | Misleading UX (filters apply partially), still multiplies requests, still needs invented ranking. |
| Run the same query on every provider and show tabs of results | Request amplification against quotas; encourages bulk-like behaviour that provider terms discourage; still a federated search by another name. |
| Local pre-indexing of all catalogues for global search | Bulk catalogue download is excluded by scope and by provider terms (e.g. Wallhaven FAQ). Static curated catalogues (CalyxOS, NASA SVS) may be indexed locally for their own provider only. |

## Consequences

- Positive: each provider exposes its real strengths; honest filters; predictable quotas; clear
  attribution and licence context per screen; simpler pagination and caching; easy to add providers.
- Negative / costs: users who want a wallpaper from "anywhere" must try providers one by one; the UI
  must make switching fast and state-preserving (FR-PROVIDER-007, FR-PROVIDER-008).
- Follow-ups: [provider system](../provider-system.md) and [pagination](../pagination.md) must key all
  state by provider id; UI components must receive capabilities, never provider ids, for rendering
  decisions; `scripts/validation` may grep for forbidden terms such as `AllProviders`.
