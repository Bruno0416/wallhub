# NASA SVS (retired)

NASA Scientific Visualization Studio (provider id `nasa-svs`, reserved forever, display name
"NASA SVS") was a curated catalogue of 60 public-domain desktop and phone wallpapers from four SVS
pages (14866, 14574, 14146, 13324), shipped in [v0.3.0](../roadmap/v0.3.0.md) as a versioned
local index browsed offline. It was **retired in v0.5.0** (decision D-0501 in
[decisions](../project/decisions.md)): WallHub keeps only Wallhaven and Alpha Coders active. It was
the last consumer of the curated catalogue machinery, which was removed with it
([catalogs](../architecture/catalogs.md)). This document keeps the minimum history needed to
understand saved library items.

## What was removed in v0.5.0

- Registry entry, drawer entry, provider settings, catalogue card ("check for updates"),
  collections screen and the search tone and collection options.
- The bundled index (`rust/crates/engine/catalogs/nasa-svs.json`), the catalogue builder and its
  `catalog_builder` crate, the NASA source adapter, tests and fixtures.
- Any refreshed index stored on the device (`<data>/catalogs/`), deleted at start-up
  (regenerable data).

## What is kept (personal data)

- Favourites, folder items, download records, search history, saved searches, sessions and
  wallpaper snapshots that name `nasa-svs`: schema v5 only flags the provider row `retired` (no
  `DELETE`, foreign keys stay `ON DELETE RESTRICT`); see [migrations](../data/migrations.md).
- Files the user saved: they live in the shared gallery and are never touched.
- The origin label "NASA SVS" and the per-item title, credit, licence, changes ("Resized … by NASA
  SVS") and tone classes stored in each snapshot.
- Thumbnails and the viewer for saved items: the former image hosts
  (`https://assets.science.nasa.gov/content/dam/science/cds/svs/` and
  `https://svs.gsfc.nasa.gov/vis/`) stay readable for those items only
  (`data/providers/retired.rs`). Some saved thumbnails are the original file, which is why the
  thumbnail cache still accepts up to 8 MiB. A saved item cannot be downloaded again from WallHub. A file already received and verified before the retirement whose
  publication failed can still be published by a commit-only retry (no network request,
  `downloads_were_authorised` in `retired.rs`).

## Licences of saved items

Public domain: "All of our content is in the public domain (unless otherwise noted)" (SVS help
page, 2026-12-11); every catalogued item had licence kind `PublicDomain` with the help page link.

## Sources (2026-12-11)

https://svs.gsfc.nasa.gov/api/14866/ - https://svs.gsfc.nasa.gov/api/14574/ -
https://svs.gsfc.nasa.gov/api/14146/ - https://svs.gsfc.nasa.gov/api/13324/ -
https://svs.gsfc.nasa.gov/help/

## Related

[Providers overview](overview.md) - [Licence audit](license-audit.md) -
[Catalogues](../architecture/catalogs.md)
