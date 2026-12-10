# Providers overview

This document lists every wallpaper provider WallHub has evaluated, its status and planned version, and the rules that apply to all of them. Detail per provider lives in its own document; the capability comparison is in [capabilities](capabilities.md). Research access date for all facts: **2026-12-10**; anything not read in a primary source is marked "Uncertain" in the provider document, never assumed.

## Principles

- **One remote provider at a time** ([ADR-0003](../architecture/decisions/0003-single-active-provider.md)): no federated search, no "All providers", no mixed feeds, no cross-provider ranking. The local library may mix origins and always shows each item's provider.
- **Official, documented, permitted access only**: no scraping, no private API reverse engineering, no bulk catalogue downloads, no shared API key embedded in the APK ([providers rules](../../.agents/rules/providers.md), [compliance checklist](../../.agents/checklists/provider-compliance.md)).
- **Capabilities, not provider names, drive the UI**: each provider declares capabilities with a support level (Native, LocalRefinement, RequiresAuth, PerItem, Unsupported).
- **Identity** of a remote wallpaper is `(provider_id, external_id)`; provider ids are lowercase kebab and stable forever (`wallhaven`, `alpha-coders`, `calyxos`, `nasa-svs`, `wallpapers-com`, `deviantart`).
- **Sensitive content** is off by default and governed by each provider's own rules.

## Status table

| Provider | Id | Status | Version | Key / auth | Pagination | Main blocker |
|---|---|---|---|---|---|---|
| [Wallhaven](wallhaven.md) | `wallhaven` | Planned, default provider | v0.1.0 | Optional API key | Page, 24/page, totals | None (no app terms found; mass download discouraged) |
| [Alpha Coders](alpha-coders.md) | `alpha-coders` | Planned | v0.2.0 | Required personal key (BYO) | Page, 30/page, no totals, 200-page cap | R-02: terms not read, personal-use only |
| [CalyxOS wallpapers](calyxos.md) | `calyxos` | Planned | v0.3.0 | None | Static | R-08: JSON hosting and licences per item |
| [NASA SVS](nasa-svs.md) | `nasa-svs` | Planned, needs re-verification | v0.3.0 | None | Offset (`limit`/`offset`), tiny catalogue | R-01: domain redirect on 2026-12-16 |
| [Wallpapers.com](wallpapers-com.md) | `wallpapers-com` | Conditional | v0.4.0 | Optional key | None (max 60) | R-03: ToS conflict |
| [DeviantArt](deviantart.md) | `deviantart` | Conditional | v0.5.0 | OAuth 2.1 + PKCE | Offset or cursor | R-04: licence and issue #388 |
| ArtPexels | - | Evaluating, not scheduled | future | Emailed key bound to package id | Page with totals | Key cannot be embedded; see [alternatives](alternatives.md) |
| NexWall | - | Excluded until official docs exist | - | Unknown | Unknown | No official documentation found |
| Unsplash, Pexels, ArtStation, Apple | - | Excluded | - | - | - | See [excluded providers](excluded-providers.md) |

Only released providers appear in the app drawer (FR-PROVIDER-011); conditional providers stay hidden until their blocking decisions in [risks](../roadmap/risks.md) are closed.

## Provider document structure

Every provider document uses the same sections: Status, Verified facts, Uncertain, Sources (URL + date), Authentication, Endpoints, Parameters and enums, Pagination model, Limits, Attribution, Licensing, Content rules, Capability mapping, Reconsideration conditions. Documents are updated with the date of any live check.

## Adding a provider

Follow the [integration guide](integration-guide.md).

## Related

[Capabilities matrix](capabilities.md) - [Roadmap](../roadmap/overview.md) - [Provider system architecture](../architecture/provider-system.md)
