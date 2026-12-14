# Roadmap dependencies

This document lists what each roadmap version depends on, inside the repository (earlier versions, phases, documents) and outside it (toolchains, owner actions, third-party services), so that blockers are visible before a phase starts. Pinned toolchain versions are decided in ADR-0016 and the other architecture ADRs; this file only states the dependency relationships.

## Internal dependency graph

```mermaid
flowchart TD
  F[Foundation merged] --> M0
  subgraph v0.1.0
    M0 --> M1 --> M2 --> M3 --> M4
    M4 --> M5 --> M6 --> M7 --> M9
    M4 --> M8 --> M9
  end
  M9 --> V2[v0.2.0]
  V2 --> V3[v0.3.0]
  V3 --> V4[v0.4.0 conditional]
  V3 --> V5[v0.5.0 conditional]
```

(M2 also depends on M0; M7 also on M1; exact edges in [v0.1.0](v0.1.0.md).)

## Per version

| Version | Needs from the repository | Needs from outside |
|---|---|---|
| Foundation | Governance merged | Nothing blocking; owner actions queued ([session 01](session-01-foundation.md)) |
| v0.1.0 | Foundation docs, ADRs, CI skeleton | JDK 21, Rust 1.95.0, NDK 28.2.13676358, Android SDK 37 with the Gradle version catalog (`android/gradle/libs.versions.toml`), Wallhaven API reachable, owner: `applicationId`, signing keystore, GitHub App, reference device |
| v0.2.0 | v0.1.0 published; capability model proven by the fixture provider | Alpha Coders API 4.0 and owner's personal key; terms read ([R-02](risks.md)) |
| v0.3.0 | v0.2.0 published; colour engine with extraction (v0.2.0) | NASA SVS API after 2026-12-16 ([R-01](risks.md)); CalyxOS repository `sources.yml` and Wikimedia/Ubuntu image hosts; licence review |
| v0.4.0 | v0.3.0 published; no-paging model | Terms clarification for Wallpapers.com ([R-03](risks.md)) |
| v0.5.0 | v0.3.0 published; per-item rights UI | DeviantArt developer registration; permission ([R-04](risks.md)); OAuth ADR |

## Feature dependencies

| Feature | Requires |
|---|---|
| Provider switching state (FR-PROVIDER-008) | Per-provider state keyed by provider id; pagination generations ([pagination](../architecture/pagination.md)) |
| Colour search on Wallhaven | Colour slice (M1), `colors[]` field in search items |
| Fit my screen filter | Fit maths (M1), device metrics (M5), provider `atleast`/`ratios` for native part |
| Download | Rust download service (M6), Android storage destination decision ([downloads](../architecture/downloads.md)) |
| Navigation restore across process death | Persisted snapshots (schema addition in v0.2.0) |
| Classifications | Dominant-colour extraction (v0.2.0) and calibration set (v0.3.0) |
| Per-item attribution | Provider-supplied licence fields; CalyxOS index with licence per item |
| OAuth provider | Token storage ADR, redirect handling, secure storage |

## Documentation dependencies

Each version updates [requirements](../product/requirements.md), [traceability](../product/traceability.md), [status](../project/status.md), the affected provider documents and CHANGELOG in the same PR as the code.

## Related

[Roadmap overview](overview.md) - [Risks](risks.md)
