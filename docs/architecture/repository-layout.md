# Repository layout

Where things live in the repository. The workspace decision and alternatives are in
[ADR-0007](decisions/0007-repository-and-workspace-layout.md), amended by
[ADR-0026](decisions/0026-native-android-frontend.md) (native Android frontend) and
[ADR-0028](decisions/0028-extracted-kotlin-libraries.md) (extracted Kotlin libraries). `android/` and
`rust/` exist since `project.toml` switched to `mode = "app"`
([`docs/project/status.md`](../project/status.md)).

```
wallhub/
  project.toml                 mode, [product] name (visible identity), applicationId, version, paths
  AGENTS.md  .agents/          canonical agent rules, workflows, checklists
  docs/                        product, architecture, data, engineering, providers, release, roadmap, project
  design/                      brand and design assets
  scripts/{ci,release,validation,tests}/
  external/                    pinned git submodules of the extracted Kotlin libraries (ADR-0028)
    fluent-icons-compose/      Fluent System Icons library + generator (included build, project :fluent-icons)
    expressive-motion-compose/ motion library, playground, benchmarks (included build, project :motion)
  .github/                     workflows, issue/PR templates
  android/                     Gradle root (Kotlin, Jetpack Compose)
    settings.gradle.kts        :app + includeBuild of both external/ submodules
    gradle/libs.versions.toml  version catalog (app; library coordinates substituted by the included builds)
    app/                       :app, namespace io.github.bruno0416.app
      src/main/java/io/github/bruno0416/app/
        app/{bootstrap,navigation,theme}/     composition root, route keys + NavDisplay + drawer, theme
        core/{bridge,model,platform,image}/   JNI client, mirrored engine model, Android adapters, Coil fetcher
        features/<feature>/{domain,data,presentation}/
        shared/{components,formatting}/       components reused by several features
      src/main/res/            strings_<feature>.xml (values, values-es), fonts, launcher and splash resources
      src/test/                JVM unit tests (incl. golden-fixture contract test)
      src/androidTest/         instrumented and Compose UI tests
    licenses/                  third-party licence texts shipped in the app
  rust/                        Cargo workspace
    Cargo.toml  Cargo.lock  rust-toolchain.toml
    crates/engine/             domain + services (no Android/JNI dependency)
      src/{domain,application,data,infrastructure}/ + runtime.rs (composition root)
      tests/                   integration tests + fixtures/ (recorded provider JSON)
      examples/fixture_server.rs   local HTTP fixture server for emulator smoke tests
    crates/engine_jni/         thin JNI bridge (cdylib libengine_jni.so)
      src/{dispatch,bridge,registry,events,envelope,jni_shim}.rs
      tests/fixtures/*.json    golden fixtures, one per bridged type
```

## Rules

- `docs/` is the only place for long-form documentation; `README.md` files elsewhere are short
  pointers ([documentation rules](../../.agents/rules/documentation.md)).
- There is no generated bridge code: the Kotlin mirrors in `core/model` are hand-written and
  verified against the Rust golden fixtures
  ([rust-integration](rust-integration.md#evolving-the-contract)). The Fluent icon sources are
  generated in the library repository by `external/fluent-icons-compose/scripts/generate.py`; the
  `libraries` check scope runs its `--check` against the pinned submodule.
- `external/` holds only the two library submodules, pinned to exact commits and never patched
  in place ([library integration](library-integration.md),
  [ADR-0028](decisions/0028-extracted-kotlin-libraries.md)).
- A third Rust crate, a further Gradle module outside `android/`, or a Cargo workspace outside
  `rust/` needs an ADR.
- The fixture server is an `example` of `engine` (dev-dependencies only) so the workspace keeps two
  crates; it is used for emulator smoke tests.
- Version, build number and product identity live only in `project.toml`
  (`[android] version_name` / `version_code`, `[product] name`); release docs are under
  `docs/release/`. Crates keep `0.0.0`-style internal versions.
- Fixtures: `rust/crates/engine/tests/fixtures/<provider>/*.json`, trimmed real responses with
  no keys; each file names the date and endpoint it was captured from.

## Related

[module-boundaries](module-boundaries.md) · [android-app](android-app.md) · [rust-core](rust-core.md) ·
[`.agents/rules/ci-cd.md`](../../.agents/rules/ci-cd.md)
