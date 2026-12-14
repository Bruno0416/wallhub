# Session 01: Foundation

This document defines the scope, deliverables and exit criteria of the foundation session: everything that must exist before the first line of application code is written, so that v0.1.0 can be built by agents with clear rules, decisions, requirements and a working CI/release skeleton. The session produces no Flutter or Rust application code and no release.

## Objectives

1. Establish governance for humans and agents (already merged: [PR #1](https://github.com/Bruno0416/wallhub/pull/1), `AGENTS.md`, `.agents/`).
2. Record product definition: vision, scope, requirements, stories, flows, glossary, traceability ([docs/product](../product/vision.md)).
3. Record the roadmap and risk register ([overview](overview.md), [risks](risks.md)).
4. Complete provider research with sources and dates and decide provider order ([provider overview](../providers/overview.md)).
5. Record architecture decisions (ADR-0003 and ADR-0007 to ADR-0020) and the architecture, data, design and engineering documents they imply.
6. Provide a CI/CD and release skeleton that works in **bootstrap mode** (no app): validation of docs and agent files, branch promotion, release workflow that reports "no release" until app mode ([release process](../release/release-process.md)).

## Included

| Area | Deliverable | Owner (session) |
|---|---|---|
| Governance | `AGENTS.md`, `.agents/**`, ADR-0001, ADR-0019 | orchestrator |
| Product | `docs/product/*` | product engineering and documentation |
| Roadmap | `docs/roadmap/*` | product engineering and documentation |
| Providers | `docs/providers/*`, ADR-0003 | product engineering and documentation |
| Architecture | `docs/architecture/*`, ADRs 0002, 0004, 0007-0009, 0014, 0016-0018 | Rust/architecture |
| Design and UI | `docs/design/*`, ADRs 0005, 0006, 0015 (Flutter era, superseded by [ADR-0026](../architecture/decisions/0026-native-android-frontend.md)) | Flutter/design (historical) |
| CI/CD and release | `.github/workflows/*`, `scripts/*`, `docs/release/*`, ADRs 0010-0013, 0020 | DevOps |
| Status and handoff | `docs/project/*`, `docs/README.md` | orchestrator |

## Excluded

- Any application project (planned then as Flutter `app/`, since replaced by the native `android/` app), Rust workspace (`rust/`) or generated code: created in [v0.1.0 M0/M1](v0.1.0.md).
- Provider implementations and live API calls (research used anonymous public documentation only).
- Creation of the GitHub App, signing keystore and release environments (owner actions, see below).

## Owner actions required (not doable by agents)

| Action | Needed for | Gate |
|---|---|---|
| Create GitHub App `wallhub-automation`, install on `wallhub`, add `WALLHUB_APP_CLIENT_ID`/`WALLHUB_APP_PRIVATE_KEY` to environment `automation` | Automatic promotion and release preparation | Promotion jobs report BLOCKED until done |
| Create Android signing keystore and configure environment `release-signing` secrets and `ANDROID_SIGNING_CERT_SHA256` | Signed APK in v0.1.0 | Release reports BLOCKED until done |
| Confirm `applicationId` (proposal `io.github.bruno0416.wallhub`; irreversible after first release) | M0 | [Risk R-12](risks.md) |
| Answer open questions flagged in [open questions](../project/open-questions.md) | Various | See risks |

## Exit criteria

- [ ] All documents listed above exist, are linked from [docs/README.md](../README.md), links resolve and `check_docs` passes.
- [ ] Requirements have ids and are traced to stories, versions and tests ([traceability](../product/traceability.md)).
- [ ] Every provider in v0.1.0-v0.5.0 has a document with verified facts, uncertainties, sources and dates.
- [ ] ADR-0003 and the other planned ADRs are Accepted; no contradiction with `AGENTS.md`.
- [ ] CI runs in bootstrap mode and is green on the foundation PR; promotion and release report PASS/BLOCKED honestly.
- [ ] [Status](../project/status.md) and [next session](../project/next-session.md) describe the real state, with v0.1.0 M0 as the next task.
- [ ] Foundation PR merged into `candidate` by squash; nothing pushed to `main` manually.

## Handoff to v0.1.0

The next session starts at [M0 of v0.1.0](v0.1.0.md#m0-app-skeleton-and-ci-app-mode): switch `project.toml` to app mode only in the same change that creates `app/` and `rust/`, as the validator requires.

## Related

[Roadmap overview](overview.md) - [Session handoff workflow](../../.agents/workflows/session-handoff.md)
