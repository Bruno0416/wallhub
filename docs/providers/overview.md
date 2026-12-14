# Providers overview

This document lists every wallpaper provider WallHub has evaluated, its status and planned version, and the rules that apply to all of them. Detail per provider lives in its own document; the capability comparison is in [capabilities](capabilities.md). Research access dates: **2026-12-10**, and **2026-12-11** for the v0.4.0 providers ([licence audit](license-audit.md)); anything not read in a primary source is marked "Uncertain" in the provider document, never assumed.

## Principles

- **One remote provider at a time** ([ADR-0003](../architecture/decisions/0003-single-active-provider.md)): no federated search, no "All providers", no mixed feeds, no cross-provider ranking. The local library may mix origins and always shows each item's provider.
- **Official, documented, permitted access only**: no scraping, no private API reverse engineering, no bulk catalogue downloads, no shared API key embedded in the APK ([providers rules](../../.agents/rules/providers.md), [compliance checklist](../../.agents/checklists/provider-compliance.md)).
- **Capabilities, not provider names, drive the UI**: each provider declares capabilities with a support level (Native, LocalRefinement, RequiresAuth, PerItem, Unsupported).
- **Identity** of a remote wallpaper is `(provider_id, external_id)`; provider ids are lowercase kebab and stable forever (`wallhaven`, `alpha-coders`, `deviantart`; the retired `calyxos`, `nasa-svs`, `wallpapers-com`, `artpexels` and `nexwall` stay reserved).
- **Sensitive content** is off by default and governed by each provider's own rules.

## Status table

| Provider | Id | Status | Version | Key / auth | Pagination | Main blocker |
|---|---|---|---|---|---|---|
| [Wallhaven](wallhaven.md) | `wallhaven` | Implemented, default provider | v0.1.0 | Optional API key | Page, 24/page, totals | None (no app terms found; mass download discouraged) |
| [Alpha Coders](alpha-coders.md) | `alpha-coders` | Implemented (review builds, not published) | v0.2.0 | Required personal key (BYO) | Page, 30/page, no totals, 200-page cap | R-02: terms not read (HTTP 403 to automated clients), personal-use only |
| [CalyxOS Wallpapers](calyxos.md) | `calyxos` | Retired in v0.4.0 (D-0401); saved items kept | v0.3.0 only | - | - | Catalogue too small |
| [NASA SVS](nasa-svs.md) | `nasa-svs` | Retired in v0.5.0 (D-0501); saved items kept | v0.3.0 to v0.4.x | - | - | Only Wallhaven and Alpha Coders stay active |
| [Wallpapers.com](wallpapers-com.md) | `wallpapers-com` | Retired in v0.5.0 (D-0501); saved items kept | v0.4.x only | - | - | Only Wallhaven and Alpha Coders stay active |
| [ArtPexels](artpexels.md) | `artpexels` | Retired in v0.5.0 (D-0501); saved items kept | v0.4.x only | - | - | Only Wallhaven and Alpha Coders stay active |
| [NexWall](nexwall.md) | `nexwall` | Retired in v0.5.0 (D-0501); saved items kept without images | v0.4.x only | - | - | Display-only licence; saved images never fetched again |
| [DeviantArt](deviantart.md) | `deviantart` | Implemented, disabled (gate closed: no client id, licence gate off) | v0.6.0 (code only) | User account, OAuth 2.1 + PKCE (public client) | Offset, 24/page, `has_more` | R-04: licence and issue #388; owner app registration |
| ArtStation | - | Evaluating, not committed | - | - | - | Terms restrict aggregation for download; no official API |
| Unsplash, Pexels, Apple | - | Excluded | - | - | - | See [excluded providers](excluded-providers.md) |

Only released providers appear in the app drawer (FR-PROVIDER-011); conditional providers stay hidden until their blocking decisions in [risks](../roadmap/risks.md) are closed.

## Provider document structure

Every provider document uses the same sections: Status, Verified facts, Uncertain, Sources (URL + date), Authentication, Endpoints, Parameters and enums, Pagination model, Limits, Attribution, Licensing, Content rules, Capability mapping, Reconsideration conditions. Documents are updated with the date of any live check.

## Adding a provider

Follow the [integration guide](integration-guide.md).

## Related

[Capabilities matrix](capabilities.md) - [Roadmap](../roadmap/overview.md) - [Provider system architecture](../architecture/provider-system.md)
