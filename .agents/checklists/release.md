# Release checklist

Automation enforces most items; this list is what the owner/orchestrator confirms when preparing
a release and what reviewers check afterwards.

Before preparing:
- [ ] Full preflight READY on the exact SHA to push
      ([local-validation.md](../../docs/release/local-validation.md)); owner summary sent.
- [ ] Version scope exit criteria met (`docs/roadmap/vX.Y.Z.md`), verified on a real device.
- [ ] No open blocker issues for the version.
- [ ] `release-signing` environment configured; `ANDROID_SIGNING_CERT_SHA256` variable set.
- [ ] Automation GitHub App installed and its secrets present.

Preparation PR (`release/prepare-vX.Y.Z`):
- [ ] Version > latest release; `versionCode` strictly increasing.
- [ ] `CHANGELOG.md` section `[X.Y.Z]` present, user-readable, categories correct, breaking changes flagged.

After publish (automatic, verify):
- [ ] Release `vX.Y.Z` published (not draft) with `wallhub-X.Y.Z.apk`, `release-manifest.json`,
      `SHA256SUMS`.
- [ ] Tag points to the validated `main` SHA recorded in the manifest.
- [ ] Downloaded APK installs on a clean device; cert fingerprint matches.
- [ ] Release notes equal the changelog section.
