# AGENTS.md — WallHub

Portable entry point for every coding agent (Claude Code, Codex, others) and for humans.
Read this file completely before doing anything in this repository.

## 1. What this project is

WallHub is a private Android app to discover, search, organize and download wallpapers from
several independent providers (Wallhaven first). Native Android UI in Kotlin, Jetpack Compose and
Material 3 Expressive (`android/`); business logic in a local Rust core reached through a JNI
bridge with JSON envelopes ([ADR-0024](docs/architecture/decisions/0024-kotlin-rust-jni-bridge.md),
[ADR-0026](docs/architecture/decisions/0026-native-android-frontend.md)); SQLite is the source of
truth for local personal data.
There is no WallHub backend, no WallHub account, no cloud sync.

Current stage and next steps: [`docs/project/status.md`](docs/project/status.md) and
[`docs/project/next-session.md`](docs/project/next-session.md).

## 2. Instruction hierarchy

When instructions conflict, the higher item wins:

1. Explicit instructions from the owner in the current session.
2. Accepted ADRs in [`docs/architecture/decisions/`](docs/architecture/decisions/).
3. This file (`AGENTS.md`) — the non-negotiable rules in section 4.
4. Topic rules in [`.agents/rules/`](.agents/rules/).
5. Procedures in [`.agents/workflows/`](.agents/workflows/) and checklists in
   [`.agents/checklists/`](.agents/checklists/).
6. Everything else in `docs/`.

A lower level never silently overrides a higher one. If you find a contradiction, stop, report it,
and fix the lower-level document in the same change (or open a question in
[`docs/project/open-questions.md`](docs/project/open-questions.md)).

`.agents/` is canonical. Tool-specific files (`CLAUDE.md`, `.claude/`) only point here; they must
never restate or fork rules.

## 3. Session start protocol (mandatory)

1. Read this file, then [`.agents/README.md`](.agents/README.md) to find the rules relevant to your task.
2. Read [`docs/project/status.md`](docs/project/status.md).
3. Inspect Git: `git status`, `git branch --show-current`, `git log --oneline -10`,
   `git fetch origin` and compare with `origin/candidate`.
4. Never discard, reset, stash-drop or overwrite uncommitted work you did not create. Ask.
5. Identify which rules files apply (see the routing table in `.agents/README.md`) and read them.

## 4. Non-negotiable rules

### Product invariants (permanent)

- **One remote provider per exploration context.** No federated/global search, no "All providers"
  option, no mixing results of different providers in one remote feed, no shared cross-provider
  ranking. ([ADR-0003](docs/architecture/decisions/0003-single-active-provider.md))
- Filters, chips, sorts and options come from the active provider's **declared capabilities**.
  Never show a control the provider cannot honour; never present a local filter as if it queried the
  whole remote catalogue.
- Pagination state is independent per provider **and** per query.
- Favorites, folders and downloads form one shared **local library**; every item always shows its
  provider of origin.
- No WallHub account, no own backend, no cloud sync, no social features, no uploads, no automatic
  wallpaper setting, no WallpaperManager, no live wallpapers, no persistent Android services, no image
  editor, no AI image generation, no ads/subscriptions, no HTML scraping, no private-API reverse
  engineering, no bulk catalogue downloads. See [`docs/product/scope.md`](docs/product/scope.md).

### Architecture invariants

- Business logic, HTTP, provider normalization, pagination, caching, persistence, downloads and
  colour processing live in **Rust**. The Kotlin app renders, navigates, holds presentation state and
  handles minimal platform integration (MediaStore, Keystore, locale, connectivity).
- Only the Rust core opens SQLite. No SQLite access from Kotlin.
- No per-provider HTTP clients in Kotlin. Kotlin never parses provider JSON.
- Contracts are defined once, in Rust, and mirrored in Kotlin `core/model` with golden fixtures
  that fail on drift. Never hand-write a second Kotlin model of a bridge type.
- Generic UI components never contain provider-specific code.
- No API keys, tokens or secrets in source, Git history, logs, SQLite or artifacts. User
  credentials go to Android Keystore-backed secure storage only.
- No expensive work (decoding, hashing, colour extraction, JSON parsing) on the main thread.

- **Product-agnostic naming.** The product name is never a technical identifier: no file,
  directory, class, function, provider, constant, crate, module, package or generated symbol is
  prefixed or suffixed with it. The commercial identity lives only in `project.toml`
  `[product] name` (mirrored by `BuildConfig.PRODUCT_NAME` and `@string/app_name`), brand assets, docs and distribution metadata.
  Stable technical ids (applicationId, keystore, secure-storage keys) never follow the product name.
  ([ADR-0023](docs/architecture/decisions/0023-product-agnostic-naming-and-clean-architecture.md))
- **Clean Architecture, feature-first.** Every Kotlin feature
  (`android/app/src/main/java/io/github/bruno0416/app/features/<f>/`) separates `domain`
  (contracts, pure rules), `data` (engine/platform adapters) and `presentation` (screens, widgets,
  ViewModels). Composables never call the bridge, platform APIs or business rules; no cycles between
  features; dependencies are wired only in the composition root (`app/bootstrap`).
  The Rust engine is layered `domain` ← `application` ← `data`/`infrastructure`. Files stay cohesive:
  a new capability is a new composable/ViewModel/module, not a longer screen or service.
- **External project independence.** No dependency, submodule, copied code or local path to another
  project of the owner (Huegen, Prism, Morph sources…) without an explicit ADR.

### Engineering invariants

- Never disable, skip or weaken a test, lint or CI gate to get green. Fix the cause or report.
- Never present placeholders, mocks or stubs as finished functionality.
- **Local-first.** Validate locally before any remote run: `scripts/ci/preflight.sh` daily,
  `scripts/ci/preflight.sh full` (READY on the exact SHA) before pushing a candidate; no experimental
  pushes to test CI; PRs stay draft until then; a CI failure is reproduced and fixed locally before
  any new push. ([policy](.agents/rules/ci-cd.md#local-first-development-and-release-policy))
- Never swallow errors silently. Errors are typed, logged (redacted) and surfaced.
- Never claim something works without evidence (command + output, CI run URL, screenshot).
  Use the statuses **PASS / FAIL / BLOCKED / NOT APPLICABLE** honestly.
- Keep it simple and proportional: no speculative abstractions without a real consumer.
- Conventional Commits. Work on a short-lived branch; integrate into `candidate` through a PR.
  Never push to `main` directly; never force-push `main` or `candidate`; never move tags.
- Code, identifiers, commit messages and repository documentation: **English**.
  Reports to the owner: **Spanish**.

## 5. Where things are

| Need | Location |
|---|---|
| Rules by topic, routing table | [`.agents/README.md`](.agents/README.md) |
| Product, architecture, data, providers, design, engineering, release docs | [`docs/README.md`](docs/README.md) |
| Architecture decisions | [`docs/architecture/decisions/`](docs/architecture/decisions/) |
| Roadmap and version scopes | [`docs/roadmap/overview.md`](docs/roadmap/overview.md) |
| CI/CD, branching, versioning, signing | [`docs/release/`](docs/release/) |
| Brand and design assets | [`design/`](design/) |
| Automation scripts and tests | [`scripts/`](scripts/) |

## 6. Definition of done (summary)

A task is done only when the checklist in
[`.agents/checklists/definition-of-done.md`](.agents/checklists/definition-of-done.md) is satisfied:
code + tests + docs updated, local checks run with recorded output, CI green on the PR, and the
status/handoff documents reflect reality.
