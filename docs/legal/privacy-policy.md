# WallHub Privacy Policy

Applies to WallHub 0.7.0. Last reviewed on 14 December 2026.

This is the repository copy of the policy shown in the app (About > Privacy policy). The app text
lives in `android/app/src/main/res/values{,-es}/strings_about.xml`; the two must say the same thing.
Every statement below is checked against the code. The sources are listed at the end.

## Overview

WallHub is a wallpaper browser for Android. It has no account, no server of its own, no advertising
and no analytics. The developer does not receive your searches, your library or your settings.

## What leaves your device

- Browsing and searching send requests to the provider you are exploring (Wallhaven or Alpha Coders).
  They contain your search terms and filters.
- Hidden tags are sent with your searches only to providers that exclude them on their side. For the
  others they are applied on the device.
- Previews and full images are downloaded from the provider's image servers.
- If you add your own API key, it is sent only to that provider, in a request header.
- As with any connection, providers and image servers can see:
  - your IP address,
  - the time of the request,
  - the app identifier and version (the User-Agent is `<applicationId>/<versionName> (Android)`).

  Their own privacy policies apply.
- Opening a source page or a link starts your browser, which then talks to that site directly.

## What stays on your device

- Favourites, collections and the list of your downloads.
- Search history, which you can turn off or clear in Settings, and saved searches and palettes.
- Hidden tags and every setting.
- An image cache with a size limit, which you can clear in Storage.

## API keys

Keys are encrypted with a key held by the Android Keystore. They are never written to the app's
database or to its logs.

## Saved wallpapers

Wallpapers you save go to `Pictures/WallHub` through Android's media store. Other apps with access to
your photos can read them, and they remain after you uninstall WallHub.

## Backup and diagnostics

Android cloud backup and device-to-device transfer are turned off. The manifest sets
`allowBackup="false"`, and the data extraction rules exclude every domain.

The app has no crash reporting and no analytics. Messages it writes to the system log leave out keys
and your library.

## Permissions

The app declares two permissions: `INTERNET` and `ACCESS_NETWORK_STATE`. Android grants both at
install. It requests no runtime permission, needs no storage permission to save through the media
store, and sends no notifications.

## Your choices

You can clear the cache and the search history at any time. Uninstalling the app deletes everything
it stores, except the wallpapers you saved to Pictures.

## Contact

Send questions about this policy to the developer, Bruno0416, through the developer profile linked
in About (<https://github.com/Bruno0416>).

## Sources checked

- `android/app/src/main/AndroidManifest.xml`: permissions, `allowBackup`, data extraction rules.
- `android/app/src/main/res/xml/`: backup and data extraction rules.
- `rust/crates/engine/src/infrastructure/` (HTTP client and User-Agent) and the provider adapters
  (`rust/crates/engine/src/data/providers/`).
- `android/app/src/main/java/io/github/bruno0416/app/core/platform/`: Keystore secret store and
  MediaStore saving.
- `.agents/rules/security.md` and `docs/engineering/observability.md`: no analytics, redacted logs.
