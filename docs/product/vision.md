# Product vision and principles

This document states what WallHub is for, who it serves and the 17 approved product principles that every requirement, design and architecture decision must respect. Nothing here describes implemented functionality: as of 2026-12-10 the repository is in the foundation phase and the first app version is planned as [v0.1.0](../roadmap/v0.1.0.md).

## Vision

WallHub is a private Android app to discover, search, organize and download wallpapers from several
independent providers, one provider at a time, with a fast, private, local-first experience. It
takes no account, runs no backend and keeps personal data (favorites, folders, history,
preferences) on the device in SQLite.

Primary actor: **the owner-user**, a single person using the app on their own Android phone, who
wants to find a wallpaper that fits their screen, keep it organized and download the original file.
There are no other actors in scope (no uploader, no moderator, no social graph).

## Product principles

| # | Principle | Consequence (requirements) |
|---|---|---|
| P1 | No account. WallHub never asks the user to sign up or log in to WallHub. | [scope](scope.md), FR-SETTINGS-008 |
| P2 | Start immediately. First launch shows content, no onboarding wall, no mandatory key. | FR-EXPLORE-001 |
| P3 | Wallhaven is the default provider. | FR-PROVIDER-010 |
| P4 | Optional external credentials are supported only when the provider's API allows them (e.g. Wallhaven API key, Alpha Coders personal key). They are the user's own, stored on-device. | FR-SETTINGS-002, NFR-SECURITY-001 |
| P5 | Each provider has its own search experience. | FR-SEARCH-017, FR-SEARCH-018 |
| P6 | Federated search is permanently excluded. | [ADR-0003](../architecture/decisions/0003-single-active-provider.md) |
| P7 | Remote results are never mixed across providers. | ADR-0003, FR-PROVIDER-006 |
| P8 | Filters, chips and sorts adapt to the active provider's declared capabilities. | FR-SEARCH-018, FR-EXPLORE-010 |
| P9 | Pagination is independent per provider and per query. | FR-PAGINATION-001 |
| P10 | Favorites, folders and downloads form one shared local library across providers. | FR-LIBRARY-* |
| P11 | The origin (provider) of every item is always identifiable. | FR-DETAIL-005, FR-LIBRARY-007 |
| P12 | Downloads keep the original file when it exists and the provider authorizes it. | FR-DOWNLOAD-001 |
| P13 | The UI uses the Material 3 Expressive design system. | [design rules](../../.agents/rules/design-system.md) |
| P14 | Rust owns business logic; the native Kotlin/Compose app renders and navigates. | [architecture overview](../architecture/overview.md) |
| P15 | SQLite is the source of truth for local personal data. | [data schema](../data/schema.md) |
| P16 | Priorities, in order of tie-break: privacy, fluidity, energy, maintainability. | [NFRs](non-functional-requirements.md) |
| P17 | New providers are added without rewriting features (capability-driven UI). | NFR-MAINTAINABILITY-001 |

## Product goals for v0.1.0

1. A user installs a signed APK and, within seconds and without any setup, browses Wallhaven.
2. They can find wallpapers by text, tags, resolution, orientation, ratio, colour and "fits my screen".
3. They can see a wallpaper full-screen, zoom, download the original, favorite it and file it in folders.
4. The app is usable offline for everything stored locally, and degrades clearly when offline.
5. The architecture already supports adding a second provider without UI rewrites (validated in
   [v0.2.0](../roadmap/v0.2.0.md)).

## Non-goals

See [scope](scope.md) for the exclusion list. In short: no accounts, no backend, no sync, no social,
no automatic wallpaper setting, no editor, no AI, no scraping, no monetization.

## Related

[Scope](scope.md) - [Requirements](requirements.md) - [Roadmap overview](../roadmap/overview.md) - [Provider overview](../providers/overview.md)
