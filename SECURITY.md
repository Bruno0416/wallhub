# Security policy

WallHub is a private project in its foundation stage; no version has been released yet.

## Reporting

Report suspected vulnerabilities or leaked secrets privately to the repository owner through a
GitHub private vulnerability report (Security tab) or a direct message. Do not put secrets,
exploit details or personal data in public channels or regular issues.

If you find a committed secret: report it immediately; the owner rotates it first, then decides
on history cleanup.

## Scope

- Handling of provider credentials (API keys, OAuth tokens) on the device.
- Local data (SQLite library, downloaded files, caches).
- Network communication with providers.
- CI/CD, signing keys and release artifacts.

## Commitments

- Credentials are stored only in Android Keystore-backed secure storage, never in plain text,
  SQLite, logs or artifacts.
- HTTPS only. No WallHub backend receives user data.
- Release APKs are signed with a dedicated WallHub key; each release publishes `SHA256SUMS` and a
  manifest with the signing certificate SHA-256 fingerprint.

Design details: [`docs/architecture/security.md`](docs/architecture/security.md),
[`docs/release/secrets.md`](docs/release/secrets.md).

## Supported versions

None yet. After `v0.1.0`, only the latest release receives fixes.
