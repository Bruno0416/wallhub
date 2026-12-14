# 0006. go_router navigation with the active provider held in state

- **Status:** Superseded by [ADR-0026](0026-native-android-frontend.md) (navigation is now Navigation 3; the "active provider held in state, no route per provider" principle still applies). Kept as history.
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Related:** [ADR-0003](0003-single-active-provider.md), [ADR-0005](0005-state-management-riverpod.md), [ADR-0015](0015-morph-expressive-distribution.md), [information-architecture](../../design/information-architecture.md), [android-app.md](../android-app.md)

## Context

- Providers are switched from a navigation drawer ([information architecture](../../design/information-architecture.md)).
  The provider set grows over versions (Wallhaven v0.1.0, then others) and is data (descriptors from Rust), not code.
- The wallpaper identity is `(provider_id, external_id)`; ids are not unique across providers.
- `flutter.md` rule: "The provider drawer changes the active provider; it does not push routes for each provider."
- Morph's `MorphMaterialApp` has no router constructor (verified in v1.0.0 source); the app uses `MaterialApp.router`
  with `MorphTheme` in `builder` ([android-app.md](../android-app.md)).
- `go_router` 18.2.0 (BSD-3, Dart ^3.12, checked 2026-12-10) is the official package; it supports `StatefulShellRoute`,
  redirects and deep links.

## Decision

Use `go_router` 18.x. **The provider is not part of the routing structure.**

1. Active provider is application state (`activeProviderProvider`, persisted). Picking a provider in the drawer sets
   state; the URL does not change and no history entry is pushed. Rejected: `/p/:providerId` as the explore location.
2. Routes (typed constants, no per-provider branches):

   | Location | Screen | Notes |
   |---|---|---|
   | `/explore` | Explore feed + search of the active provider | Optional `?provider=<id>` is honoured once: redirect sets the active provider, then removes the parameter |
   | `/library` | Library with Favorites / Collections / Downloads sections | `/library/collections/:folderId` for a folder |
   | `/colors` | Colour discovery | |
   | `/settings` | Settings | |
   | `/w/:providerId/:externalId` | Wallpaper details | Top-level (root navigator), over the shell; provider is explicit because the item may come from the library of any provider |
   | `/w/:providerId/:externalId/view` | Fullscreen viewer | |

3. Shell: one `StatefulShellRoute.indexedStack` for the top-level destinations (Explore, Library, Colors; Settings
   reached from the drawer footer as a pushed route). The provider drawer is global to Explore only. Branch count is
   static and independent of the number of providers.
4. Back behaviour: switching provider does not add to the back stack. System back on a detail screen returns to where it
   was opened (feed at same scroll, or library). Back on Explore root returns to the previous shell branch only if the
   user came from another branch; at the first branch it leaves the app. Provider history is never replayed on back.
5. Deep links (documented; Android intent filters added only when a feature needs them):
   `/w/<providerId>/<externalId>` opens details (resolved by Rust, unknown provider or id shows a not-found state, never
   a crash); `/explore?provider=<id>` selects a provider. Unknown or disabled provider ids fall back to the active
   provider with a snackbar. WallHub does not register as handler for provider web URLs in v0.1.0 (open question for
   later versions, because it would need an assetlinks story).
6. Redirect guards: bootstrap-failure route; none for auth (a provider needing a key renders an auth-required state
   inside Explore, it is not a route).

Scroll and state preservation are handled by [state-management.md](../state-management.md#per-provider-state-and-restore)
(per-provider state plus stored scroll offset), not by routing.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| `/p/:providerId` route per provider (or one shell branch each) | Branch set is static at router construction while providers are data; every branch keeps a widget tree and decoded bitmaps alive; drawer switching would create history or need `go` semantics that complicate back; violates the flutter rule above |
| `/explore/:providerId` path | Same back-stack and identity problems; encodes UI selection that is already persisted state; invites a second source of truth |
| Navigator 1 / hand-written Router | More code for deep links and shell; no benefit |
| `auto_route` / `beamer` | Extra dependency, no need beyond go_router capabilities |

## Consequences

- Positive: adding providers needs no router change; a single feed widget serves all providers; back behaviour is
  simple; deep links stay stable (`/w/...` carries the provider because identity requires it).
- Negative / costs: Explore URL is not unique per provider, so route-based screenshots/tests need to set the active
  provider through state; share links to a provider feed rely on the optional query parameter.
- Follow-ups: verify in the v0.1.0 spike that `go_router` coexists with `material_ui` (no `package:flutter/material.dart`
  clash) and that predictive back works with the shell; typed routes via `go_router_builder` are not adopted (would add
  codegen, see [ADR-0005](0005-state-management-riverpod.md)).
