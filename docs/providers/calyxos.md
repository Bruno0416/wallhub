# CalyxOS Wallpapers (retired)

CalyxOS Wallpapers (provider id `calyxos`, reserved forever) was a curated catalogue of 207
public-domain and Creative Commons wallpapers shipped in [v0.3.0](../roadmap/v0.3.0.md) as a
versioned local index. It was **retired in v0.4.0** (decision D-0401 in
[decisions](../project/decisions.md)): the owner found the catalogue too small to justify a
provider. This document keeps the minimum history needed to understand saved library items.

## What was removed in v0.4.0

- Registry entry, drawer entry, provider settings and catalogue card, search options.
- The bundled index (`rust/crates/engine/catalogs/calyxos.json`, 192 KB), the source adapter of
  the catalogue builder (`data/catalog/builder/calyxos.rs`) and its tests and fixtures.
- Any refreshed index stored on the device (`<data>/catalogs/calyxos.json`), deleted at start-up
  (regenerable data).

## What is kept (personal data)

- Favourites, folder items, download records, search history and wallpaper snapshots that name
  `calyxos`: schema v4 only flags the provider row `retired` (no `DELETE`, foreign keys stay
  `ON DELETE RESTRICT`); see [migrations](../data/migrations.md).
- Files the user saved: they live in the shared gallery and are never touched.
- The origin label "CalyxOS Wallpapers" and the per-item author, credit, licence and changes
  stored in each snapshot (`attribution_json`).
- Thumbnails and the viewer for saved items: the former image host
  (`https://calyxos.gitlab.io/wallpapers/`) stays readable for those items only
  (`data/providers/retired.rs`). A saved item cannot be downloaded again from WallHub. A file already received and verified before the retirement whose
  publication failed can still be published by a commit-only retry (no network request,
  `downloads_were_authorised` in `retired.rs`).

## Licences of saved items

Mostly CC BY-SA 3.0 (CalyxOS repository README: "All images, and this repository, are licensed
under CC BY-SA 3.0, unless otherwise noted"); others CC BY-SA, CC BY, GFDL, Free Art and Public
Domain per `sources.yml`. Each saved snapshot carries its own licence and deed link.

## Sources (2026-12-11)

https://github.com/CalyxOS/wallpapers - https://calyxos.gitlab.io/wallpapers/photos/index.json

## Related

[Providers overview](overview.md) - [Licence audit](license-audit.md) -
[Catalogues](../architecture/catalogs.md)
