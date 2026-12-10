# Repository layout

Where things live in the repository. The workspace decision and alternatives are in
[ADR-0007](decisions/0007-repository-and-workspace-layout.md). `app/` and `rust/` do not exist in
bootstrap mode; they are created in v0.1.0 and the project switches `project.toml` to
`mode = "app"` ([`docs/project/status.md`](../project/status.md)).

```
wallhub/
  project.toml                 mode, [product] name (visible identity), applicationId, paths
  AGENTS.md  .agents/          canonical agent rules, workflows, checklists
  docs/                        product, architecture, data, engineering, providers, release, roadmap, project
  design/                      brand and design assets
  scripts/{ci,release,validation,tests}/
  .github/                     workflows, issue/PR templates
  app/                         Flutter app (v0.1.0). app/pubspec.yaml = version source of truth
    lib/                       feature-first Clean Architecture (ADR-0023)
      main.dart
      app/{bootstrap,config,navigation,theme}/   composition root, Product, router + shell, Morph theme
      core/{bridge,errors,display,images}/        engine start, FRB generated Dart (bridge/generated/), shared tech
      features/<feature>/{domain,data,presentation/{screens,widgets,state}}/
      shared/{widgets,formatting}/                components reused by several features
      l10n/                    ARB parts + generated localizations
    android/                   Gradle project, Kotlin storage adapter, network security config (debug only)
    test/  integration_test/
    rust_builder/              FRB cargokit glue, plugin `rust_bridge` (Android only)
  rust/                        Cargo workspace
    Cargo.toml  Cargo.lock  rust-toolchain.toml
    crates/engine/       domain + services (no Flutter/FRB dependency)
      src/{domain,application,data,infrastructure}/ + runtime.rs (composition root)
      tests/                   integration tests + fixtures/ (recorded provider JSON)
      examples/fixture_server.rs   local HTTP fixture server for emulator smoke tests
    crates/engine_bridge/     thin FRB API
      src/api/                 exposed functions and DTOs
      src/frb_generated.rs     generated (committed, verified)
  app/flutter_rust_bridge.yaml codegen config (rust_input, dart_output, rust_root)
```

## Rules

- `docs/` is the only place for long-form documentation; `README.md` files elsewhere are short
  pointers ([documentation rules](../../.agents/rules/documentation.md)).
- Generated code: `app/lib/core/bridge/generated/**`, `engine_bridge/src/frb_generated.rs`, `app/rust_builder/**`
  glue. CI regenerates with the pinned codegen and fails on diff
  ([bridge](flutter-rust-bridge.md#generated-code-validation)).
- A third Rust crate, a Dart package split, or a Cargo workspace outside `rust/` needs an ADR.
- The fixture server is an `example` of `engine` (dev-dependencies only) so the workspace
  keeps two crates; it is built by `scripts/tests/` for the emulator smoke test.
- Version and build number live only in `app/pubspec.yaml`
  (release docs under `docs/release/`, owned by DevOps); crates keep `0.0.0`-style internal versions.
- Fixtures: `rust/crates/engine/tests/fixtures/<provider>/*.json`, trimmed real responses with
  no keys; each file names the date and endpoint it was captured from.

## Related

[module-boundaries](module-boundaries.md) · [rust-core](rust-core.md) · [`.agents/rules/ci-cd.md`](../../.agents/rules/ci-cd.md)
