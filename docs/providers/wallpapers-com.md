# Wallpapers.com (retired)

Wallpapers.com (provider id `wallpapers-com`, reserved forever) was integrated in
[v0.4.0](../roadmap/v0.4.0.md) for viewing only (decision D-0402) through its free read-only JSON
API: daily pick, random wallpaper and keyword lookup (at most 60 results, no paging), with the
mandatory credit link. Downloads were never offered (`PendingPermission`). It was **retired in
v0.5.0** (decision D-0501 in [decisions](../project/decisions.md)): WallHub keeps only Wallhaven
and Alpha Coders active. This document keeps the minimum history needed to understand saved
library items.

## What was removed in v0.5.0

- Registry entry, drawer entry, provider settings (optional key), the daily-pick, keyword and
  result-limit notices of Explore and Search.
- The HTTP adapter, its answer cache, DTOs, tests and fixtures, and the capability fields only it
  declared (`keyword_search`, `result_limit`, `daily_pick`).

## What is kept (personal data)

- Favourites, folder items, download records, search history and wallpaper snapshots that name
  `wallpapers-com`: schema v5 only flags the provider row `retired` (no `DELETE`); see
  [migrations](../data/migrations.md).
- The origin label "Wallpapers.com", the credit text and `credit_url` stored in each snapshot,
  and the link to each wallpaper's page. Sizes stay unknown (`0` x `0`): the API never published
  them.
- Thumbnails and the viewer for saved items: the former image hosts
  (`https://wallpapers.com/images/`, `https://www.wallpapers.com/images/`) stay readable for those
  items only (`data/providers/retired.rs`). No API call is made any more.

## Licence of saved items

"Wallpaper images themselves carry the license shown on each wallpaper page (most are free with
attribution). Linking back to `credit_url` is required." (https://wallpapers.com/api/,
2026-12-11). Saved snapshots keep the credit and the page link.

## Sources (2026-12-11)

https://wallpapers.com/api/ - https://wallpapers.com/terms

## Related

[Providers overview](overview.md) - [Licence audit](license-audit.md)
