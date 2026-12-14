# Android signing

Decision: [ADR-0020](../architecture/decisions/0020-release-signing.md). Inventory of names and
scopes: [secrets.md](secrets.md). Rules: [`.agents/rules/security.md`](../../.agents/rules/security.md).

**Golden rules.** Never paste a keystore, password or token into a chat, issue, PR, commit or log.
Set secrets only from a local file or prompt with `gh secret set --env ... < file`. If key material
leaks, stop and follow [Compromise](#compromise). Agents never see or generate the production key.

## Why this matters

Android installs an update only when it is signed with the same certificate as the installed app.
The release key is therefore permanent: losing it means users must uninstall (losing data) to move
to a build signed with a new key. Distribution is APKs on GitHub Releases, so there is no store-side
key recovery.

## One-time key generation (owner, offline machine)

```bash
# RSA 4096, 100 years; you will be prompted for the passwords (do not use -storepass on the CLI)
umask 077
keytool -genkeypair -v \
  -keystore wallhub-release.p12 -storetype PKCS12 \
  -alias wallhub-release -keyalg RSA -keysize 4096 -validity 36500 \
  -dname "CN=WallHub Release, O=WallHub, C=ES"
# fingerprint to pin (SHA-256), keep it, it is public:
keytool -list -v -keystore wallhub-release.p12 -alias wallhub-release | grep 'SHA256:'
```

With a PKCS12 keystore the key password equals the store password (`ANDROID_KEY_PASSWORD` must then
hold the same value as `ANDROID_KEYSTORE_PASSWORD`). Choose `-dname` freely; it is visible in the
certificate.

## Backup (before anything else)

- Two encrypted copies on different offline media (for example an encrypted USB drive and the
  owner's password manager attachment), plus the passwords in the password manager.
- Record the alias and the SHA-256 fingerprint next to the backup.
- Test the backup once: restore to a scratch directory and run
  `keytool -list -keystore <file> -alias wallhub-release`.
- Never store the keystore in the repository (`check_secrets.py` rejects `.jks`, `.keystore`,
  `.p12`, `.pfx`, `.pem`, `key.properties`, and base64 keystore blobs).

## Install the secrets (environment `release-signing`)

Create the environment first ([github-setup.md](github-setup.md#5-environments-api-for-creation-owner-for-secrets)),
then, from the directory holding the keystore (values never touch the shell history if you let `gh`
prompt):

```bash
REPO=Bruno0416/wallhub
base64 -w0 wallhub-release.p12 > /dev/shm/ks.b64          # tmpfs, removed below
gh secret set ANDROID_KEYSTORE_BASE64   --env release-signing --repo "$REPO" < /dev/shm/ks.b64
shred -u /dev/shm/ks.b64
gh secret set ANDROID_KEYSTORE_PASSWORD --env release-signing --repo "$REPO"   # prompts, hidden input
gh secret set ANDROID_KEY_ALIAS         --env release-signing --repo "$REPO"   # prompts: wallhub-release
gh secret set ANDROID_KEY_PASSWORD      --env release-signing --repo "$REPO"   # prompts, hidden input
```

Pin the certificate (public value, a variable, not a secret):

```bash
gh variable set ANDROID_SIGNING_CERT_SHA256 --repo "$REPO" --body "<64 hex chars from keytool, no colons>"
```

Release builds fail without the pin (`signing.py materialize --require-pin`); candidate builds do not
require it, so set it right after the first candidate package.

## What CI does with the key

1. `signing.py check`: names missing secrets (never values), validates base64 and magic bytes.
2. `signing.py materialize`: `umask 077`, writes `$RUNNER_TEMP/wallhub-release.keystore` (mode 0600),
   runs `KeyProbe.java` (alias present, store password and key password both work, prints only the
   certificate SHA-256), compares the pin, exports `ANDROID_KEYSTORE_PATH`.
3. The Gradle release signing config (written in v0.1.0) reads `ANDROID_KEYSTORE_PATH`,
   `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` from the environment and
   signs only when they are set; otherwise the build is debug-signed and `verify_apk.py` rejects it
   (except in PR verification builds, which use `--allow-debug-cert` and are never published).
4. `signing.py cleanup` (`if: always()`): overwrites with zeros and deletes the file.
5. `verify_apk.py` must pass: `apksigner verify --print-certs` single signer, v2/v3,
   certificate equals the pin, no `CN=Android Debug`, package/version/versionCode, exact ABI set
   (`arm64-v8a` and `x86_64`), `.so` present for each ABI, `zipalign -c -P 16 4` plus every `PT_LOAD` segment of every `.so` aligned to >= `0x4000` (16 KB pages, checked statically).

Alias or password errors are reported by name (`ANDROID_KEY_ALIAS not found`, `ANDROID_KEY_PASSWORD
is wrong`), never by value.

## Rotation

Rotating the key breaks in-place updates for every existing install. Only do it for a confirmed
compromise or an expiring certificate; ship the new key as a new `applicationId` or with Android's
key rotation (APK Signature Scheme v3 lineage) after a dedicated ADR. Until then keep the same key.

## Compromise

1. Delete the environment secrets and the variable immediately (`gh secret delete --env`).
2. Do not delete releases or tags; mark affected releases as pre-release/yanked in their notes.
3. Generate a new key offline, publish a security advisory, follow the rotation ADR.

## Recovery of the CI copy

If the environment secrets are lost but the offline backup is intact: reinstall them with the
commands above and re-run the release workflow. No release data depends on the secrets.

## Related

[secrets.md](secrets.md) · [release-process.md](release-process.md) · [github-setup.md](github-setup.md)
