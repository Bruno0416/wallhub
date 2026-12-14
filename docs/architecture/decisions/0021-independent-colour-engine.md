# 0021. Colour engine written in WallHub, independent of Huegen

- **Status:** Accepted
- **Date:** 2026-12-10
- **Deciders:** owner
- **Supersedes:** [ADR-0014](0014-color-engine-huegen-vendoring.md)
- **Related:** [color-engine](../color-engine.md), [module boundaries](../module-boundaries.md)

## Context

ADR-0014 planned to vendor a slice of the owner's Huegen project (colour maths, quantiser, scoring,
theme mode). The owner clarified on 2026-12-10 that WallHub and Huegen are completely independent
projects: Huegen must not be a dependency, submodule or source of code for WallHub, and its
algorithms (Aurora, Umbra, colour-scheme generation) must not be incorporated.

## Decision

1. `engine::domain::colors` contains only the maths WallHub's colour search needs, written in this
   repository from public definitions: HEX parsing/formatting, sRGB → linear → OKLab (Björn
   Ottosson's published matrices), Euclidean OKLab distance, nearest provider-palette colour with a
   deterministic tie-break, palette distance for local ordering, and match-quality bands
   (`Exact`, `Close` ≤ 0.10, `Approximate` ≤ 0.20, `Distant`; OQ-012 working values).
2. No code, files, headers or algorithms are copied from Huegen. No `THIRD_PARTY.md` entry for it.
3. Fit-my-screen maths lives in its own module `engine::domain::fit`.
4. Features that would need extraction from images (dominant colours, clustering, light/dark
   classification) are out of v0.1.0 scope; when planned, they are designed and written in WallHub
   under a new ADR.
5. App theming keeps using only the approved DTCG tokens (`design/system/tokens/wallhub.tokens.json`).

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Vendor a Huegen slice (ADR-0014) | Rejected by the owner: the projects are independent |
| `palette` crate for OKLab | A dependency for about 30 lines of well-known maths |

## Consequences

- Positive: no cross-project coupling, licensing or attribution; small, fully tested module.
- Negative: future image colour extraction must be built from scratch.
- Follow-ups: color-engine.md sections about Huegen reuse are historical only.
