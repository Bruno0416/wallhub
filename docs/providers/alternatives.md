# Alternative provider candidates

This document records providers that were evaluated but are not scheduled in any version, with what is verified, why they are not planned and the conditions under which they could be reconsidered. They are not excluded permanently like those in [excluded providers](excluded-providers.md), but nothing here may be implemented without an owner decision and a completed compliance review. Research access date: 2026-12-10.

## ArtPexels

**Status:** evaluating, unscheduled ([future](../roadmap/future.md)). It has an official, documented API with a personal/open-source key policy and simple page pagination, but is not planned in any version.

### Verified facts
- Docs: `https://artpexels.com/api-docs`; policy `https://artpexels.com/api-policy` (updated May 2026); terms `https://artpexels.com/terms` (last updated Jan 2024).
- Base `https://artpexels.com/api`. "Keys are free for personal and open-source applications"; obtained by emailing the site (address obfuscated), not self-serve.
- Auth: header `X-API-Key: apx_...` or `?api_key=`. Mobile apps must bind a **package id** sent in `x-app-package` or `x-api-origin`; an unmatched origin returns 403. Default 60 req/min; 429 on excess; IP blocklisting for scrapers; logs of IP/UA/referrer/path auto-purged after 7 days.
- "Keys must not be embedded in public client bundles or public repos": conflicts with shipping an APK with an embedded key; a per-user key flow would be needed and its acceptability is unclear.
- Endpoints: `GET /wallpapers` (`page`, `limit` default 20 with "all" or -1 allowed, `orientation` = landscape|portrait|square, `sort` = recent|popular|featured|random, `category`, `subCategory`, `search`), `GET /categories`, `GET /api-status/data` (public). Response items: `id, title, description, tags, category, resolution, width, height, fileSize, views, downloads, slug, thumbnailUrl, fullImageUrl, isAiGenerated, createdAt` plus `pagination{currentPage,totalPages,totalItems,itemsPerPage}`.
- Content includes AI-generated wallpapers (flagged by `isAiGenerated`) and copyrighted fan categories (anime, Avengers, K-POP, superhero...). ToS: "temporarily download one copy ... for personal, non-commercial transitory viewing only ... may not modify or copy the materials; ... mirror". Policy mentions "AdSense safety" (ad-monetized site).

### Uncertain
Error and status-code semantics (401 vs 403), attribution, per-image licence, NSFW parameter (none documented), whether the package-id binding is compatible with a signed APK distributed privately, and operator stability (single small operator).

### Why not planned
Package-bound emailed key conflicts with "no embedded keys" and with per-user keys; ToS limits to transitory viewing (a downloader app conflicts); AI-generated content mixes with human art; stability risk.

### Reconsideration conditions
Operator confirms in writing that a personal app with per-user keys and downloads is allowed; documents licence per item; offers self-serve keys. Then it would be a Page-model provider with totals, Native orientation/sort/categories/search.

## NexWall

**Status:** excluded until official documentation exists.
- Only a third-party listing was found (`https://jentic.com/apis/kodnextech.com/kodnextech.md`) describing a "Kodnextech NexWall Wallpaper REST API": phone-portrait wallpapers up to 4K, free/pro/ultra tiers, bearer token auth, keyless demo (reported 10 req/min and 30/day per IP), endpoints `/categories`, `/categories/{id}/wallpapers`, `/wallpapers`, `/wallpapers/{id}`, `per_page` up to 100, `updated_since`, sorts newest|oldest|popular|random, per-wallpaper licence string.
- The operator appears to be Kodnex Technologies (an agency site); `nexwall.app` did not resolve and `nexwall.com` returned an empty page. Official terms and API docs were **not found**; the third-party text may be an aggregate and must not be relied on. December 2026 status unknown.
- Reconsider when an official API reference and terms are published by the operator. Until then no code, no tests.

## Evaluation criteria for any new candidate

1. Official, documented API or published catalogue; no scraping.
2. Terms allow a third-party personal app and downloads, or the operator confirms it.
3. Keys are per-user or optional; nothing must be embedded in the APK.
4. Per-item licence or credit information is available or the policy is clear.
5. Capabilities add value without breaking ADR-0003 (it adds a provider; it never merges results).

## Related

[Providers overview](overview.md) - [Excluded providers](excluded-providers.md) - [Integration guide](integration-guide.md)
