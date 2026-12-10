# Wallpapers.com

Wallpapers.com offers a free, read-only JSON API with three endpoints for daily, random and keyword wallpapers, but its site terms conflict with automated use and the per-item licence is not exposed. This document records the verified API, the conflicting terms and what must be clarified before any integration. Status: **conditional, planned for [v0.4.0](../roadmap/v0.4.0.md) only if [R-03](../roadmap/risks.md) is closed**; hidden from the app until then. Not implemented. Research access date: 2026-12-10.

## Verified facts

### API (https://wallpapers.com/api/)
- "A free, read-only JSON API". Base `https://wallpapers.com/api/v1/`. Versioned `v1`; fields may be added without notice.
- Auth optional: header `X-API-Key: wpc_...` (recommended) or `?key=`. Anonymous is throttled per IP (about 30/min soft cap); a free key (requires signing in at wallpapers.com; counter at `/account/api-keys/`) allows 60/min.
- Only three endpoints:
  | Endpoint | Parameters |
  |---|---|
  | `GET /api/v1/daily-wallpaper` | none; editor pick refreshed every 24 h UTC |
  | `GET /api/v1/random` | `type` = `wallpaper` (default), `background`, `picture`, `svg`, `png`; `q` optional keyword slug |
  | `GET /api/v1/keyword/<slug>` | `limit` (default 24, max 60); "First N wallpapers"; no page/offset documented |
- No search, no detail, no related, no categories list. Pagination model: `None`.
- Response fields (daily): `success, id, title, alt, thumb, high, webp, url, credit_url, credit_text`. `high` = `https://wallpapers.com/images/high/...jpg`; `thumb` = `/images/thumbnail/...`.

### Licence and attribution
"API responses are free to use. Wallpaper images themselves carry the license shown on each wallpaper page (most are free with attribution). Linking back to credit_url is required."

### Site terms (https://wallpapers.com/terms, last updated 1 Dec 2025)
- Prohibited: "(b) Use automated scripts to collect information from or otherwise interact with the Service" (tension with the API clause; scope unclear).
- Fair Use Policy: free account users 5 digital assets per day; premium 80/day plus 20 "Premium Credits"/day for hi-res.
- Footer: "Wallpapers are for personal use only." Download modal: "You're downloading the standard (low-res) version ... Free: Maximum size HD (1280p); Premium: 8K Ultra HD", with ads for free users.
- Content mix includes fan art, anime, games, celebrity wallpapers (mostly copyrighted subjects) and a creator marketplace.

## Uncertain
- Maximum resolution of `high`; whether `high` URLs bypass the 5/day or 1280p tier limits (using API URLs to circumvent premium gating would be risky).
- Per-wallpaper licence: not in the API; programmatically unknown.
- 401/429 behaviour, rate-limit headers, `Retry-After`, invalid-key behaviour: undocumented.
- NSFW/sensitivity filtering: nothing documented. Device/orientation filtering: none (maybe `q=mobile`).
- Whether a mobile client calling the API is allowed given the anti-automation clause (terms page read only partly through text extraction: 258 KB, searched for personal use/commercial/download/scrap).

## Capability mapping
See [capabilities](capabilities.md): Native daily, random (`type`, `q`) and keyword list; everything else Unsupported; PerItem rights; no totals or paging; credit link mandatory.

## Blocking decision and conditions
Do not integrate until: (1) the owner decides whether to accept the terms risk; (2) preferably written clarification from the operator that a free personal app using the documented API with `credit_url` is allowed and which image URL/quality may be downloaded; (3) a rights rule exists for downloads (FR-DOWNLOAD-015): only offer a download where the licence is established or the operator confirmed it; (4) no scraping of wallpaper pages to learn licences. **Reconsider** when: terms are clarified in writing, the API documents per-item licences or paging, or an official app-use clause appears. **Cancel** (move to [excluded](excluded-providers.md)) if the operator refuses or the terms are enforced against automated access.

## Sources (2026-12-10)
https://wallpapers.com/api/ - https://wallpapers.com/terms

## Related
[Providers overview](overview.md) - [Capabilities](capabilities.md) - [v0.4.0](../roadmap/v0.4.0.md)
