# Secrets, variables and environments

Names, scopes and consumers of every credential the automation uses. No values are ever documented.
Setup commands: [github-setup.md](github-setup.md). Signing details:
[android-signing.md](android-signing.md).

## Inventory

| Name | Kind | Where | Restricted to | Used by | Purpose |
|---|---|---|---|---|---|
| `WALLHUB_APP_CLIENT_ID` | variable (a secret also works) | environment `automation` | branches `candidate`, `main` | `ci.yml` job `promote`, `release-prepare.yml` | GitHub App client id |
| `WALLHUB_APP_PRIVATE_KEY` | secret | environment `automation` | branches `candidate`, `main` | same | App private key (PEM) |
| `ANDROID_KEYSTORE_BASE64` | secret | environment `release-signing` | branches `candidate`, `main` | `android-package.yml` job `package-signed` | base64 of the release keystore |
| `ANDROID_KEYSTORE_PASSWORD` | secret | environment `release-signing` | same | same | keystore password |
| `ANDROID_KEY_ALIAS` | secret | environment `release-signing` | same | same | key alias |
| `ANDROID_KEY_PASSWORD` | secret | environment `release-signing` | same | same | key password |
| `ANDROID_SIGNING_CERT_SHA256` | repository variable | repository | n/a (public) | package + verification | pinned signer certificate fingerprint |
| `GITHUB_TOKEN` | automatic | workflow | per-job `permissions:` | all | read-only everywhere except `publish` (`contents: write`) |

Repository-level secrets: **none**. A secret reachable from the repository scope would be reachable
from any workflow.

## Exposure rules

- Pull requests never get secrets: `ci.yml` PR runs reference no environment, `promotion.yml` has no
  secrets, `package-unsigned` has no environment. Fork PRs are not part of the model.
- Environment branch policy limits secret access to `candidate` and `main` refs (deployment branch
  policy). Environments on private repositories require a paid plan (verified by use on the owner's
  other private repository; re-check on this one with the commands in
  [github-setup.md](github-setup.md#5-environments-api-for-creation-owner-for-secrets)).
- Secrets enter steps only through the `env:` (or `with:`) of the single step that needs them: never
  job-level or workflow-level `env:`, never `secrets: inherit` (a called job declaring an `environment:`
  reads that environment's secrets itself; `check_workflows.py` enforces both). The composite
  `build-apk` receives the keystore secrets as inputs and maps them per step (check/materialize get all
  four, the signed Gradle build gets password, alias and key password plus the materialized path). They are never
  arguments, never echoed, and the keystore file lives in `$RUNNER_TEMP` with mode 0600 and is wiped
  by an `always()` step.
- The App token is minted per job with `permission-*` down-scoping and revoked at job end by the
  action.
- Test fixtures use disposable keystores generated with `keytool` at test time; token-shaped strings
  in tests are assembled at runtime so the scanner needs no exceptions (one allowlisted file holds a
  deliberate negative example, see `scripts/validation/secrets-allowlist.txt`).

## Rotation

| Credential | When | How |
|---|---|---|
| App private key | yearly, or on suspicion | Generate a new key in the App settings, `gh secret set WALLHUB_APP_PRIVATE_KEY --env automation`, delete the old key in the App settings |
| Keystore | never (see [android-signing.md](android-signing.md#rotation)) | n/a |
| Passwords | on suspicion | cannot change without re-creating the keystore entry; treat as key compromise |

## Related

[github-setup.md](github-setup.md) · [ci-cd.md](ci-cd.md)
