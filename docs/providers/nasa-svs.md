# NASA Scientific Visualization Studio (SVS)

NASA SVS publishes public-domain scientific visualizations through a public JSON API; a handful of its pages are desktop and phone wallpapers. This document records the verified API, the licence and credit rules and, critically, the domain migration scheduled for 2026-12-16 that invalidates assumptions until re-verified. Status: **planned for [v0.3.0](../roadmap/v0.3.0.md)**, blocked by [R-01](../roadmap/risks.md). Not implemented. Research access date: 2026-12-10.

## Verified facts

### Timing warning
The SVS pages (14866, 14146) show: "The SVS website is moving to a new home! ... all of our content is fully available at its new home on science.nasa.gov! On Wednesday, December 16th all URLs pointing to this site will be redirected to our new host, and there is no action needed on your part. We do not expect this to break any existing links or functionality". The banner does not state the year; 2026-12-16 is a Wednesday and is six days after the research date. At fetch time `https://svs.gsfc.nasa.gov/14146/` returned HTTP 200 (no redirect yet).

### API (https://svs.gsfc.nasa.gov/help/, "Last updated March 27th, 2024")
- Public, GET, JSON; no key or authentication documented; no rate limits documented.
- Search API: `https://svs.gsfc.nasa.gov/api/search/?{params}`; params include `search=`, `missions=`; `limit` (default 100, max 2000; `none|all` still capped) and `offset`; response `count, next, previous, results[]{id,url,result_type,release_date,title,description,hits}`. A test of `?search=wallpapers&limit=3` returned `count` 8: a tiny catalogue.
- Page API: `https://svs.gsfc.nasa.gov/api/{page ID}/` (e.g. `/api/14146`) returns `id,url,page_type,title,description,release_date,update_date,main_image,main_video,main_credits,media_groups[],credits[],missions,keywords[],related,...`. Gallery pages and a Dial-A-Moon API also exist.

### Wallpaper pages found
- 14146 "Black Hole Desktop & Phone Wallpapers" (released 2022-05-04, updated 2025-07-10): files under `https://svs.gsfc.nasa.gov/vis/a010000/a014100/a014146/`: `X_desktop.png` 1920x1080 and `X_phone.png`/`X_mobile.png` 1080x1920 pairs (some `phone1/phone2`), `_desktop_print.jpg` 1024x576, `_searchweb.png` 320x180, `_thm.png` 80x40, and `BHWP_Wallpaper_Horizontal/Vertical/Sq` png+jpg at 3840x2160, 2160x3840, 2160x2160. Credits per image in text (e.g. "NASA's Goddard Space Flight Center/Scott Noble").
- 14866 "Cosmic Desktop & Phone Wallpapers" (released 2025-07-15): `..._desktop.png` (1920x1080, about 3.6 MB) and `..._mobile.png` (1080x1920) with alt text and descriptions (page HTML read; page API JSON not fetched).
- 14574 (Black Hole Week 2024 poster) appeared in search. There is no curated wallpaper tag/keyword; discovery needs manual curation of page ids. Mobile wallpapers are multi-MB 1080x1920 PNGs.

### Licence and credit
Help FAQ: "All of our content is in the public domain (unless otherwise noted), meaning that it is free to download, use, and redistribute for whatever purposes you see fit. For more information, see NASA's media usage guidelines." Exception: licensed music in videos. Credit lines appear on each page (e.g. "Credit: NASA/JPL-Caltech") and in media `alt_text`.

## Uncertain
- Post-migration API URL and schema on `science.nasa.gov`, and whether `/vis/...` file URLs persist (**blocking**).
- Rate limits, user-agent policy, cache headers.
- Content of NASA's media usage guidelines (not fetched): normally credit and "no implied endorsement"; unverified here.
- Existence of a keyword field for wallpapers; discovery of all wallpaper pages other than 14146 and 14866.

## Authentication, pagination, limits
None required. Pagination model: `Offset` (`limit`, `offset`, `count`) at API level; WallHub presents a curated, locally indexed list (Static, FR-PAGINATION-008). No documented limits; WallHub self-limits conservatively.

## WallHub approach
Curated list of wallpaper page ids resolved through the page API at index time; per-item credit shown in detail and stored with downloads ("Credit: ...", no endorsement claim); desktop/phone file pairs exposed as orientation (PerItem); precomputed palettes for colour search; download of original PNG/JPG from NASA hosts.

## Capability mapping
See [capabilities](capabilities.md): mostly LocalRefinement over the curated index; Native `search=` only if the API survives; PerItem credit; Native original download.

## Status and reconsideration
Planned v0.3.0 only after: (1) re-verification after 2026-12-16 with date recorded here; (2) read of NASA media usage guidelines; (3) decision whether the catalogue (a few pages) justifies a provider. Drop or convert to a shipped static list if the API is gone.

## Sources (2026-12-10)
https://svs.gsfc.nasa.gov/help/ - https://svs.gsfc.nasa.gov/14866/ - https://svs.gsfc.nasa.gov/14146/ - https://svs.gsfc.nasa.gov/api/14146 - https://svs.gsfc.nasa.gov/api/search/?search=wallpapers&limit=3.

## Related
[Providers overview](overview.md) - [Capabilities](capabilities.md) - [v0.3.0](../roadmap/v0.3.0.md)
