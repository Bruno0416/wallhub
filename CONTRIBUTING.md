# Contributing

WallHub is a private repository. Contributions come from the owner and from coding agents
working on the owner's behalf. Access is by invitation only.

## Before you start

1. Read [`AGENTS.md`](AGENTS.md) — it applies to humans too.
2. Check [`docs/project/status.md`](docs/project/status.md) and the target version in
   [`docs/roadmap/`](docs/roadmap/overview.md).
3. Make sure the task meets the [definition of ready](.agents/checklists/definition-of-ready.md).

## Flow

```text
branch from candidate → commits (Conventional Commits) → PR into candidate
→ Candidate gate green → squash merge → automatic promotion to main → release only if a new
version was prepared
```

Details: [`docs/release/branching.md`](docs/release/branching.md),
[`.agents/rules/git.md`](.agents/rules/git.md).

## Local checks

```bash
scripts/ci/run_infra_checks.sh        # docs, agents, workflows, scripts, secrets, architecture, tests
scripts/ci/run_checks.sh rust         # fmt, clippy, tests, FRB codegen drift
scripts/ci/run_checks.sh flutter      # generators, format, l10n, analyze, tests
```

See [`docs/engineering/quality-gates.md`](docs/engineering/quality-gates.md).

## Rules that are easy to miss

- One active provider per exploration context; never add federated search.
- Business logic in Rust; Dart never talks to provider APIs or SQLite.
- Never commit secrets; never weaken tests or gates to get green.
- English in the repository; reports to the owner in Spanish.
- The product name is never a code identifier ([ADR-0023](docs/architecture/decisions/0023-product-agnostic-naming-and-clean-architecture.md)).
- Flutter features keep `domain` / `data` / `presentation` apart; widgets never call the bridge.
- No dependency on other projects of the owner without an ADR.

## Reporting security issues

See [`SECURITY.md`](SECURITY.md). Do not open issues containing secrets.

## Intellectual property

Everything contributed becomes part of a proprietary codebase owned by the repository owner.
Do not add third-party code or assets without recording their licence in
[`docs/engineering/dependencies.md`](docs/engineering/dependencies.md).
