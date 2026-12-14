# Contributing

WallHub is free software under GPL-3.0-only. Issues and pull requests are welcome; most work is
done by the owner and by coding agents working on the owner's behalf, so read the rules below first.

## Before you start

1. Read [`AGENTS.md`](AGENTS.md) — it applies to humans too — and the routing table in
   [`.agents/README.md`](.agents/README.md) to find the rules for your task.
2. Check [`docs/project/status.md`](docs/project/status.md),
   [`docs/project/next-session.md`](docs/project/next-session.md) and the target version in
   [`docs/roadmap/`](docs/roadmap/overview.md).
3. Make sure the task meets the [definition of ready](.agents/checklists/definition-of-ready.md).

## Setup

The app is native Android (Kotlin, Jetpack Compose) over a Rust engine. Toolchains, one-time
setup, build, test and emulator commands are in
[`docs/engineering/build-and-test.md`](docs/engineering/build-and-test.md); CI-pinned versions are in
[`docs/engineering/development-environment.md`](docs/engineering/development-environment.md).
In short: JDK 21, Android SDK 37 and NDK 28.2.13676358, Rust 1.95.0 with the two Android targets,
Python 3.11+, `sdk.dir` in `android/local.properties`, and the library submodules
(`git clone --recurse-submodules`, or `git submodule update --init --recursive`;
[library integration](docs/architecture/library-integration.md)).

## Flow

```text
branch from candidate → commits (Conventional Commits) → local preflight (quick daily, full before
the push) → draft PR into candidate → ready after a READY full preflight → Candidate run
(Candidate gate green) → squash merge → automatic promotion to main → Main run (release) only if a
new version was prepared
```

- Branches are short-lived and named `<type>/<kebab-summary>` (for example `feat/wallhaven-search`).
- Commits follow Conventional Commits (`feat(search): ...`, `fix(downloads): ...`).
- Never push to `main` directly; never force-push `main` or `candidate`; never move tags.

Development is local-first: GitHub Actions confirms validated work and is never used to find out
whether something builds. Policy:
[`.agents/rules/ci-cd.md`](.agents/rules/ci-cd.md#local-first-development-and-release-policy);
procedure and acceptance criteria: [`docs/release/local-validation.md`](docs/release/local-validation.md).

Details: [`docs/release/branching.md`](docs/release/branching.md),
[`.agents/rules/git.md`](.agents/rules/git.md).

## Local checks

```bash
scripts/ci/preflight.sh               # quick: daily, after relevant changes
scripts/ci/preflight.sh full          # full: mandatory before pushing a candidate (result READY)
scripts/ci/run_infra_checks.sh        # docs, agents, workflows, scripts, secrets, architecture, tests
scripts/ci/run_checks.sh rust         # fmt, clippy, tests
scripts/ci/run_checks.sh kotlin       # submodule pins, unit tests of :app and the two libraries
scripts/ci/run_checks.sh libraries    # submodule pins, icon generator check from the submodule
scripts/ci/run_checks.sh android-lint # Android lint (release configuration)
```

See [`docs/engineering/quality-gates.md`](docs/engineering/quality-gates.md) and
[`docs/engineering/build-and-test.md`](docs/engineering/build-and-test.md).

## Where the rules live

| Topic | Rules |
|---|---|
| Everything | [`AGENTS.md`](AGENTS.md) (non-negotiable), [`.agents/rules/general.md`](.agents/rules/general.md), [`.agents/rules/git.md`](.agents/rules/git.md) |
| Architecture, layers, boundaries | [`.agents/rules/architecture.md`](.agents/rules/architecture.md) |
| Rust | [`.agents/rules/rust.md`](.agents/rules/rust.md) |
| Kotlin and Compose UI | [`.agents/rules/android.md`](.agents/rules/android.md) |
| Kotlin to Rust bridge | [`.agents/rules/jni-bridge.md`](.agents/rules/jni-bridge.md) |
| Design system | [`.agents/rules/design-system.md`](.agents/rules/design-system.md) |
| Providers | [`.agents/rules/providers.md`](.agents/rules/providers.md) |
| Tests, security, CI, docs | [`testing`](.agents/rules/testing.md), [`security`](.agents/rules/security.md), [`ci-cd`](.agents/rules/ci-cd.md), [`documentation`](.agents/rules/documentation.md) |
| Architecture decisions | [`docs/architecture/decisions/`](docs/architecture/decisions/), index in [`docs/project/decisions.md`](docs/project/decisions.md) |

## Rules that are easy to miss

- One active provider per exploration context; never add federated search.
- Business logic in Rust; Kotlin never talks to provider APIs or SQLite.
- Never commit secrets; never weaken tests or gates to get green.
- English in the repository; reports to the owner in Spanish.
- The product name is never a code identifier ([ADR-0023](docs/architecture/decisions/0023-product-agnostic-naming-and-clean-architecture.md)).
- Kotlin features keep `domain` / `data` / `presentation` apart; composables never call the bridge.
- A change to a bridged Rust type updates the golden fixtures and the Kotlin `core/model` mirror in
  the same commit ([`jni-bridge.md`](.agents/rules/jni-bridge.md)).
- No dependency on other projects of the owner without an ADR.

## Reporting security issues

See [`SECURITY.md`](SECURITY.md). Do not open issues containing secrets.

## Intellectual property

WallHub is licensed under GPL-3.0-only ([`LICENSE`](LICENSE)). By contributing you agree that
your contribution is licensed under the same terms. Do not add third-party code or assets without recording their licence in
[`docs/engineering/dependencies.md`](docs/engineering/dependencies.md).
