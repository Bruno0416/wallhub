# Scope and exclusions

This document is the single list of what WallHub does and, more importantly, what it deliberately does not do. Anything on the exclusion list requires an explicit owner decision and an ADR before work starts; agents must reject changes that introduce it.

## In scope (by version)

| Area | Scope | First version |
|---|---|---|
| Exploration of one remote provider at a time (grid, sorts, pagination, detail, fullscreen, zoom) | Yes | [v0.1.0](../roadmap/v0.1.0.md) |
| Per-provider search with capability-driven filters, colour search, "fit my screen" | Yes | v0.1.0 |
| Local library: favorites, folders, download history | Yes | v0.1.0 |
| Download of original files to the device | Yes | v0.1.0 |
| Preferences, light/dark/system theme, English + Spanish, cache management | Yes | v0.1.0 |
| Providers: Wallhaven | Yes | v0.1.0 |
| Providers: Alpha Coders | Yes (per-user key) | [v0.2.0](../roadmap/v0.2.0.md) |
| Providers: CalyxOS (retired in v0.4.0), NASA SVS (retired in v0.5.0) | Yes (static/curated) | [v0.3.0](../roadmap/v0.3.0.md) |
| Providers: Wallpapers.com, ArtPexels, NexWall (all retired in v0.5.0, D-0501) | Yes, viewing; downloads only where the [licence audit](../providers/license-audit.md) allows | [v0.4.0](../roadmap/v0.4.0.md) |
| Providers: DeviantArt | Conditional on permission and licence clarification | [v0.5.0](../roadmap/v0.5.0.md) |

## Explicit exclusions (permanent unless the owner decides otherwise)

| # | Excluded | Why |
|---|---|---|
| X1 | WallHub accounts or login | Product principle P1 ([vision](vision.md)) |
| X2 | Own backend or server component | Privacy, cost, maintenance; local-first |
| X3 | Cloud sync or backup service | Same; local data stays on device |
| X4 | Social features (sharing feeds, comments, follows, profiles) | Out of purpose |
| X5 | Uploads of wallpapers by users | No backend; provider terms |
| X6 | Automatic wallpaper application (setting wallpaper from the app) | Owner decision; avoids WallpaperManager |
| X7 | Periodic wallpaper change / scheduling | Needs background work (X10) |
| X8 | `WallpaperManager` usage | Owner decision |
| X9 | Live wallpapers | Out of purpose |
| X10 | Persistent Android services, background sync, boot receivers | Energy and privacy ([NFR-ENERGY](non-functional-requirements.md#energy)) |
| X11 | Image editor (crop, filters, text) | Out of purpose; "fit my screen" is advisory and never modifies files |
| X12 | AI image generation or AI features on user content | Out of purpose |
| X13 | iOS, desktop, web targets initially | Android first; revisit only after v0.5.0 |
| X14 | HTML scraping of any site | Provider compliance ([providers rules](../../.agents/rules/providers.md)) |
| X15 | Reverse engineering private APIs | Same |
| X16 | Bulk download of a provider catalogue, mass-download features | Provider terms (e.g. Wallhaven FAQ asks not to) |
| X17 | Plaintext credentials anywhere (source, SQLite, logs, prefs files) | [Security](../architecture/security.md) |
| X18 | Ads, subscriptions, in-app purchases, monetization of any kind | Owner decision; several provider terms forbid commercial use |
| X19 | Federated search, "All providers", mixed remote feeds, cross-provider ranking | [ADR-0003](../architecture/decisions/0003-single-active-provider.md) |
| X20 | Analytics, telemetry, advertising identifiers, third-party tracking SDKs | Privacy (P16) |

## Allowed minimal Android integration

The Kotlin app may use the platform only for: storing downloaded files through Android's storage
system (the exact mechanism - MediaStore or Storage Access Framework - is decided in
[downloads](../architecture/downloads.md)), reading and writing credentials in Android Keystore-backed
secure storage, opening external links in the browser or the provider app (`url_launcher`), reading
display metrics for "fit my screen" ([FR-DEVICE-001](requirements.md#fr-device-fit-my-screen)), and
the system share/open of a downloaded file if needed. Anything else (notifications, background
services, broad storage permissions) needs a documented need first.

## Scope-change procedure

1. Open a question in [`docs/project/open-questions.md`](../project/open-questions.md).
2. If the owner approves, write or supersede an ADR, then update this file, [requirements](requirements.md) and [traceability](traceability.md) in the same change.

## Related

[Vision](vision.md) - [Requirements](requirements.md) - [Roadmap](../roadmap/overview.md)
