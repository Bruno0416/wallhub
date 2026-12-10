# 0014. Colour engine: vendor a minimal slice of Huegen

- **Status:** Superseded by [ADR-0021](0021-independent-colour-engine.md) (owner, 2026-12-10: WallHub and Huegen are independent; nothing is vendored)
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Related:** [color-engine](../color-engine.md), [dependency strategy](../dependency-strategy.md), FR-COLOR-006..017, FR-COLOR-007

## Context

Colour discovery needs OKLab maths, dominant-colour extraction and classification in Rust.
Huegen (`Bruno0416/huegen`, private, MIT, copyright 2026 Bruno0416) already contains deterministic
OKLab K-means++ quantisation, scoring, WCAG helpers and a dark/light detector. Audit on
2026-12-10 of `origin/main` at `6911b80ceaf7bbaf91ce5d3b1d605033ebad4560` (v0.6.0, 2026-11-15):
`color` 302 lines, `quant` 464, `scoring` 373, `theme_mode` 269, `types` 455, `image` 209. The crate
also contains ffmpeg-based video loading (`media`), Wallpaper Engine package parsing, UI palette and
scheme generation. The repository is private, so CI needs credentials to fetch it. A newer v1 engine
exists on `origin/feature/huegen-v1-rust-engine` (release candidate, still moving).

## Decision

Copy a **minimal slice** into `wallhub_core/src/colors/vendored/` at the pinned commit
`6911b80` and adapt it: `color`, `quant`, `scoring` (subset), `theme_mode`, and the `RgbColor` /
`ColorCluster` types. Adaptations: replace the `palette` crate by in-file OKLab conversions,
remove `rayon`, quantise a 5-bit weighted histogram instead of every pixel, fix the WCAG sRGB
threshold to 0.04045, rename the error type, keep the fixed seed. Each file carries the header
`Adapted from huegen@6911b80, MIT, (c) 2026 Bruno0416`; the licence text is in `THIRD_PARTY.md`.
Do not take `media`, ffmpeg, Wallpaper Engine, palette/scheme/theme generation, exporters or the
CLI. WallHub-specific classification, Wallhaven colour mapping and palette distance are written
fresh on top. No git dependency.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Git dependency on Huegen | Private repository: CI and cargokit builds need deploy keys; pulls ffmpeg and Wallpaper Engine code; no feature flags to take only extraction; API in flux between 0.6 and 1.0 |
| Publish a small shared crate (crates.io or private registry) | Makes code public or reintroduces private-registry access; premature without a second consumer; may be done later by extracting a `color-core` crate in Huegen |
| Vendor from the v1 feature branch | Release candidate still moving; the same modules exist at the stable `origin/main` commit |
| Reimplement from scratch | Re-derives and re-tests maths that exists; vendoring keeps its tests and provenance |
| Use `kmeans_colors`/`palette` crates directly | Huegen itself does not use `kmeans_colors` for quantisation; `palette` is only needed for conversions that are 40 lines |

## Consequences

- Positive: no private-repo access in CI, small dependency footprint (only `image`), deterministic
  and testable colour code, clear provenance.
- Negative / costs: code divergence from Huegen over time; fixes in one repository are not
  automatic in the other. Mitigation: provenance header with the commit, and the option to extract a
  shared crate later.
- Follow-ups: calibrate classification thresholds with a labelled sample before shipping tags
  (FR-COLOR-010..015, v0.3.0); add `THIRD_PARTY.md` in v0.1.0 with the vendored licence; benchmark the
  pipeline on a mid-range arm64 device against the 20 ms target ([performance](../performance.md)).
