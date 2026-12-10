# Roadmap overview

This document is the entry point to the WallHub roadmap: the sequence of versions, what each one delivers, the gates between them and the rules for changing the plan. Dates are intentionally absent; versions are ordered by dependency and are published only when their exit criteria are met with evidence. Status as of 2026-12-10: Foundation (session 01) in progress, no application code exists, v0.1.0 not started.

## Versions at a glance

| Version | Theme | Providers | Status |
|---|---|---|---|
| [Foundation (session 01)](session-01-foundation.md) | Governance, documentation, CI/CD skeleton in bootstrap mode; no app | none | In progress |
| [v0.1.0](v0.1.0.md) | MVP: explore, search, colour, fit-my-screen, detail, download, library, settings, en+es, signed APK | Wallhaven | Planned |
| [v0.2.0](v0.2.0.md) | Second provider validates the capability system; personal-key management; navigation restore | + Alpha Coders | Planned |
| [v0.3.0](v0.3.0.md) | Static catalogues, local indexing, precomputed palettes, colour classifications, per-item attribution | + CalyxOS, NASA SVS | Planned (SVS re-verification required) |
| [v0.4.0](v0.4.0.md) | Conditional: discovery-style provider | + Wallpapers.com | Conditional on terms clarification |
| [v0.5.0](v0.5.0.md) | Conditional: OAuth provider | + DeviantArt | Conditional on permission and licence |
| [Future](future.md) | Non-committal ideas | - | Unscheduled |

```mermaid
flowchart LR
  F[Foundation] --> V1[v0.1.0 MVP Wallhaven]
  V1 --> V2[v0.2.0 Alpha Coders]
  V2 --> V3[v0.3.0 CalyxOS and NASA SVS]
  V3 --> V4{{v0.4.0 Wallpapers.com conditional}}
  V3 --> V5{{v0.5.0 DeviantArt conditional}}
  V4 -.-> Fu[Future]
  V5 -.-> Fu
```

v0.4.0 and v0.5.0 are independent of each other; either may ship first, or be dropped, without affecting v0.3.0.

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
