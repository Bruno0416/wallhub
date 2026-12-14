# Roadmap overview

This document is the entry point to the WallHub roadmap: the sequence of versions, what each one delivers, the gates between them and the rules for changing the plan. Dates are intentionally absent; versions are ordered by dependency and are published only when their exit criteria are met with evidence. Status as of 2026-12-10: Foundation (session 01) in progress, no application code exists, v0.1.0 not started.

## Versions at a glance

| Version | Theme | Providers | Status |
|---|---|---|---|
| [Foundation (session 01)](session-01-foundation.md) | Governance, documentation, CI/CD skeleton in bootstrap mode; no app | none | In progress |
| [v0.1.0](v0.1.0.md) | MVP: explore, search, colour, fit-my-screen, detail, download, library, settings, en+es, signed APK | Wallhaven | Planned |
| [v0.2.0](v0.2.0.md) | Second provider validates the capability system; personal-key management; navigation restore | + Alpha Coders | Implemented (review build, not released) |
| [v0.3.0](v0.3.0.md) | Static catalogues, local indexing, precomputed palettes, colour classifications, per-item attribution | + CalyxOS, NASA SVS | Implemented (review build, not released); SVS re-verification after 2026-12-16 |
| [v0.4.0](v0.4.0.md) | Provider expansion with a licence gate, CalyxOS retirement, download authorisation, filled-first icons | + Wallpapers.com, ArtPexels, NexWall; − CalyxOS | Implemented (review build, not released) |
| [v0.5.0](v0.5.0.md) | Provider consolidation (Wallhaven, Alpha Coders) and expressive UX polish; DeviantArt evaluated | − NASA SVS, Wallpapers.com, ArtPexels, NexWall; DeviantArt gated | Implemented (review build, not released); DeviantArt blocked pending permission |
| [v0.6.0](v0.6.0.md) | Explore autoload with "Fits my screen", filled-first drawer, DeviantArt prepared behind its gate, Fluent Icons and Motion extracted into their own repositories | Wallhaven, Alpha Coders; DeviantArt implemented, disabled | Implemented (review build, not released) |
| [v0.7.0](v0.7.0.md) | First public release candidate: twelve UX refinements, hidden tags, exact tag search, filters on every result, validation and unsigned production variants, open-source readiness audit | Wallhaven, Alpha Coders; DeviantArt paused | Implemented locally (session 11), not released |
| [Future](future.md) | Non-committal ideas | - | Unscheduled |

```mermaid
flowchart LR
  F[Foundation] --> V1[v0.1.0 MVP Wallhaven]
  V1 --> V2[v0.2.0 Alpha Coders]
  V2 --> V3[v0.3.0 CalyxOS and NASA SVS]
  V3 --> V4[v0.4.0 Wallpapers.com, ArtPexels, NexWall]
  V4 --> V5[v0.5.0 consolidation and UX polish]
  V5 --> V6[v0.6.0 discovery fixes, DeviantArt readiness, libraries]
  V6 --> V7{{v0.7.0 first public release candidate}}
  V7 -.-> Fu[Future]
```

v0.5.0 narrows the catalogue to Wallhaven and Alpha Coders and polishes the existing experience; v0.6.0 fixes discovery with "Fits my screen", prepares DeviantArt (the third and last provider) behind its gate and extracts the two reusable Kotlin libraries. DeviantArt joins only when its licence and the owner's app registration allow it.

## Rules

1. **One version, one scope.** Items move between versions only by editing the version documents and [requirements](../product/requirements.md) targets in the same change, with the reason recorded.
2. **Exit criteria are evidence-based.** A version is published only when every exit criterion shows PASS with evidence (command output, CI run, device test notes). BLOCKED criteria block publication.
3. **No feature without a requirement** and no requirement without a story and planned test ([traceability](../product/traceability.md)).
4. **Provider gates.** A provider enters a version only after its [compliance checklist](../../.agents/checklists/provider-compliance.md) is complete and its blocking decisions in [risks](risks.md) are closed. Conditional providers do not block the unconditional ones.
5. **Never federated search**, in any version, including [future](future.md) ([ADR-0003](../architecture/decisions/0003-single-active-provider.md)).
6. **Honesty.** Docs never describe planned functionality as available; the status document reflects the real repository state ([status](../project/status.md)).
7. **Release mechanics** (branches, promotion, signing, publication) are defined in [release process](../release/release-process.md); the roadmap only states publication conditions per version.

## Cross-version documents

- [Dependencies](dependencies.md): what each version needs from earlier versions and from outside the repository.
- [Risks and blocking decisions](risks.md): register with owners and gates.
- [Provider overview](../providers/overview.md): provider status and capabilities.
- [Open questions](../project/open-questions.md): decisions awaiting the owner.

## Related

[Vision](../product/vision.md) - [Scope](../product/scope.md) - [Release process](../release/release-process.md)
