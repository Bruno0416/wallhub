# 0026. Native Android frontend: Kotlin, Jetpack Compose and Material 3 Expressive

- **Status:** Accepted
- **Update (v0.6.0):** the Fluent Icons and motion libraries and the motion playground left this
  repository; they are pinned submodules consumed through `includeBuild`, see
  [ADR-0028](0028-extracted-kotlin-libraries.md).
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Supersedes:** [ADR-0002](0002-flutter-ui-rust-core.md) (Flutter UI and FRB; the Rust core part
  stays), [ADR-0005](0005-state-management-riverpod.md),
  [ADR-0006](0006-navigation-go-router.md), [ADR-0015](0015-morph-expressive-distribution.md),
  [ADR-0022](0022-bridge-api-shape-v010.md) (through [ADR-0024](0024-kotlin-rust-jni-bridge.md)),
  [ADR-0011](0011-version-source-of-truth.md) (version source is now `project.toml`)
- **Amends:** [ADR-0007](0007-repository-and-workspace-layout.md),
  [ADR-0009](0009-credential-storage.md), [ADR-0016](0016-android-targets-and-toolchain.md),
  [ADR-0018](0018-image-loading-and-thumbnail-cache.md),
  [ADR-0023](0023-product-agnostic-naming-and-clean-architecture.md)
- **Related:** [android-app](../android-app.md), [rust-integration](../rust-integration.md),
  [session 04 plan](../../project/session-04-native-migration.md),
  [parity matrix](../../project/parity-matrix.md),
  [Flutter removal plan](../../project/flutter-removal-plan.md)

## Context

The first implementation of the UI was Flutter and Dart with the `morph_expressive` design system,
connected to the Rust engine by Flutter Rust Bridge (ADR-0002). During Session 04 the owner decided
to replace it with a native Android app. Reasons:

- The app targets Android only; a cross-platform runtime brings an extra engine, a second language
  runtime on the UI path and a plugin layer for every platform feature (MediaStore, Keystore,
  locale, connectivity).
- Material 3 Expressive, predictive back, per-app language, Material You and shared-element
  transitions are first-class in Jetpack Compose and Navigation 3; in Flutter they needed
  workarounds and gap-filling widgets ([design-system](../../design/design-system.md) listed 14
  gaps).
- The toolchain was pinned by the Flutter SDK (NDK, Gradle, AGP); a native build owns its own
  versions.
- The engine is unchanged: only the bridge and the UI move. The existing SQLite library survives an
  in-place upgrade because the application id and data directories stay the same.

## Decision

The frontend is a native Android app in `android/`:

1. **Kotlin + Jetpack Compose + Material 3 Expressive** (`androidx.compose.material3` 1.5.0,
   `MaterialExpressiveTheme`). Gradle root `android/` with `:app`, `:libraries:fluent-icons`,
   `:libraries:motion` and `:samples:motion-playground`; one version catalog
   (`android/gradle/libs.versions.toml`).
2. **Bridge:** raw JNI with JSON envelopes ([ADR-0024](0024-kotlin-rust-jni-bridge.md)), crate
   `rust/crates/engine_jni`. Kotlin mirrors of the Rust types (`core/model`) are verified by golden
   fixtures. `engine_bridge` (FRB) is removed with the Flutter app.
3. **Architecture:** feature-first Clean Architecture in Kotlin (`features/<f>/{domain,data,
   presentation}`, `core/{bridge,model,platform,image}`, `app/{bootstrap,navigation,theme}`,
   `shared/{components,formatting}`), per [ADR-0023](0023-product-agnostic-naming-and-clean-architecture.md).
4. **State:** one `ViewModel` per screen exposing an immutable `StateFlow` of UI state.
5. **Navigation:** Navigation 3 (`NavDisplay`, `@Serializable` keys, two tab stacks, platform
   predictive back).
6. **Dependency injection:** manual composition root (`app/bootstrap/AppContainer`); no DI
   framework.
7. **Images:** Coil 3 with a custom fetcher that asks the engine for the cached file (`image_file`).
   One network stack (Rust) and one disk cache (the engine's); the API key is never sent to a CDN
   ([ADR-0018](0018-image-loading-and-thumbnail-cache.md) holds, with Coil replacing Flutter as the
   renderer).
8. **Typography:** Google Sans Flex (variable, SIL OFL 1.1) for display, headline and title; system
   Roboto for body and label.
9. **Icons:** Fluent System Icons as `ImageVector`s from `:libraries:fluent-icons`, used through the
   semantic `AppIcons`.
10. **Motion:** `:libraries:motion`, built on Compose primitives, honouring reduced motion.
11. **Credentials:** native `KeystoreSecretStore` (AES-256-GCM, Android Keystore) replaces
    `flutter_secure_storage`; Rust still keeps keys in memory only
    ([ADR-0009](0009-credential-storage.md)). A best-effort import of the former Flutter secret
    storage exists for in-place upgrades and can be removed after a few releases.
12. **Identity and version:** `applicationId`, `versionName` and `versionCode` come from
    `project.toml`; the code namespace stays `io.github.bruno0416.app`; review builds add `.review`.
13. **Targets:** `minSdk` 29, `targetSdk` 36, `compileSdk` 37, ABIs `arm64-v8a` and `x86_64`, NDK
    28.2.13676358, 16 KB page alignment.

All product invariants are unchanged ([AGENTS.md](../../../AGENTS.md) section 4): one provider per
exploration context, logic in Rust, only Rust opens SQLite, no secrets in logs or storage.

## Consequences

Positive:

- Direct access to platform APIs; no plugin or channel layer; no second UI runtime in the app.
- First-class Material 3 Expressive, Navigation 3 shared transitions, predictive back, per-app
  language and Material You.
- A smaller bridge: four JNI functions, no code generation, drift caught by fixtures on both sides.
- Test tooling is the Android standard (JUnit, Compose UI tests, instrumented tests on an emulator).

Negative and costs:

- The Flutter implementation is discarded; parity must be verified
  ([parity matrix](../../project/parity-matrix.md)) before the Flutter directories are removed.
- Kotlin model changes are manual (guarded by the fixture test).
- Compose experimental Material 3 APIs require opt-ins contained in the theme and a few components,
  and need attention on library upgrades.
- Android-only: a future iOS or desktop target would need a new UI (the Rust engine stays reusable).

Follow-ups: remove `app/` and `engine_bridge` per the removal plan; retire the Flutter secret
import after a few releases; keep `docs/engineering/dependencies.md` in step with the version
catalog.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Keep Flutter with `morph_expressive` | Works, but needs a channel layer for each platform feature and gap widgets for Material 3 Expressive; the owner prefers a native stack for an Android-only app. |
| Kotlin Multiplatform / Compose Multiplatform | Adds a shared-UI layer with no iOS or desktop target in scope. |
| Views/XML with Material Components | No Expressive motion and shared-element story; more boilerplate; Compose is the platform direction. |
| Jetpack Navigation 2 (`NavHost`) | String routes and weaker shared-transition integration; Navigation 3 gives a typed, app-owned back stack. |
| Hilt / Koin | A DI framework is disproportionate for a single-user app with about eight features; the composition root is small ([architecture rules](../../../.agents/rules/architecture.md#proportionality)). |
| Coil with its own network and disk cache | Would create a second network stack beside Rust and send requests that bypass the rate limiter and credential rules. |
