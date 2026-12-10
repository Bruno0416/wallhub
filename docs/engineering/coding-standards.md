# Coding standards

Short summary of how code is written in WallHub. The rules live in `.agents/rules/`; this file only
adds what is not stated there and points to the rest. If this file and a rule disagree, the rule
wins and this file is fixed.

## Where the rules are

| Topic | Rule file |
|---|---|
| Working method, naming, dependencies, errors/logging | [general](../../.agents/rules/general.md) |
| Layers, module boundaries, forbidden patterns | [architecture](../../.agents/rules/architecture.md) |
| Rust style, errors, concurrency, SQLite, networking, cache, downloads, colour | [rust](../../.agents/rules/rust.md) |
| Bridge | [flutter-rust-bridge](../../.agents/rules/flutter-rust-bridge.md) |
| Flutter/Dart, design system | [flutter](../../.agents/rules/flutter.md), [design-system](../../.agents/rules/design-system.md) |
| Providers and pagination | [providers](../../.agents/rules/providers.md) |
| Secrets and permissions | [security](../../.agents/rules/security.md) |
| Tests | [testing](../../.agents/rules/testing.md) |
| Git, PRs | [git](../../.agents/rules/git.md) |

## Additions

- Product-agnostic naming and feature-first Clean Architecture are mandatory
  ([ADR-0023](../architecture/decisions/0023-product-agnostic-naming-and-clean-architecture.md),
  [architecture rules](../../.agents/rules/architecture.md)); `scripts/validation/check_architecture.py`
  enforces them.

**Rust**
- Formatting and lints are the gate: `cargo fmt --check`, `cargo clippy ... -D warnings` with
  `#![forbid(unsafe_code)]`. Workspace lints are declared once in `rust/Cargo.toml` (`[workspace.lints]`),
  including `clippy::unwrap_used`/`expect_used` as `warn` outside tests.
- Public items have rustdoc stating invariants and errors; module files start with a one-line `//!`
  purpose. Soft limit about 500 lines per file ([architecture](../../.agents/rules/architecture.md)).
- Prefer owned small enums and newtypes (`ProviderId`, `ExternalId`, `Generation`, `JobId`) over
  strings and bare integers in signatures.
- No `pub` fields on types with invariants; construct through validated constructors.
- SQL lives only in `storage`; migrations as described in [migrations](../data/migrations.md).
- `async` code: no blocking calls, no lock across `.await`, every long await is cancellable.
- Test names state behaviour (`drops_response_from_stale_generation`), fixtures are named after the
  scenario.

**Dart/Flutter**
- `flutter analyze` clean with the lint set from the Flutter rules; `dart format` enforced.
- Widgets are small and `const` where possible; no business logic or I/O in `build`; no provider
  names in generic widgets.
- State: Riverpod notifiers with explicit state classes; Rust-generated types are used as-is.
- Strings only through gen-l10n (English template, Spanish); no hard-coded user text.
- Logging through `AppLogger`, never `print`.

**Documentation and comments**
- Code comments explain *why*, not what. Public contracts are documented where they are defined;
  architecture lives in `docs/` and is linked, not copied into comments.
- Update docs in the same PR as the code ([documentation rules](../../.agents/rules/documentation.md)).
- English everywhere in the repository; reports to the owner in Spanish.

**Commits and PRs**
- Conventional Commits, one logical change per commit, PR into `candidate`
  ([git](../../.agents/rules/git.md), [PR checklist](../../.agents/checklists/pull-request.md)).

## Related

[testing-strategy](testing-strategy.md) · [dependencies](dependencies.md) · [observability](observability.md)
