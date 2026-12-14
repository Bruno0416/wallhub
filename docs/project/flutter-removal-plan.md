# Flutter removal plan

> Status: executed on 2026-12-11 after the parity QA (E2E E01–E20, visual and performance reports in `build/qa/`). `resolve_mode.migrate_flutter_paths` stays until the migration reaches `main`.

Exact steps to delete the Flutter app once native parity is verified
([parity-matrix.md](parity-matrix.md), [session-04-native-migration.md](session-04-native-migration.md)). The
tooling already works without Flutter: `project.toml` `[paths] app = "android"`, the version lives in
`project.toml [android]`, `scripts/ci/*`, the workflows and `check_architecture.py` target `android/`. Deleting the
paths below is therefore a single mechanical step. Nothing in this plan has been executed yet.

## 1. Paths to delete

| Path | What it is | Notes |
|---|---|---|
| `app/` (289 tracked files) | Flutter app, `pubspec.yaml`/`pubspec.lock`, `app/android` host, `app/rust_builder` (cargokit), assets, l10n ARB, tests | `git rm -r app` |
| `rust/crates/engine_bridge/` (12 files) | FRB bridge crate | `git rm -r rust/crates/engine_bridge` |
| `scripts/ci/frb_version.py` | reads the FRB version from `Cargo.lock` | only used by the removed FRB drift check |
| `scripts/dev/gen_frb_mirrors.py` | FRB mirror generator | |
| `scripts/dev/gen_dart_tokens.py` + `scripts/tests/test_gen_dart_tokens.py` | DTCG tokens to Dart | The token JSON source `design/system/tokens/wallhub.tokens.json` stays (brand source); native tokens are `AppColors` in Kotlin. Decide with the design owner whether a Kotlin token generator replaces it. |
| `scripts/dev/merge_arb.py` | ARB merge for Flutter l10n | native strings are `res/values*/strings_<feature>.xml` |

Edits that must accompany the deletion (they are not file deletions):

| File | Edit |
|---|---|
| `rust/Cargo.toml` | remove `"crates/engine_bridge"` from `members` and `flutter_rust_bridge = "=2.13.0"` from `[workspace.dependencies]`; then run `cargo metadata --format-version 1` (not `--locked`) once in `rust/` so `Cargo.lock` drops the FRB-only packages; review and commit the lock diff |
| `.gitignore` | remove the `# Flutter / Dart` block (`.dart_tool/`, `.flutter-plugins*`, `.packages`, the `app/android/...` lines); keep `build/`, `coverage/` if still wanted |
| `.gitattributes` | remove lines 20-22 (`app/lib/src/rust/**`, the stale `rust/crates/wallhub_bridge/...` entry, `pubspec.lock`); keep `Cargo.lock` |
| `scripts/validation/check_architecture.py` | delete `check_flutter_layers`, `GENERATED_FN_MODULES`, `UI_PACKAGES`, `IMPORT`, `FEATURE_PATH`, `dart_imports`, the `app/...` entries of `NAMING_ROOTS`, the `ALLOWED_FILES`/`ALLOWED_FILE_TOKENS` entries for `app/` and `gen_dart_tokens`, and the call in `main`; `"flutter_rust_bridge"` can leave `RUST_IO_CRATES` |
| `scripts/tests/test_check_architecture.py` | delete the Flutter cases of `NamingTest` (they use `app/lib/...`) and `LayersTest.test_domain_and_presentation_violations` / `test_allowed_imports_and_cycle`; keep `KotlinNamingTest`, `KotlinLayersTest` and `test_rust_domain_io` (drop the FRB line) |
| `scripts/ci/preflight.py` | optional: drop `.dart_tool` from `FORBIDDEN_TRACKED`; `VENDORED` already points at `android/` |
| `scripts/tests/test_provenance.py`, `scripts/tests/helpers.py`, `scripts/tests/test_promotion.py` | cosmetic: fixtures use `app/main.dart` / `toolchain={"flutter": ...}` / a `CI / flutter` check name; they pass either way, rename to `android/...` / `gradle` when convenient |
| `design/` | tools and READMEs that say the tokens feed Dart (`design/system/tokens/README.md` 33 mentions, `typography.md`, `shapes/README.md`, ...): reword when the native token path is final |

## 2. Documents and rules that describe Flutter as the current frontend

Counts are lines matching `flutter|dart|FRB|flutter_rust_bridge|pubspec|morph_expressive|riverpod`
(mentions / total lines). Rewrite or retire in the same change as the deletion.

Entirely Flutter (delete or replace with a native equivalent):

| File | Mentions / lines | Action |
|---|---|---|
| `.agents/rules/flutter.md` | 10 / 65 | replace by a Kotlin/Compose rule file; update routing table in `.agents/README.md` |
| `.agents/rules/flutter-rust-bridge.md` | 11 / 27 | replace by a JNI bridge rule (ADR-0024) |
| `docs/architecture/flutter-application.md` | 34 / 199 | replace with the native application design (`android-platform.md` covers adapters) |
| `docs/architecture/flutter-rust-bridge.md` | 44 / 146 | superseded by `rust-integration.md` |
| `docs/architecture/state-management.md` | 18 / 226 | Riverpod; rewrite for ViewModel/StateFlow |
| `docs/design/morph-usage.md` | 71 / 229 | Morph Expressive widgets; superseded by `docs/design/android-design-system.md` |
| `docs/design/design-system.md` | 12 / 101 | rewrite for Material 3 Expressive |

Mostly or partly Flutter (edit the Flutter passages):

| File | Mentions / lines |
|---|---|
| `AGENTS.md` | 9 / 125 (sections 1 and 4: stack, FRB, "Dart never parses provider JSON", "Flutter renders") |
| `CLAUDE.md`, `.agents/README.md` | 0 / 5 (routing table rows for `flutter.md`, `flutter-rust-bridge.md`) |
| `.agents/rules/architecture.md` | 23 / 99 |
| `.agents/rules/general.md` | 4 / 95 |
| `.agents/rules/design-system.md` | 3 / 34 |
| `.agents/rules/rust.md`, `security.md`, `testing.md`, `ci-cd.md` | 2/95, 3/48, 2/33, 1/115 |
| `.agents/roles/roles.md` | 3 / 56 (Flutter engineer role) |
| `.agents/workflows/feature-development.md`, `code-review.md`, `.agents/checklists/definition-of-done.md` | 2/33, 1/20, 1/15 |
| `README.md` | 2 / 48 |
| `docs/architecture/overview.md`, `module-boundaries.md`, `repository-layout.md`, `dependency-strategy.md`, `pagination.md`, `downloads.md`, `security.md`, `performance.md`, `concurrency.md`, `cache.md`, `error-handling.md`, `rust-core.md`, `provider-system.md`, `color-engine.md`, `system-context.md`, `android-integration.md` | 12/109, 11/116, 12/56, 16/68, 14/339, 8/151, 6/118, 7/46, 3/70, 4/77, 5/61, 6/99, 5/192, 2/216, 4/45, 6/87 |
| `docs/engineering/dependencies.md`, `testing-strategy.md`, `troubleshooting.md`, `coding-standards.md`, `quality-gates.md`, `observability.md` | 14/78, 13/141, 11/81, 5/62, 5/63, 4/64 |
| `docs/design/localization.md`, `accessibility.md`, `responsive-layout.md` | 4/57, 1/70, 1/59 |
| `docs/release/ci-cd.md`, `ci-cost-audit.md`, `github-setup.md`, `release-process.md`, `versioning.md`, `local-validation.md` | 9/251 (mostly updated), 13/194 (historic audit, keep as history), 1/175, 3/85, 3/74, 2/130 |
| `docs/roadmap/v0.1.0.md`, `risks.md`, `session-01-foundation.md`, `dependencies.md` | 13/188, 2/34, 3/58, 1/53 |
| `docs/product/*` (glossary, NFR, requirements, scope, traceability, user-flows/stories, vision) | 1-3 mentions each |
| `docs/project/status.md`, `next-session.md`, `decisions.md`, `open-questions.md`, `audit-session-01.md` | 3/77, 1/34, 6/64, 1/22, 2/67 (audit stays as history) |
| `docs/data/schema.md`, `retention.md`, `docs/providers/*`, `docs/architecture/networking.md`, `local-library.md` | 1 mention each |
| `design/` guidelines (`brand-colors.md`, `typography.md`, `design/system/*/README.md`, `design/android/**`) | see `grep -rnEi 'flutter|dart' design` |

The raw per-file list was produced with
`grep -rIlE -i 'flutter|dart|FRB|flutter_rust_bridge|pubspec|morph_expressive|riverpod' AGENTS.md CLAUDE.md .agents docs README.md design scripts .github project.toml`
(135 files at the time of writing, 26 of them under `scripts/` or `design/tools` and mostly the files above).

## 3. ADRs that become superseded

Add `Superseded by ADR-00NN` in each header and in [decisions.md](decisions.md). A new ADR is needed for the
frontend decision (Kotlin/Compose, replaces ADR-0002) and for the version source (replaces ADR-0011).

| ADR | Status after the migration | Why |
|---|---|---|
| [0002](../architecture/decisions/0002-flutter-ui-rust-core.md) Flutter UI, Rust core | Superseded (frontend becomes Kotlin/Compose; the Rust core part stands) | new ADR |
| [0005](../architecture/decisions/0005-state-management-riverpod.md) Riverpod | Superseded | ViewModel + StateFlow |
| [0006](../architecture/decisions/0006-navigation-go-router.md) go_router | Superseded | Navigation 3 |
| [0007](../architecture/decisions/0007-repository-and-workspace-layout.md) Repository and workspace layout | Partially superseded | `app/` becomes `android/`, Flutter workspace layout |
| [0009](../architecture/decisions/0009-credential-storage.md) Credential storage | Partially superseded | `flutter_secure_storage` replaced by Keystore secret store in `core/platform`; the memory-only-in-Rust rule stands |
| [0011](../architecture/decisions/0011-version-source-of-truth.md) Version source of truth | Superseded | version is `project.toml [android] version_name/version_code` (`scripts/release/version.py`) |
| [0015](../architecture/decisions/0015-morph-expressive-distribution.md) Morph Expressive distribution | Superseded | Material 3 Expressive in Compose |
| [0016](../architecture/decisions/0016-android-targets-and-toolchain.md) Android targets and toolchain | Partially superseded | Flutter/Dart/cargokit toolchain rows; ABIs, minSdk policy and 16 KB rule stand |
| [0017](../architecture/decisions/0017-pagination-model.md) Pagination model | Review wording only | Rust-owned model stands; Dart references to update |
| [0018](../architecture/decisions/0018-image-loading-and-thumbnail-cache.md) Image loading | Partially superseded | Rust cache stands; Flutter rendering replaced by the Coil 3 fetcher (see also ADR-0025) |
| [0022](../architecture/decisions/0022-bridge-api-shape-v010.md) Bridge API shape v0.1.0 | Superseded by [0024](../architecture/decisions/0024-kotlin-rust-jni-bridge.md) | FRB mirrors and streams replaced by JNI JSON envelopes |
| [0023](../architecture/decisions/0023-product-agnostic-naming-and-clean-architecture.md) | Stands; update the Dart-specific examples | the naming and layering rules now also apply to Kotlin (checker implemented) |
| [0013](../architecture/decisions/0013-project-mode-bootstrap.md) Project mode | Stands; mention `android/` instead of `app/` | |

## 4. Post-deletion validation

Run from the repository root after the deletion commit (all local, nothing remote):

```bash
git status --short                                   # only the intended deletions and edits
grep -rIn --exclude-dir=.git --exclude-dir=build --exclude-dir=target -iE 'flutter|pubspec|flutter_rust_bridge' \
  scripts .github project.toml android rust          # expect only historical wording in tests/docs you chose to keep
cd rust && cargo metadata --format-version 1 >/dev/null && cargo fmt --all -- --check \
  && cargo clippy --locked --workspace --all-targets -- -D warnings && cargo test --locked --workspace && cd ..
bash scripts/ci/run_checks.sh kotlin
bash scripts/ci/run_checks.sh android-lint
bash scripts/ci/build_apk.sh --review                # APK, SHA256SUMS, build-manifest.json in build/deliverables/android/
python3 scripts/ci/resolve_mode.py                   # mode app, valid, android/ Gradle project found
bash scripts/ci/run_infra_checks.sh                  # actionlint, shellcheck, workflow policy, docs, architecture, unit tests
scripts/ci/preflight.sh                              # quick, then
scripts/ci/preflight.sh full                         # READY only on a clean tree at the exact SHA (before any push)
```

Expected: `resolve_mode.py` reports mode `app` with the `android/` checks PASS and no `app/` path; the preflight
plan (`scripts/ci/preflight.sh --list`) contains no Flutter step; `git ls-files app rust/crates/engine_bridge`
prints nothing.

When the migration branch is opened as a PR into `candidate`, `resolve_mode.py --base-ref origin/main` compares
`[paths]` with the base. `resolve_mode.migrate_flutter_paths` is a one-time allowance for exactly
`app = "app"` + `pubspec` to `app = "android"`; remove that function (and its test) after the migration is on `main`.
