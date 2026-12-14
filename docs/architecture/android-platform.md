# Android platform adapters

Package `io.github.bruno0416.app.core.platform`. Thin adapters over Android APIs that the data
layers consume through interfaces (fakeable in unit tests). No business rules, no engine calls.
Failures that the engine would classify surface as `PlatformException(kind: ErrorKind, code)`; the
message is a fixed code, never a path, URI or secret.

## Permissions

Only `INTERNET` and `ACCESS_NETWORK_STATE` (declared in the manifest). No storage permission:
`minSdk = 29` uses scoped storage and the app only touches files it created.

## Adapters

| Adapter | Interface | Notes |
|---|---|---|
| MediaStore publishing | `MediaStorePublisher` / `AndroidMediaStorePublisher(context, folder)` | `folder` = `BuildConfig.PRODUCT_NAME`, injected by the composition root. |
| Secrets | `SecretStore` / `KeystoreSecretStore(context, legacy?)` | AES-256-GCM, AndroidKeyStore. |
| Connectivity | `ConnectivityMonitor` / `AndroidConnectivityMonitor` | `state`, `isOnline`, `isUnmetered`, `current()`. |
| Language | `LocaleController` / `AndroidLocaleController` | one `apply(activity, tag)`; `LocaleController.wrap(base)` for `attachBaseContext`. |
| Screen | `ScreenSpecProvider` / `AndroidScreenSpecProvider` | `screenSpec(): ScreenSpec`, `density()`. |
| Links | `ExternalLinks`, `ClipboardHelper` (+ `Android*`) | http(s) only. |

### MediaStorePublisher

Port of the Flutter `MediaStoreAdapter`. `publish(tempFile, displayName, mime)` inserts a row in
`Pictures/<folder>` with `IS_PENDING = 1`, copies the bytes as-is (64 KiB buffer), then clears
`IS_PENDING`. On any failure the pending row is deleted, so no partial file remains and other apps
never see one. Returns the content Uri string. `exists(uri)` is a query (pending or deleted rows
yield false). `openIntent`/`open` build an `ACTION_VIEW` chooser with a read grant and
`FLAG_ACTIVITY_NEW_TASK`; `open` returns false instead of throwing when no app handles it.

`delete(uri)` returns `DeleteResult`: `Deleted`, `NotFound`, `NeedsUserConsent(intentSender)` or
`Denied`. A file the app owns is deleted silently. For a file it does not own (reinstall, ownership
lost) API 29 throws `RecoverableSecurityException` (mapped to `NeedsUserConsent` with the system
action), API 30+ uses `MediaStore.createDeleteRequest`. The presentation layer launches the
IntentSender; nothing crashes. Failure mapping: `ENOSPC` anywhere in the cause chain gives
`ErrorKind.InsufficientSpace`; other IO errors `StorageFailure`; invalid name or non-image mime
`InvalidInput`.

### SecretStore

- Key: `AES/GCM/NoPadding`, 256 bit, alias `secret_store_aes_v1`, non-exportable, generated lazily.
- Records: private SharedPreferences `secret_store` (`MODE_PRIVATE`), entry `secret.<id>` =
  `v1:<b64 iv>:<b64 ciphertext+tag>`. The provider id is bound as AAD, so a record cannot be moved
  to another id.
- Keystore invalidation (key lost after restore, OS update, lock reset) or a corrupt or tampered
  record: `get` returns null and clears the unusable entries (all of them when the key itself is
  gone); the next `set` creates a fresh key. The UI treats it as "no key set".
- `toString` is redacted; values and ids are never logged or put in exception messages.
- Threading: all calls run on `Dispatchers.IO` and are serialised by one lock.
- `android:allowBackup="false"` plus `data_extraction_rules` keep the ciphertext out of backups.

### Flutter secret migration (outcome: implemented, best effort)

The Flutter app (`flutter_secure_storage` 11.2.0, default options, key `credential.<providerId>`)
does not use EncryptedSharedPreferences or Tink. Its layout (verified against the plugin source) is
readable with platform APIs only, because the native app keeps the same applicationId and so the
same private files and Keystore entries:

- data prefs `FlutterSecureStorage`, entry `VGhpcyBpcyB0aGUgcHJlZml4IGZvciBhIHNlY3VyZSBzdG9yYWdlCg_credential.<id>` =
  Base64(iv(12) + AES-128-GCM ciphertext+tag)
- wrapped AES key: prefs `FlutterSecureKeyStorage`, entry `AESVGhpcyBpcyB0aGUga2V5IGZvciBhIHNlY3VyZSBzdG9yYWdlIEFFUyBLZXkK`,
  RSA-OAEP (SHA-256, MGF1-SHA1) wrapped with the Keystore RSA key `<packageName>.FlutterSecureStoragePluginKeyOAEP`.

`FlutterSecureStorageLegacySource` implements this. `KeystoreSecretStore.get(id)` falls back to it
when the native store has no entry: it decrypts, writes the secret into the native store, and
removes the legacy entry (the legacy wrapped key and RSA key are left; they are inert). Any
deviation (algorithm markers other than the defaults, missing key, decrypt error, a `.review`
package that never had Flutter data) returns null: the user re-enters the key. Verified by an
instrumented test that recreates the plugin's exact storage layout. The composition root passes
`FlutterSecureStorageLegacySource(context)` once; it can be removed after a few releases.

### ConnectivityMonitor

`registerDefaultNetworkCallback` inside a `callbackFlow` (registered on collection, unregistered on
cancellation). `online` requires `NET_CAPABILITY_INTERNET` and `NET_CAPABILITY_VALIDATED`;
`unmetered` additionally `NET_CAPABILITY_NOT_METERED`. The engine has no "Wi-Fi only"
preference today (`Preferences` has theme, locale, density, search history, duplicate policy,
dynamic colour), so only the capability is exposed. Emits the current snapshot first, then
distinct changes.

### LocaleController

Supported: `en`, `es` (`LocaleController.normalize` maps any BCP 47 tag, for example `es-MX`, to
those or null = follow the system; `resources.properties` declares `unqualifiedResLocale=en-US`).

- API 33+: `LocaleManager.setApplicationLocales` (system per-app language; the framework recreates
  the activity). `wrap` is the identity.
- API 29-32 (no AppCompat): the normalised tag is mirrored in private prefs `locale_override`
  (needed because `attachBaseContext` runs before the engine can be read). `apply` stores it and
  calls `activity.recreate()` only when it changed; `wrap(base)` returns a
  `createConfigurationContext` with that locale. The Application context keeps the system locale
  on 29-32, so strings shown to the user must be resolved from the Activity context
  (`LocalContext` in Compose).
- `effectiveLocale(context)` reads the context configuration.

MainActivity wiring: `attachBaseContext(LocaleController.wrap(base))` and
`localeController.apply(this, preferences.locale)` when the preference loads or changes. The engine
`Preferences.locale` stays the source of truth; the prefs mirror only serves API 29-32 start-up.

### ScreenSpecProvider

Real display size via `WindowManager.maximumWindowMetrics` (API 30+) or `Display.getRealMetrics`
(API 29), normalised to portrait (`width <= height`) so rotation never changes fit results. Returns
the model `ScreenSpec(widthPx, heightPx)`.

### ExternalLinks and ClipboardHelper

`ExternalLinks.open(url)` accepts only absolute http(s) URLs with a host and returns false on
rejection or `ActivityNotFoundException`. `ClipboardHelper.copy` sets a plain-text clip; on API 33+
it sets `ClipDescription.EXTRA_IS_SENSITIVE = false` (links are public). Android 13+ shows its own
copy confirmation; earlier versions need a snackbar from the UI.

## Tests

- JVM: `core/platform/PlatformLogicTest` (record encoding, failure classification, network state,
  locale normalisation, portrait normalisation, URL validation).
- Instrumented (`androidTest`): `MediaStorePublisherTest` (publish, exists, byte equality, identical re-publish reuses the row, not
  pending afterwards, delete, delete again, pending rows hidden, typed failures, view intent) and
  `SecretStoreTest` (round trip, absent, overwrite, persistence across instances, no plaintext,
  lost key, corrupt record, id binding, Flutter import).
