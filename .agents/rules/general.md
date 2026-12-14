# General rules

## Working method

- Understand before changing: read the relevant docs and code, check `git status`, and confirm the
  branch. Reproduce a bug before fixing it.
- Stay inside the requested scope. Out-of-scope findings go to
  `docs/project/open-questions.md` or a GitHub issue, not into the current change.
- Prefer the smallest change that fully solves the problem. Delete code rather than adding
  options. Add an abstraction only when it has at least two real consumers or an ADR requires it.
- Never modify other repositories of the owner (Prism, Huegen, Morph Expressive…). Read them only.
- Do not install tools globally when a project-local or temporary alternative exists
  (e.g. download a pinned binary to a temp directory). Toolchain experiments run in a disposable
  directory outside the repository tree.

## Protecting existing work

- Never run `git reset --hard`, `git clean -fd`, `git checkout -- .`, `git stash drop`, branch
  deletion or force-push on work you did not create in this session.
- Before overwriting a file, read it. Before deleting a file, confirm nothing references it
  (`git grep`).
- If the working tree has unexpected changes, stop and report them.

## Team coordination and file ownership

- The orchestrator assigns each subagent an explicit **write scope** (list of paths). A subagent
  writes only inside its scope; everything else is read-only for it.
- Two agents never edit the same file concurrently. Shared index files (`docs/README.md`,
  `CHANGELOG.md`, `docs/project/*.md`, `.agents/README.md`) are edited only by the orchestrator.
- Subagents never push, merge, tag, publish releases or change remote settings.
- Cross-review is read-only: reviewers report findings; authors (or the orchestrator) fix them.

## Naming

| Thing | Convention | Example |
|---|---|---|
| Kotlin files | `UpperCamelCase.kt` (by main type) | `ExploreViewModel.kt` |
| Kotlin types / members | `UpperCamelCase` / `lowerCamelCase` | `ExploreUiState`, `loadNextPage()` |
| Rust crates / modules | `snake_case` | `engine`, `pagination` |
| Rust types / fns | `UpperCamelCase` / `snake_case` | `ProviderId`, `next_page()` |
| SQL tables / columns | `snake_case`, plural tables | `folder_items.wallpaper_id` |
| Provider ids | lowercase kebab, stable forever | `wallhaven`, `alpha-coders` |
| Requirement ids | `FR-<AREA>-NNN`, `NFR-<AREA>-NNN` | `FR-SEARCH-004` |
| ADRs | `NNNN-kebab-title.md` | `0003-single-active-provider.md` |
| Branches | `<type>/<kebab-summary>` | `feat/wallhaven-search` |

Names state responsibility and never contain the product name (ADR-0023): `AppTheme`, not
`WallhubTheme`; `AppColors`, not `WallhubColors`; crate `engine`, not `wallhub_core`.
Visible identity comes from `BuildConfig.PRODUCT_NAME` / `@string/app_name` / `project.toml`
`[product] name`.

## Errors and logging (cross-cutting)

- Every failure path is explicit: typed error, user-facing state, and a log entry.
  `catch (_) {}`, `.unwrap()` on fallible runtime input, and `let _ = fallible()` are forbidden
  unless a comment proves the failure is impossible or irrelevant.
- Logs are structured (key/value), leveled, and **redacted**: never log API keys, tokens,
  `Authorization`/`X-API-Key` headers, full URLs with credentials, file system paths containing
  user names, or personal library content in release builds.

## Dependencies and licences

- A new dependency needs: a concrete need that the standard library or an existing dependency
  cannot meet reasonably; active maintenance (release or commit in the last 12 months, or a
  documented reason); a licence compatible with a private, closed-source Android app (MIT,
  Apache-2.0, BSD, ISC, Zlib, Unicode-3.0, CDLA-Permissive-2.0 (data such as root certificates),
  MPL-2.0 file-level OK; GPL/AGPL/LGPL-static not allowed without an ADR); reasonable size for
  an APK.
- Record it in `docs/engineering/dependencies.md` (name, version, licence, purpose).
- Pin via lockfiles (`Cargo.lock`, the Gradle version catalog `android/gradle/libs.versions.toml`), committed.

## Evidence and completion

- A task is complete only with evidence: commands run and their real results, CI run links,
  rendered screenshots for visual work. See `.agents/checklists/definition-of-done.md`.
- Use PASS / FAIL / BLOCKED / NOT APPLICABLE. Never report PASS for something that did not run.
- If blocked by an external dependency, finish every independent part, then state precisely what
  is missing, why, and what it blocks.

## Error recovery

- When a command or CI job fails: read the full error, find the root cause, fix it, re-run, and
  record what happened in the PR description. Do not retry blindly; do not delete the failing check.
- If you broke something you cannot fix, stop and report with the exact state (`git status`,
  last commands, logs).

## Breaking changes

- A breaking change to a bridge contract, the SQLite schema, a provider id, a persisted
  preference or a public script interface needs: a migration path, a `!` Conventional Commit
  (`feat!:`) or `BREAKING CHANGE:` footer, and an ADR if it reverses a previous decision.

## Communication

- Repository content in English. Reports and questions to the owner in Spanish, concise and
  verifiable (paths, commands, links).
