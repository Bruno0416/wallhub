# NexWall (retired)

NexWall (KodNex Technologies, provider id `nexwall`, reserved forever) was integrated in
[v0.4.0](../roadmap/v0.4.0.md) (decision D-0403) through its developer API: a keyless preview of
the default feed, and search, categories and paging with the user's own free key. Its licence
covered display only, so downloads were never offered, and images were cached for a few days at
most. It was **retired in v0.5.0** (decision D-0501 in [decisions](../project/decisions.md)):
WallHub keeps only Wallhaven and Alpha Coders active. This document keeps the minimum history
needed to understand saved library items.

## What was removed in v0.5.0

- Registry entry, drawer entry, provider settings and API key panel, keyless preview banner,
  minimum query length and remote category options of Search.
- The HTTP adapter, quota tracker, DTOs, tests and fixtures; the capability fields only it
  declared (`keyless_preview`, `min_query_chars`), the recent-items memory used for its keyless
  detail and the short-lived image cache stamping.

## Images are never fetched again

The licence grants "only the right to display API-delivered images" through the API and requires
withdrawn content to be deleted within 7 days (licence page, last updated 24 November 2026). Once
the provider is no longer used WallHub cannot learn about withdrawals, so the retired entry
declares **no image host**: saved items show the existing placeholder (no image) plus their
title, credit, licence text and the link to the source page; any image request is refused with
`ContentRestricted` before a network call. Copies left in the image cache by earlier versions
(file names `r<period>-<sha>`) are deleted by the first cache scan after the update.

## What is kept (personal data)

- Favourites, folder items, download records, search history and wallpaper snapshots that name
  `nexwall`: schema v5 only flags the provider row `retired` (no `DELETE`); see
  [migrations](../data/migrations.md). The snapshot holds metadata and URLs only, never image
  bytes.
- The origin label "NexWall" and the licence text ("NexWall Commercial Developer License",
  `ProviderTerms`) stored in each snapshot.

## Known limitations

While active (v0.4.x): keyless use showed only a 10-item preview of the default feed; premium
categories were hidden on the free plan; the API documentation page refused automated reads
(OQ-016). Since v0.5.0: saved items show no image (see above).

## Sources (2026-12-11)

https://nexwall.kodnextech.com/wallpaper-api - https://nexwall.kodnextech.com/wallpaper-api/license

## Related

[Providers overview](overview.md) - [Licence audit](license-audit.md)
