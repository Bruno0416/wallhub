# Provider licence and access audit (v0.4.0, retirements v0.5.0)

This document is the licence gate of v0.4.0 (updated for v0.5.0, where only Wallhaven and Alpha
Coders stay active): for every provider it records what the
official sources allow (API access, authentication, attribution, display, caching, permanent
download) and the authorisation status WallHub applies. A provider or capability is enabled only
as far as this table allows. "API technically accessible" is never read as "content legally
downloadable": a response that contains an image URL is not a download permission. Sources were
read on **2026-12-11** unless stated otherwise; exact quotes are in each provider document.

## Status vocabulary

| Status | Meaning in the app |
|---|---|
| SUPPORTED | Works without configuration within the documented limits |
| SUPPORTED_WITH_AUTH | Works with the user's own key (never a shared key in the APK) |
| CONDITIONAL | Allowed with limits the app enforces (quota, keyless preview, attribution) |
| EXTERNAL_ONLY | The app shows the item and links to the source page; the action itself happens there |
| UNSUPPORTED | Not offered; the API or the terms do not provide it |
| BLOCKED_PENDING_PERMISSION | Not offered until the provider confirms in writing; the code path stays behind the capability |

The engine enforces downloads: `Capabilities::download` (`Authorized`, `PendingPermission`,
`DisplayOnly`) is checked when a download starts, is retried and before the transfer, and a
refused download fails with `DownloadNotAuthorized`. The app hides the action and offers
"Open on <provider>" instead.

## Matrix

| Provider | API | Authentication | Attribution | Display | Cache | Download | Restrictions | Authorisation |
|---|---|---|---|---|---|---|---|---|
| [Wallhaven](wallhaven.md) | Official v1, documented | Optional personal key (`X-API-Key`) | Source page per item | SUPPORTED | Normal LRU | SUPPORTED (personal use; no bulk) | 45 req/min; NSFW off by default; mass downloading discouraged | Unchanged since v0.1.0 |
| [Alpha Coders](alpha-coders.md) | Official API 4.0 | Required personal key | Source page per item | SUPPORTED_WITH_AUTH | Normal LRU | SUPPORTED_WITH_AUTH (private personal, non-commercial) | 30/min, 500/day, 200 pages; R-02 terms page unreadable to automated clients | Unchanged since v0.2.0 (owner decision pending on R-02) |
| [NASA SVS](nasa-svs.md) (retired v0.5.0, D-0501; row kept as history) | Curated index built from the SVS page API | None | Credit line and "Not endorsed by NASA" per item | SUPPORTED | Normal LRU | SUPPORTED (public domain with credit) | Re-verify after the 2026-12-16 move to science.nasa.gov | Unchanged since v0.3.0 |
| [Wallpapers.com](wallpapers-com.md) (retired v0.5.0, D-0501; row kept as history) | Official read-only API v1 (3 endpoints) | Optional personal key (`X-API-Key`) | `credit_url` link required; per-item page link shown | CONDITIONAL | Normal LRU; daily pick and keyword lists cached in memory | BLOCKED_PENDING_PERMISSION (`PendingPermission`): Fair Use limits free users to 5 downloads/day of the standard low-res file; per-item licence only on the page | Terms §5.2(b) on automated scripts; no paging (max 60) | Viewing enabled by owner decision D-0402; download waits for written permission |
| [ArtPexels](artpexels.md) (retired v0.5.0, D-0501; row kept as history) | Official REST API v1.0 | Required personal key (`X-API-Key`) bound to the app package (`x-app-package`) | Provider credit and licence note | SUPPORTED_WITH_AUTH | Normal LRU | BLOCKED_PENDING_PERMISSION (`PendingPermission`): site terms grant "temporarily download one copy … for personal, non-commercial transitory viewing only" | 60 req/min; keys free for personal and open-source apps, by email | Viewing enabled; download waits for written permission |
| [NexWall](nexwall.md) (retired v0.5.0, D-0501; row kept as history) | Official developer API v1 (docs page refuses automated reads: HTTP 403) | Optional Bearer key; keyless demo endpoint | Rights notice from the response (`license`) | SUPPORTED_WITH_AUTH; keyless preview CONDITIONAL | Short-lived (≤ 6 days, licence: withdrawn content deleted within 7 days) | UNSUPPORTED (`DisplayOnly`): "This license covers only the right to display API-delivered images" | Free plan 100/day, 60/min; demo 10/min, 30/day per IP | Viewing enabled; download not offered |
| [DeviantArt](deviantart.md) (evaluated v0.5.0, not integrated) | Official OAuth 2.0 API v1 (browse by tag, artist-controlled download endpoint) | OAuth Authorization Code + PKCE S256, public client (no secret in the APK); needs the owner's registered `client_id` | Artist and deviation page per item | BLOCKED_PENDING_PERMISSION | n/a | BLOCKED_PENDING_PERMISSION; would honour the artist's download setting | API licence grants use "solely … to access Sta.sh"; Schedule 1 attribution text missing; public question (issue #388) unanswered | No code; re-check recorded 2026-12-12 ([gate](../roadmap/v0.5.0.md#deviantart-gate)) |

Retired in v0.4.0: CalyxOS Wallpapers (`calyxos`), see [calyxos](calyxos.md) and decision D-0401.
Retired in v0.5.0: NASA SVS, Wallpapers.com, ArtPexels and NexWall (decision D-0501); their rows
above describe the terms that applied while they were active. Saved library items of retired
providers keep their snapshot, attribution and licence; nothing is downloaded again. Thumbnails of
saved items still load from the former image hosts, except NexWall: its display-only licence
requires withdrawn content to disappear within 7 days, so its saved items show no image and the
legacy short-lived cache copies are deleted ([nexwall](nexwall.md)). A download of NASA SVS or
CalyxOS that was verified but not yet published to the gallery before the retirement can still be
published by a commit-only retry, with no network request; retained files of providers that never
authorised downloads are removed at start-up as temporary data.

## Sources consulted (2026-12-11)

- Wallpapers.com: https://wallpapers.com/api/ , https://wallpapers.com/terms (last updated
  2025-12-01); live anonymous calls to the three endpoints (one each) to confirm response shapes.
- ArtPexels: https://artpexels.com/api-docs , https://artpexels.com/api-policy ("Updated May
  2026"), https://artpexels.com/terms , https://artpexels.com/copyright. No live call (key needed).
- NexWall: https://nexwall.kodnextech.com/wallpaper-api , /wallpaper-api/pricing ,
  /wallpaper-api/license (last updated 2026-11-24); /wallpaper-api/docs answered HTTP 403 to
  automated reads and was not read; one live keyless demo call to confirm the item shape.
- Wallhaven, Alpha Coders, NASA SVS: unchanged, see their documents (2026-12-10).

## Open items

- OQ-015 (download permission for Wallpapers.com and ArtPexels), OQ-016 (NexWall documentation)
  and OQ-017 (ArtPexels key registration) no longer block anything since the v0.5.0 retirement.

## Related

[Providers overview](overview.md) - [Capabilities](capabilities.md) -
[Downloads](../architecture/downloads.md) - [Risks](../roadmap/risks.md)
