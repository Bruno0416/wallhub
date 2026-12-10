# Open questions

Unresolved items that need an owner decision or external confirmation. Each entry: id, question,
impact, blocking for, proposed default, status. Resolved entries move to
[`decisions.md`](decisions.md) with a link.

| Id | Question | Impact | Blocks | Proposed default | Status |
|---|---|---|---|---|---|
| OQ-001 | Final Android `applicationId`. Proposed `io.github.bruno0416.wallhub`. It cannot change after the first release. | Package identity, signing, updates | App creation in v0.1.0 (M0) | `io.github.bruno0416.wallhub` | Open — owner |
| OQ-002 | GitHub automation App: the owner must create and install it (cannot be done through the API). See [`docs/release/github-setup.md`](../release/github-setup.md). | Unattended promotion `candidate → main` and release preparation | Automatic promotion (P3/P4 remote validation) | Create `wallhub-automation` App with minimal permissions | Open — owner action |
| OQ-003 | Production signing key: generation, custody and backup (offline copy, password manager). See [`docs/release/android-signing.md`](../release/android-signing.md). | Release signing; key loss prevents updates | First signed release (v0.1.0 M9) | Owner generates key locally following the guide | Open — owner action |
| OQ-004 | Repository documentation language: English (ADR-0019). Confirm, or request Spanish docs. | Docs maintenance | Nothing | English | Open — owner may confirm |
| OQ-005 | Alpha Coders API terms restrict personal keys to personal/open-source use and 500 requests/day. Is a "bring your own key" model in a private free app acceptable under their terms? | v0.2.0 provider viability | v0.2.0 | Per-user key only; confirm terms before implementation | Open — verify before v0.2.0 |
| OQ-006 | NASA SVS announced a redirect of svs.gsfc.nasa.gov to science.nasa.gov on 2026-12-16; API continuity unknown. | v0.3.0 provider viability | v0.3.0 | Re-verify API after migration | Open — verify before v0.3.0 |
| OQ-007 | Wallpapers.com terms ("personal use", "no automated scripts") conflict with offering an API. | v0.4.0 provider viability | v0.4.0 | Do not integrate until clarified in writing | Open — conditional |
| OQ-008 | DeviantArt API licence wording and unanswered issue #388 (browse-and-download apps). | v0.5.0 provider viability | v0.5.0 | Do not integrate until permission is clear | Open — conditional |
| OQ-009 | ArtPexels: official API but personal/non-commercial terms and keys bound to a package id; no embedded keys allowed. | Future provider | Nothing now | Keep in evaluation | Open |
| OQ-010 | Logo selection (round 1 of 5 candidates). | Brand identity, icon, palette, typography | P6/P7 | Owner approved round 03 / E / p3 ("Swatch Fan", aurora palette); final identity built in session 01 ([decision record](../design/brand-decision-record.md)) | Closed |
| OQ-011 | Wallhaven live contract details: does a client-supplied `seed` on page 1 work as documented, which response field echoes it, do portrait `ratios` (e.g. `9x16`) filter correctly, do NSFW originals require the key on the CDN host? | Pagination for random; native vs local orientation filters | v0.1.0 M3 | Verify with one opt-in live contract test run with the developer's key; record in `docs/providers/wallhaven.md` | Open — v0.1.0 M3 |
| OQ-012 | Wallhaven colour mapping distance bands (CLOSE 0.10, APPROX 0.20 in OKLab) are computed working values. | Colour search quality | v0.1.0 M5 | Calibrate with sample thumbnails before M5 exit | Open — v0.1.0 M5 |
| OQ-013 | `aws-lc-rs` cross-compilation for Android (cmake/clang via NDK) vs `ring` fallback. | TLS stack build | v0.1.0 M0/M1 spike | Spike; fall back to `ring` if build fails | Open — v0.1.0 spike |
| OQ-014 | Morph Expressive with `go_router` (`MaterialApp.router` + `MorphTheme` in `builder`), `material_ui` alongside `flutter_localizations`, and shaders in release/Impeller. | UI shell | v0.1.0 M0 | Spike build on device | Open — v0.1.0 spike |
