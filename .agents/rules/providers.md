# Provider and pagination rules

Reference: [`docs/architecture/provider-system.md`](../../docs/architecture/provider-system.md),
[`docs/architecture/pagination.md`](../../docs/architecture/pagination.md),
[`docs/providers/`](../../docs/providers/).

## Permanent rule (ADR-0003)

WallHub explores **one remote provider at a time**. Never implement: global/federated search,
an "All providers" option, merged or interleaved remote feeds, cross-provider ranking, or
"search this on every provider" shortcuts. Reviews must reject such changes.
The local library (favorites, folders, downloads) may contain items from many providers and must
always show each item's origin.

## Provider contract

- Each provider is a Rust module implementing the provider trait and exposing a static
  `ProviderDescriptor` (id, display name, auth model, capabilities, attribution rules, rate limits).
- Capabilities are typed and each one has a support level: `Native`, `LocalRefinement`
  (applied only to fetched results), `RequiresAuth`, `PerItem` (licence/availability per item),
  `Unsupported`. The UI renders controls from capabilities only.
- `LocalRefinement` filters must be labelled in the UI as refining loaded results, never as
  searching the whole catalogue.
- Normalization maps provider JSON into core types inside the provider module. No provider JSON
  leaves the module.
- Identity of a remote wallpaper is `(provider_id, external_id)`. Never assume ids are unique
  across providers.

## Compliance (before any code)

- Use only official, documented APIs, within their terms of service. No HTML scraping, no private
  endpoints, no reverse engineering, no bulk/catalogue downloads, no shared API key embedded in
  the APK.
- Record the docs consulted (URL + date), rate limits, attribution and licence constraints in
  `docs/providers/<id>.md` and complete
  [`checklists/provider-compliance.md`](../checklists/provider-compliance.md).
- Sensitive content (NSFW/purity) is off by default and gated by the provider's own rules.

## Pagination

- Use the common pagination model (page, offset, cursor, seed, static) from the pagination doc.
- Each query has a `generation`; responses from older generations are dropped.
- At most one in-flight request per (provider, generation, page). Scroll events are coalesced.
- Deduplicate items by `(provider_id, external_id)` across pages of the same query.
- An empty page after local refinement does not mean end-of-results; continue with a bounded
  look-ahead (max pages documented) and then show a clear "no more matching in loaded results".
- Errors keep already-visible results; retry targets only the failed page with backoff.
- Respect `Retry-After`/429 and provider quotas; never auto-retry in a tight loop.
- Random sorts persist their seed for the lifetime of the query.

## Tests

Every provider ships: fixture-based normalization tests, query-builder tests for every
capability, pagination tests (end, empty, duplicates, 401, 429, offline), and a fixture server
used by the app smoke test. Live API tests are opt-in only.
