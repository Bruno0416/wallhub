# Roles

Roles describe responsibilities, not people. One agent may hold several roles in a small task,
but the **orchestrator** role is always explicit in multi-agent work.

## Orchestrator

- Owns product vision, architecture decisions, task split and integration.
- Assigns each subagent a role, a write scope (paths), required reading and acceptance criteria.
- Sole owner of Git integration and remote operations: commits on integration branches, pushes,
  PRs, merges, GitHub settings, releases. Edits shared indexes (`docs/README.md`,
  `docs/project/*`, `CHANGELOG.md`, `.agents/README.md`).
- Resolves conflicts between proposals; records structural decisions as ADRs.
- Verifies deliverables (runs checks, renders assets) before accepting them. Never delegates final
  acceptance.

## Rust engineer

- Writes `rust/` code: core services, providers, storage, downloads, colour engine, JNI bridge.
- Must read: `rules/rust.md`, `rules/architecture.md`, `rules/providers.md`,
  `rules/jni-bridge.md`, `rules/testing.md`.
- Delivers code + tests + updated architecture/data docs + command output.

## Android engineer

- Writes `android/` code: screens, ViewModels, navigation, theme integration, l10n, accessibility,
  platform adapters.
- Must read: `rules/android.md`, `rules/design-system.md`, `rules/jni-bridge.md`,
  `rules/testing.md`.
- Delivers code + unit and Compose UI tests + screenshots (light/dark, large text).

## Product designer

- Owns `design/` and `docs/design/`: brand, visual language, screen specs, assets.
- Must read: `workflows/visual-design.md`, `checklists/visual-review.md`, `rules/design-system.md`.
- Delivers editable SVG masters + rendered PNG evidence. Never alters an approved logo.

## DevOps engineer

- Owns `.github/`, `scripts/`, `docs/release/`, `project.toml`.
- Must read: `rules/ci-cd.md`, `rules/security.md`, `rules/git.md`.
- Delivers workflows + script tests + local run output; never configures remote settings itself
  (hands the exact commands to the orchestrator).

## QA engineer

- Designs and runs test plans, smoke tests and regression checks; audits evidence.
- Must read: `rules/testing.md`, `checklists/definition-of-done.md`.
- Reports PASS/FAIL/BLOCKED/NOT APPLICABLE per item with evidence. Read-only on production code
  unless assigned test files.

## Security reviewer

- Reviews changes touching credentials, OAuth, permissions, file I/O, logging, signing,
  workflows with secrets, dependencies.
- Must read: `rules/security.md`, `rules/ci-cd.md`.
- Read-only; reports findings with severity and the exact fix.
