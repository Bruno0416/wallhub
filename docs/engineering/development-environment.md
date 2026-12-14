# Development environment

What the owner's machine provides (detected 2026-12-10), what CI uses, and how to reproduce the CI
infrastructure checks locally. CI toolchain versions are the defaults of the composite action
`.github/actions/setup-toolchain` (single source) and must be kept in step with this table.
Check matrix by project mode: [quality-gates.md](quality-gates.md).

## Detected local tools

| Tool | Local | CI (pinned) | Notes |
|---|---|---|---|
| Gradle (wrapper) | 9.6.1 | `android/gradle/wrapper` (validated by `gradle/actions/wrapper-validation`) | build, tests, lint; see [build-and-test](build-and-test.md) |
| Rust (rustc/cargo) | 1.95.0 | `rustup toolchain install 1.95.0` (+ `rust/rust-toolchain.toml` in v0.1.0) | rustfmt, clippy, Android targets on demand |
| JDK | OpenJDK 21.0.12 | Temurin 21 (`actions/setup-java` v6.3.0) | Gradle/AGP and `keytool` |
| Android SDK | `~/Android/Sdk`, build-tools 35.0.0, 36.0.0, 36.1.0, 37.0.0 | build-tools 36.0.0 via `sdkmanager` | **36.1.0 contains only `zipalign`**; `apksigner`/`aapt2` live in 35.0.0, 36.0.0, 37.0.0 |
| Android NDK | 28.2.13676358, 30.0.14904198 | 28.2.13676358, exported as `ANDROID_NDK_HOME` | CI verifies `source.properties`; the runner's preinstalled NDK would otherwise win |
| adb | 1.0.41 | emulator runner (x86_64 image, API 35, Pixel 6; no 16 KB image in CI) | |
| Gradle | via sdkman | project wrapper only (validated by `gradle/actions/wrapper-validation`) | |
| Python | 3.14.5 | `actions/setup-python` v7.1.0, 3.14 | CI scripts are stdlib-only except `check_workflows.py` (PyYAML 6.0.3, hash-pinned in `scripts/requirements-ci.txt`) |
| Node | 26.15.0 | not used by CI | only for optional `mmdc` |
| git / gh | 2.56.1 / 2.106.1 | runner defaults | |
| rsvg-convert 2.63.4, resvg, ImageMagick 7.1.2, Chromium 159, Firefox | present | not used by CI | brand asset production and visual review |
| actionlint | **missing globally** | 1.7.12 | installed project-locally, see below |
| ShellCheck | **missing globally** | 0.12.0 | installed project-locally, see below |
| `sdkmanager` | **not on PATH** | `$ANDROID_HOME/cmdline-tools/latest/bin` on the runner | |
| `apksigner` / `zipalign` / `aapt2` | **not on PATH** (present inside build-tools dirs) | found through `--build-tools` / `ANDROID_HOME` by `verify_apk.py` | |
| `mmdc` (Mermaid CLI) | **missing** | not installed in CI | `check_docs.py` then reports Mermaid rendering NOT APPLICABLE and checks only that fences are non-empty |
| gitleaks | **missing** | not used | `check_secrets.py` is the in-repo scanner |
| Inkscape | **missing** | not used | not required by any script |

## Project-local tools (`.tools/`, git-ignored)

```bash
bash scripts/ci/install_tools.sh        # actionlint 1.7.12 + ShellCheck 0.12.0 -> .tools/bin (SHA-256 verified)
python3 -m venv .tools/venv && .tools/venv/bin/pip install --require-hashes -r scripts/requirements-ci.txt
```

The installer pins SHA-256 of the release tarballs (actionlint publishes a checksum file; ShellCheck
publishes none, so the digest reported by the GitHub API for the asset was recorded). Nothing is
installed globally.

## Run the infrastructure checks

```bash
bash scripts/ci/run_infra_checks.sh
```

Runs actionlint, ShellCheck, workflow policy, project mode, docs, agents, roadmap, design-asset and
secret validators and the unit tests, and prints a PASS / FAIL / BLOCKED / NOT APPLICABLE table (exit
code 1 on any FAIL). Unit tests alone:

```bash
.tools/venv/bin/python -m unittest discover -s scripts/tests -p 'test_*.py'
```

Tests that need the Android build-tools (`test_verify_apk.py`: builds a minimal APK with `aapt2`, aligns
with `zipalign -P 16`, signs with `apksigner` and a disposable keystore) or `keytool`/`java`
(`test_manifest_signing.py`) are skipped and reported as BLOCKED if those are absent. They discover
tools in `~/Android/Sdk/build-tools/*` or `$ANDROID_HOME`.

## Rehearsing individual scripts

```bash
python3 scripts/ci/resolve_mode.py --base-ref origin/main      # mode table
python3 scripts/release/version.py compare 1.0.0-rc.1 1.0.0
python3 scripts/release/changelog.py validate --version 0.1.0
python3 scripts/release/verify_apk.py app.apk --build-tools ~/Android/Sdk/build-tools/36.0.0 --allow-debug-cert
```

## Related

[`docs/release/ci-cd.md`](../release/ci-cd.md) · [testing-strategy.md](testing-strategy.md)
