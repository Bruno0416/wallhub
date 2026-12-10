# 0020. Release signing: one upload/release key, environment-bound secrets, pinned certificate

- **Status:** Accepted
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Related:** [`android-signing.md`](../../release/android-signing.md), [`secrets.md`](../../release/secrets.md), [ADR-0011](0011-version-source-of-truth.md), [`.agents/rules/security.md`](../../../.agents/rules/security.md)

## Context

Android updates install only when signed by the same certificate. Losing or leaking the key is
unrecoverable for existing installs (distribution is by APK from GitHub Releases: there is no key reset). CI must
sign unattended, yet pull requests and forks must never reach the key.

## Decision

- One RSA 4096 (or EC) release key generated **offline** by the owner; keystore backed up offline
  in two places; never stored in the repository, issues, chat or artifacts.
- The keystore is stored base64 encoded as an **environment secret** of environment
  `release-signing` (restricted to branches `candidate` and `main`) together with alias and both
  passwords. Names: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`,
  `ANDROID_KEY_PASSWORD`.
- Only the signed package job (`android-package.yml`, `package-signed`) references that
  environment. It reconstructs the keystore in `$RUNNER_TEMP` with `umask 077`, probes alias and
  both passwords (`KeyProbe.java`), builds, and deletes the file in an `always()` step.
- Repository variable `ANDROID_SIGNING_CERT_SHA256` pins the expected signer certificate. Release
  builds fail when it is unset or differs; the Android debug certificate is always rejected.
- Verification (`verify_apk.py`): `apksigner verify --print-certs` (v2/v3, single signer), pin,
  package/version/versionCode via `aapt2`, exact ABI set (`arm64-v8a`, `x86_64`), native libraries present,
  `zipalign -c -P 16 4` plus ELF `PT_LOAD` alignment >= `0x4000` of every `.so` (16 KB pages, static), APK listed in `release-manifest.json` with SHA-256.
- Tests generate disposable keystores with `keytool` at test time; no key material is committed
  (`check_secrets.py` enforces).

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Repository-level secrets | Reachable from any workflow on any branch/PR trigger. |
| Debug-signed releases | Not updatable by a later properly signed build; rejected by the verifier. |
| Play App Signing | Play Store distribution is out of scope for v0.1.0 ([roadmap](../../roadmap/v0.1.0.md)); revisit with a new ADR if it is added. |
| Signing on the developer machine | Breaks unattended release and reproducibility. |

## Consequences

- Positive: key reachable only by trusted-ref jobs; every release verified against a pinned cert.
- Negative / costs: key loss means users must uninstall and reinstall (data loss); backup discipline
  is mandatory ([android-signing.md](../../release/android-signing.md)).
- Follow-ups: set `ANDROID_SIGNING_CERT_SHA256` right after the first candidate package.
