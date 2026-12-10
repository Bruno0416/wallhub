# CalyxOS wallpapers

CalyxOS wallpapers is a small curated collection of public-domain and Creative Commons wallpapers maintained as a static Git repository, not a live API. This document records what the repository really provides, why WallHub would index it locally and the per-item licence consequences. Status: **planned for [v0.3.0](../roadmap/v0.3.0.md)**, subject to licence review ([R-08](../roadmap/risks.md)). Not implemented. Research access date: 2026-12-10.

## Verified facts

- Repository `https://github.com/CalyxOS/wallpapers`: static, no API server; default branch `main`, not archived, last push 2026-11-21. GitHub licence field is null (no LICENSE file); the README states the licence.
- README: "Public Domain and Creative Commons licensed wallpapers. This is intended for use with the Blossom Wallpaper app, included with CalyxOS". "All images, and this repository, are licensed under CC BY-SA 3.0, unless otherwise noted."
- A `rake` build (Rakefile) generates a static HTML gallery plus JSON mimicking a subset of the Unsplash API: `GET /photos` and `GET /photos/:id`; "no support for pagination or dynamic queries"; TODO says the JSON does not include image height or width.
- Published gallery stated as `https://calyxos.gitlab.io/wallpapers/`; `https://calyxos.gitlab.io/wallpapers/photos` returned HTTP 404 on 2026-12-10, so the JSON hosting path is unverified.
- Structure: root files `.gitignore .gitlab-ci.yml .gitreview README.md Rakefile sources.yml` (62 KB), dirs `calyxos/` (16 original files plus `calyxos/old/` 5), `original-images/`, `public/`, `templates/`. 42 tree entries; 11 jpg and 10 png blobs. `original-images/` and `public/*` are mostly build outputs.
- `sources.yml` (216 `license` lines): 201 "CC BY-SA 3.0", 7 "CC BY-SA", 2 "CC BY", 1 "Public Domain", 1 "GNU Free Documentation License", 1 "GNU Free Documentation", 1 "Free Art License", 1 "CC BY-SA 4.0", 1 empty. Per-entry fields: `name, info_url, source_url, thumb_url, license, author, location, tags`. Sources are mainly Wikimedia Commons and Ubuntu wallpapers (bazaar.launchpad.net): most images are **not hosted in the repo**; `source_url` points to the original host.
- Screen-size table in the repo goes up to 1440x3040.

## Uncertain

- Exact image count in the catalogue (only `license` lines were counted: 216 lines, entries may differ).
- Image dimensions and formats beyond jpg/png; the JSON lacks width/height.
- Whether the generated JSON is publicly hosted and its schema (assumed Unsplash-like, unverified).
- Bandwidth policies of GitLab Pages, Wikimedia Commons and Ubuntu hosts for app hotlinking.
- Accuracy of the blanket README licence versus upstream licences (GFDL, Free Art, CC BY-SA 4.0, one empty entry).

## Authentication, limits, pagination
No authentication, no documented rate limit. Pagination model `Static`: the whole index is available at once; no total/page controls (FR-PAGINATION-008).

## WallHub approach
- Ship or generate a **curated index** (derived from `sources.yml` by a script in `scripts/`, reviewed for licences) and refresh it on user action; no bulk download of images.
- Fetch images from the original hosts on demand through the Rust cache and download.
- Search, tag filters and colour search are local to this provider's index (LocalRefinement, labelled), with precomputed palettes (FR-COLOR-017).
- Dimensions are obtained when an item is first fetched or at index build time.

## Attribution and licensing
Per item: name, author, licence string and source link are displayed (FR-DETAIL-007) and stored with library and download metadata. CC BY-SA requires attribution and share-alike on adaptations; WallHub does not modify images ("fit my screen" is advisory). Items with an empty or unrecognized licence are flagged "licence unknown", not assumed free.

## Capability mapping
See [capabilities](capabilities.md): everything LocalRefinement or Unsupported; PerItem licence; Native download from the original host.

## Status and reconsideration
Planned v0.3.0. Reconsider or drop if: licence review shows the index cannot be redistributed, the repository is archived or removed, or image hosts block app access. Open: where the index lives (generated at build vs fetched).

## Sources (2026-12-10)
https://github.com/CalyxOS/wallpapers - https://raw.githubusercontent.com/CalyxOS/wallpapers/main/README.md - https://raw.githubusercontent.com/CalyxOS/wallpapers/main/sources.yml - GitHub API repository, contents and tree listings - https://calyxos.gitlab.io/wallpapers/photos (404).

## Related
[Providers overview](overview.md) - [Capabilities](capabilities.md) - [v0.3.0](../roadmap/v0.3.0.md)
