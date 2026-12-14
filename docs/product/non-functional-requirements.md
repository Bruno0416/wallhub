# Non-functional requirements

This document defines the measurable quality attributes of WallHub (`NFR-<AREA>-NNN`), in the owner's priority order for tie-breaking: privacy, fluidity, energy, maintainability. Numeric targets marked "(target)" are initial hypotheses; they are validated on a real reference device during v0.1.0 phase M9 ([v0.1.0](../roadmap/v0.1.0.md)) and then either confirmed or corrected here with evidence. Nothing is implemented yet.

Reference device (to be fixed in M9): a mid-range Android phone from the last three years, 60/90/120 Hz display, 6-8 GB RAM, plus the CI x86_64 emulator for functional smoke only (emulator numbers are not performance evidence).

## Performance

| ID | Requirement | Target | Verification |
|---|---|---|---|
| NFR-PERFORMANCE-001 | Scrolling the thumbnail grid stays within the frame budget: no more than 1% of frames over budget (16.7 ms at 60 Hz; 8.3 ms at 120 Hz) over a 30-second scroll through 500 items. | target | Perfetto trace / `dumpsys gfxinfo` frame stats on device (M9) |
| NFR-PERFORMANCE-002 | Cold start to first rendered frame with skeletons (no network wait). | <= 1.5 s (target) | `adb shell am start -W`, M9 |
| NFR-PERFORMANCE-003 | First page of the default provider shows thumbnails after cold start on a typical connection. | <= 3 s (target) | manual + timestamps in debug logs |
| NFR-PERFORMANCE-004 | Next-page load is triggered before the user reaches the end so the end is rarely visible while more exist; page append does not drop frames. | trigger at about 1.5 screens from end (target) | profile run |
| NFR-PERFORMANCE-005 | Memory: Coil image memory cache bounded (about 80 MB, every grid tile decoded at its display size) and total app PSS under 400 MB in a 500-item browse session. | target | `dumpsys meminfo`, M9 |
| NFR-PERFORMANCE-006 | The disk thumbnail/preview cache is bounded (default 512 MB, user cap 128 MB-2 GB) with LRU eviction. | target | Rust cache tests + manual |
| NFR-PERFORMANCE-007 | No bridge call blocks the UI isolate; no decoding, hashing, JSON parsing or colour extraction on the UI isolate. | invariant | code review + tests ([architecture rules](../../.agents/rules/architecture.md)) |
| NFR-PERFORMANCE-008 | Local library queries on 10,000 items return the first screen within 100 ms. | target | Rust benchmark/test on generated data |
| NFR-PERFORMANCE-009 | Provider switch shows the preserved or loading state of the target provider within 300 ms. | target | widget test + device check |

## Energy

| ID | Requirement | Verification |
|---|---|---|
| NFR-ENERGY-001 | No background execution: no persistent services, WorkManager jobs, alarms, boot receivers or wake locks. Network activity happens only as a consequence of a user action in the foreground (browsing, search, download). | Manifest review, grep in CI |
| NFR-ENERGY-002 | In-flight requests are cancelled when their screen/query is left; stale generations are dropped (FR-PAGINATION-003). | tests |
| NFR-ENERGY-003 | Disk cache avoids re-fetching images; conditional requests where the provider supports them. | cache tests |
| NFR-ENERGY-004 | Prefetch is limited to the next page and is disabled when Battery Saver is on or the app is on metered network with Wi-Fi-only enabled. | manual |
| NFR-ENERGY-005 | Shader/animation effects respect the system "reduce motion" setting (also NFR-ACCESSIBILITY-005). | manual |

## Privacy

| ID | Requirement | Verification |
|---|---|---|
| NFR-PRIVACY-001 | No WallHub account, no WallHub server, no analytics, telemetry, crash-reporting SDK or advertising identifier. | dependency review, network capture on device |
| NFR-PRIVACY-002 | Network traffic goes only to the provider hosts of the active provider (API and image hosts) and, on user action, to external links; hosts allow-listed per provider descriptor. | network capture, descriptor tests |
| NFR-PRIVACY-003 | Personal data (favorites, folders, history, preferences) stays on the device in SQLite; excluded from cloud auto-backup unless the owner decides otherwise (open question). | manifest review |
| NFR-PRIVACY-004 | Requests identify the app with a generic user agent that contains no device or user identifiers. | tests on request builder |
| NFR-PRIVACY-005 | Logs are redacted (no keys, tokens, auth headers, user paths, library content in release builds). | log tests ([security](../../.agents/rules/security.md)) |
| NFR-PRIVACY-006 | The app tells the user, in Settings > Privacy, that providers can see the IP address and the requests made to them. | UI review |
| NFR-PRIVACY-007 | Hidden tags (v0.7.0) stay in SQLite on the device. They reach a provider only as part of a search that provider itself filters (Wallhaven `-tag` terms); providers filtered on the device (Alpha Coders) never receive them. The Hidden tags screen says so. ([ADR-0029](../architecture/decisions/0029-hidden-tags.md)) | engine tests (query builder, local refinement), UI review |

## Security

| ID | Requirement | Verification |
|---|---|---|
| NFR-SECURITY-001 | User credentials are stored only in Android Keystore-backed secure storage; passed to Rust in memory per session; never persisted by Rust, SQLite, logs, crash dumps or artifacts (ADR-0009). | code review, secret scan |
| NFR-SECURITY-002 | No API key, token or secret in source, Git history, APK or CI artifacts; no shared embedded provider key. | secret scanning in CI |
| NFR-SECURITY-003 | HTTPS only (rustls); cleartext traffic disabled in the Android network security config. | manifest/config check |
| NFR-SECURITY-004 | Downloaded content is validated (type by content, size) and written via temp file before it becomes visible (FR-DOWNLOAD-007/008/010). | tests |
| NFR-SECURITY-005 | Android permissions are minimal: `INTERNET` and `ACCESS_NETWORK_STATE` (accepted: Wi-Fi-only downloads, FR-DOWNLOAD-014; metered-network rule, NFR-ENERGY-004) only; no storage permission of any kind. | manifest check in CI |
| NFR-SECURITY-006 | External links open only after validation as `https` URLs; provider payload is never executed or rendered as HTML. | tests |
| NFR-SECURITY-007 | Dependencies are pinned by lockfiles; new dependencies follow [general rules](../../.agents/rules/general.md#dependencies-and-licences). | CI |

## Accessibility

| ID | Requirement | Verification |
|---|---|---|
| NFR-ACCESSIBILITY-001 | Every interactive element has a TalkBack label and role; wallpaper tiles announce provider, resolution and state (favorite/downloaded). | semantic tests + TalkBack pass |
| NFR-ACCESSIBILITY-002 | Touch targets at least 48x48 dp. | widget tests |
| NFR-ACCESSIBILITY-003 | Text/background contrast at least WCAG AA (4.5:1 text, 3:1 large text and icons) in light and dark themes. | design review, visual-review checklist |
| NFR-ACCESSIBILITY-004 | Layouts remain usable at 200% font scale without clipped essential controls. | widget tests with text scaling |
| NFR-ACCESSIBILITY-005 | Animations and shader effects are reduced or disabled under system "remove animations". | manual |
| NFR-ACCESSIBILITY-006 | Colour is never the only carrier of meaning: colour chips and fit-class badges also have text or labels; colour names or HEX are exposed to screen readers. | review |
| NFR-ACCESSIBILITY-007 | Logical focus order and keyboard/D-pad traversal of filters, drawer and dialogs. | manual |

## Reliability

| ID | Requirement | Verification |
|---|---|---|
| NFR-RELIABILITY-001 | The app never crashes on provider schema drift: parsing is tolerant (unknown enum values and extra fields ignored, missing optional fields handled) and failures map to typed errors. | fixture tests with malformed payloads |
| NFR-RELIABILITY-002 | Every network call has connect/read timeouts and bounded retries with backoff; 429/`Retry-After` are respected. | tests |
| NFR-RELIABILITY-003 | Offline mode: local data works; remote screens show offline state and keep cached content when available. | tests + airplane-mode smoke |
| NFR-RELIABILITY-004 | SQLite migrations are forward-only, tested from every released schema version, and run in a transaction; the database survives process death at any point. | migration tests |
| NFR-RELIABILITY-005 | Downloads are atomic; killing the app mid-download leaves no corrupt visible file; temp files are cleaned (FR-DOWNLOAD-011). | tests |
| NFR-RELIABILITY-006 | A failure of one provider never affects another provider's state or the local library. | tests |
| NFR-RELIABILITY-007 | The release smoke test (install, cold start, browse fixture provider, download, favorite) passes on the signed APK before publication. | CI ([release process](../release/release-process.md)) |

## Maintainability

| ID | Requirement | Verification |
|---|---|---|
| NFR-MAINTAINABILITY-001 | Adding a provider requires only a provider module, descriptor, fixtures and docs; no change in generic UI, pagination, library or download code. Proven by the second provider in v0.2.0. | review + v0.2.0 exit criterion |
| NFR-MAINTAINABILITY-002 | Bridge contracts are defined once in Rust and mirrored in Kotlin `core/model`; Rust golden fixtures verified by a Kotlin contract test fail on drift. | Fixture check (Rust) + `ContractFixturesTest` |
| NFR-MAINTAINABILITY-003 | Module boundaries follow [architecture rules](../../.agents/rules/architecture.md); generic UI contains no provider-specific code. | review, lints |
| NFR-MAINTAINABILITY-004 | Every requirement has at least one planned test and docs are updated in the same change ([traceability](traceability.md)). | review |
| NFR-MAINTAINABILITY-005 | Lints, formatters and tests are never disabled to get green. | CI policy |

## Compliance

| ID | Requirement | Verification |
|---|---|---|
| NFR-COMPLIANCE-001 | Only official documented APIs within provider terms; no scraping, private endpoints or bulk downloads. A completed [provider compliance checklist](../../.agents/checklists/provider-compliance.md) is required before any provider code. | checklist in PR |
| NFR-COMPLIANCE-002 | Provider rate limits are encoded in the descriptor and enforced client-side (e.g. Wallhaven 45/min). | tests |
| NFR-COMPLIANCE-003 | Required attribution and credit links are displayed (FR-DETAIL-007, FR-SETTINGS-009); per-item licences are shown where the provider supplies them. | UI review |
| NFR-COMPLIANCE-004 | Open-source licences of all dependencies are compatible with a private closed-source app and are listed in the app's licence page; Fluent System Icons (MIT) and Google Sans Flex (OFL) licence texts retained. | licence check in CI, [dependencies](../engineering/dependencies.md) |
| NFR-COMPLIANCE-005 | No shared API key is embedded in the APK; providers requiring per-user keys use the user's own key. | secret scan + review |
| NFR-COMPLIANCE-006 | Provider-specific content rules are honoured (sensitive content off by default and gated by the provider's own rules). | tests |
| NFR-COMPLIANCE-007 | Providers with unresolved terms (Wallpapers.com, DeviantArt) are not integrated until the blocking decisions are closed ([risks](../roadmap/risks.md)). | roadmap gate |

## Related

[Requirements](requirements.md) - [Traceability](traceability.md) - [Security](../architecture/security.md) - [Testing strategy](../engineering/testing-strategy.md)
