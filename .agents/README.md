# .agents — canonical agent instructions

`AGENTS.md` (repository root) is the entry point and holds the non-negotiable rules.
This directory holds the detailed, topic-scoped rules, procedures, roles and checklists.

Loading model:

- `AGENTS.md` is read by most agents automatically. `CLAUDE.md` imports `AGENTS.md` and this file
  with Claude Code `@` imports.
- Files in `.agents/` are **not** loaded automatically by any tool. Agents must open the files
  listed in the routing table below for their task. `scripts/validation/check_agents.py` verifies
  that every file here is reachable from this index and that all links resolve.

## Routing table

| You are about to… | Read |
|---|---|
| Do anything | [rules/general.md](rules/general.md), [rules/git.md](rules/git.md) |
| Start or finish a task (feature or bug fix) | [workflows/feature-development.md](workflows/feature-development.md), [checklists/definition-of-ready.md](checklists/definition-of-ready.md), [checklists/definition-of-done.md](checklists/definition-of-done.md) |
| Open or review a pull request | [workflows/code-review.md](workflows/code-review.md), [checklists/pull-request.md](checklists/pull-request.md) |
| Change architecture or a structural decision | [workflows/architecture-change.md](workflows/architecture-change.md) |
| Touch module boundaries, add a module/crate/feature folder | [rules/architecture.md](rules/architecture.md) |
| Write Rust | [rules/rust.md](rules/rust.md), [rules/testing.md](rules/testing.md) |
| Change the Kotlin↔Rust API | [rules/jni-bridge.md](rules/jni-bridge.md), [rules/testing.md](rules/testing.md) |
| Write Kotlin/Compose UI | [rules/android.md](rules/android.md), [rules/design-system.md](rules/design-system.md), [rules/testing.md](rules/testing.md) |
| Touch SQLite schema or queries | [rules/rust.md](rules/rust.md) §SQLite, [workflows/database-migration.md](workflows/database-migration.md) |
| Add or change a provider, pagination, filters | [rules/providers.md](rules/providers.md), [workflows/provider-integration.md](workflows/provider-integration.md), [checklists/provider-compliance.md](checklists/provider-compliance.md) |
| Networking, cache, downloads, colour engine | [rules/rust.md](rules/rust.md) §Networking/§Downloads/§Colour |
| Handle credentials, logs, permissions, dependencies | [rules/security.md](rules/security.md) |
| Before pushing a candidate, handle a CI failure, edit workflows, scripts, versioning, releases | [rules/ci-cd.md](rules/ci-cd.md) (local-first policy), [workflows/release.md](workflows/release.md) |
| Write or move documentation | [rules/documentation.md](rules/documentation.md) |
| Produce visual/brand assets | [workflows/visual-design.md](workflows/visual-design.md), [checklists/visual-review.md](checklists/visual-review.md) |
| End a session | [workflows/session-handoff.md](workflows/session-handoff.md) |

## Inventory

### Rules (`rules/`)

| File | Covers |
|---|---|
| [general.md](rules/general.md) | Working method, scope control, evidence, error recovery, naming, dependency policy, licence review, communication |
| [architecture.md](rules/architecture.md) | Layers, dependency direction, module boundaries, anti-patterns |
| [rust.md](rules/rust.md) | Rust style, errors, logging, concurrency, SQLite, networking, cache, downloads, colour engine |
| [jni-bridge.md](rules/jni-bridge.md) | JNI bridge contracts, golden fixtures, cancellation by request id, event queue |
| [android.md](rules/android.md) | Kotlin/Compose structure, state, navigation, performance, accessibility, localization, tests |
| [design-system.md](rules/design-system.md) | Material 3 Expressive, tokens, Fluent icons, motion library, visual validation |
| [providers.md](rules/providers.md) | Provider contract, capabilities, pagination, compliance, single-provider rule |
| [testing.md](rules/testing.md) | Required tests, determinism, fixtures, evidence |
| [security.md](rules/security.md) | Secrets, credentials, redaction, permissions, supply chain |
| [git.md](rules/git.md) | Branches, commits, PRs, review, merge policy |
| [ci-cd.md](rules/ci-cd.md) | Local-first development and release policy, CI failure recovery, workflow rules, gates, release automation, signing |
| [documentation.md](rules/documentation.md) | Doc placement, ADRs, Mermaid, updating docs with code |

### Procedures (`workflows/`)

[feature-development.md](workflows/feature-development.md) (features and bug fixes) ·
[code-review.md](workflows/code-review.md) ·
[architecture-change.md](workflows/architecture-change.md) ·
[provider-integration.md](workflows/provider-integration.md) ·
[database-migration.md](workflows/database-migration.md) ·
[release.md](workflows/release.md) (preparation and recovery) ·
[visual-design.md](workflows/visual-design.md) ·
[session-handoff.md](workflows/session-handoff.md)

### Roles and checklists

[roles/roles.md](roles/roles.md) — orchestrator, Rust engineer, Android engineer, product designer,
DevOps engineer, QA engineer, security reviewer.

Checklists: [definition-of-ready.md](checklists/definition-of-ready.md) ·
[definition-of-done.md](checklists/definition-of-done.md) ·
[pull-request.md](checklists/pull-request.md) · [release.md](checklists/release.md) ·
[provider-compliance.md](checklists/provider-compliance.md) ·
[visual-review.md](checklists/visual-review.md)

### Consolidation note

The original governance outline listed separate files for SQLite, networking, downloads, colour
engine, pagination, accessibility, localization, bug fixes, release recovery and each role. They
were merged into the files above (each has a matching section heading) to avoid fragmentation.
The coverage is unchanged.
