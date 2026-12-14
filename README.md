<picture>
  <source media="(prefers-color-scheme: dark)" srcset="design/marketing/github/banner-dark.png">
  <source media="(prefers-color-scheme: light)" srcset="design/marketing/github/banner-light.png">
  <img alt="WallHub: find your next favorite wallpaper." src="design/marketing/github/banner-light.png" width="100%">
</picture>

# WallHub

**Find your next favorite wallpaper.**

WallHub is an Android app for discovering, searching, collecting and downloading wallpapers from
independent sources. Pick a source, browse what it offers, keep what you love in a library that
lives on your phone, and save the originals to your gallery. No account, no ads, no tracking.

## Download

**[Download WallHub 0.7.0 (APK)](https://github.com/Bruno0416/wallhub/releases/download/v0.7.0/wallhub-0.7.0.apk)**
· [release notes and checksums](https://github.com/Bruno0416/wallhub/releases/tag/v0.7.0)

Android 10 (API 29) or newer, 64-bit ARM or x86. Open the downloaded file on your phone and allow
your browser or file manager to install apps when Android asks. Updates are published on
[GitHub Releases](https://github.com/Bruno0416/wallhub/releases); store listings will follow.

To check the download, compare its SHA-256 with `SHA256SUMS` in the release and its signing
certificate with this fingerprint (`apksigner verify --print-certs wallhub-0.7.0.apk`):

```text
SHA-256: 90:6C:28:AF:36:B1:86:12:AE:C0:F2:DB:97:C1:AB:17:E0:82:4C:7F:BA:2D:8D:B4:B6:E2:48:AE:38:ED:0A:EF
```

Earlier review builds (`io.github.bruno0416.wallhub.review`) are a separate app signed with another
key: they do not update to this release, and both can stay installed side by side.

## Screenshots

| | | | |
|---|---|---|---|
| ![Find your next wallpaper: the Explore home feed, light theme](design/marketing/store/1080x1920/01-intro.png) | ![One source at a time: Alpha Coders results for forest, dark theme](design/marketing/store/1080x1920/02-discover.png) | ![Search by colour: results for fantasy filtered by cyan, with the colour picker enlarged](design/marketing/store/1080x1920/03-colour.png) | ![Every detail, up close: the full-screen viewer](design/marketing/store/1080x1920/04-viewer.png) |
| ![Save the full resolution: the viewer after saving a wallpaper to the gallery](design/marketing/store/1080x1920/05-save.png) | ![Keep your favourites close: favourites in the library with the AMOLED theme, each labelled with its source](design/marketing/store/1080x1920/06-library.png) | ![Bright by day, black at night: the same Explore screen split between the light theme and pure black AMOLED](design/marketing/store/1080x1920/07-appearance.png) | |

The app UI is real. The artworks are openly licensed (CC BY and CC BY-SA) paintings,
illustrations, 3D wallpapers and space images by David Revoy, Blender Studio, GNOME and KDE artists,
ESA/Webb and others, served to the app by a local test server for these screenshots; they are not
provider content ([credits and licences](design/marketing/store/CREDITS.md)). In the app you browse
each source's own catalogue, and every wallpaper belongs to its author.

## Features

- **Explore** an endless feed with quick filters on the home screen: sort, orientation, minimum
  size and colour, plus phone or desktop wallpapers on Alpha Coders.
- **Portrait first:** feeds show phone-shaped wallpapers by default; choose landscape, square, any
  or "fit my screen" in Settings.
- **Search** with tag suggestions, saved searches, categories and advanced filters. Only the
  controls the active source really supports are shown.
- **Search by colour or palette:** pick one colour or up to five, save the palettes you like, or
  start from the colours of the wallpaper you are looking at.
- **Viewer** with the full-resolution original, smooth zoom that stays light on memory, tappable
  tags and colours, similar wallpapers and a fit check for your screen.
- **Favourites, collections and downloads** in one local library. Every item keeps the source it
  came from, its credits and a link back.
- **Downloads** go to your gallery (`Pictures/`) through MediaStore, with progress, retry and
  verification. No storage permission is needed.
- **Fair to creators:** wallpapers are saved only where the source allows it, always with their
  credits.
- **Light, dark and Material You** themes (device colours on Android 12+), an optional pure black
  **AMOLED** background for the dark theme, Material 3 Expressive motion and predictive back.
- **Quick search:** tap Explore again to open the search field, or to leave a search and return to
  the source's home feed.
- **English and Spanish.**

## Sources

WallHub explores one source at a time; results from different sources are never mixed.

| Source | Access | Notes |
|---|---|---|
| [Wallhaven](https://wallhaven.cc/) | Open; an API key is optional ([account settings](https://wallhaven.cc/settings/account)) | With your key, searches follow your account's browsing settings |
| [Alpha Coders](https://alphacoders.com/) | Needs your own free personal API key ([api.alphacoders.com](https://api.alphacoders.com/)) | Phone and desktop catalogues; 30 requests a minute and 500 a day, and WallHub shows what is left |

WallHub is not affiliated with, endorsed by or sponsored by either service. It uses their official
APIs within their limits and terms, and every wallpaper belongs to its author or rights holder.
Wallpapers you save are for your own personal use; Alpha Coders states that its images are "for
private personal, non commercial use".

## Privacy

- No WallHub account, no WallHub server, no cloud sync, no analytics, no ads.
- Your library (favourites, collections, download records, search history) is stored only on the
  device.
- API keys are yours. Each one is entered by you, kept in Android Keystore-backed storage and sent
  only to its own source's API. Keys are never logged, written to the database or sent to image
  servers, and no shared key ships inside the app.
- Permissions: `INTERNET` and `ACCESS_NETWORK_STATE` only.
- The full policy is in the app (About > Privacy policy) and in
  [docs/legal/privacy-policy.md](docs/legal/privacy-policy.md). About > Open-source licences lists
  every bundled component with its licence text.

## FAQ

**Why one source at a time?** Each source has its own filters, limits and terms. Keeping them
apart means every control you see really works for the source you are browsing.

**Does WallHub set my wallpaper?** No. It saves the original to your gallery; set it from your
gallery or launcher.

**Where are my favourites stored?** On your phone only. Uninstalling the app removes them.

**Do I need an API key?** Not for Wallhaven. Alpha Coders gives free personal keys on its website;
its personal keys cover personal use and open-source projects such as WallHub.

**Which Android versions are supported?** Android 10 (API 29) or newer; Material You colours need
Android 12.

## Build from source

The Fluent Icons and motion libraries are git submodules under `external/`
([library integration](docs/architecture/library-integration.md)); clone with them:

```sh
git clone --recurse-submodules https://github.com/Bruno0416/wallhub.git
# or, in an existing clone:
git submodule update --init --recursive
```

You need a JDK 21, the Android SDK and NDK, and a Rust toolchain with the Android targets. The
exact versions, commands and checks are in
[`docs/engineering/build-and-test.md`](docs/engineering/build-and-test.md).

| Area | Choice |
|---|---|
| UI | Kotlin, Jetpack Compose, Material 3 Expressive |
| Core | Rust engine: sources, pagination, cache, downloads, SQLite, colour maths |
| Bridge | JNI with JSON envelopes ([ADR-0024](docs/architecture/decisions/0024-kotlin-rust-jni-bridge.md)) |

## Contributing

Start with [`CONTRIBUTING.md`](CONTRIBUTING.md) (setup, branches, commits, local checks).
Contributor and coding-agent rules are in [`AGENTS.md`](AGENTS.md) and
[`.agents/`](.agents/README.md); product, architecture and release documents are in
[`docs/`](docs/README.md), and the brand in [`design/`](design/README.md).

## Credits

- Fluent System Icons (Microsoft, MIT) through the Fluent Icons library
  (`external/fluent-icons-compose`); Google Sans Flex (SIL OFL 1.1). Full
  list: [`docs/engineering/dependencies.md`](docs/engineering/dependencies.md).
- Earlier review builds also offered CalyxOS Wallpapers, NASA SVS, Wallpapers.com, ArtPexels and
  NexWall. Wallpapers you saved from them stay in your library with their credits, licence and
  source link; NASA SVS imagery is public domain, courtesy of NASA SVS, and WallHub is not endorsed
  by NASA.

## Licence

WallHub is free software: you can redistribute it and/or modify it under the terms of the
[GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). It comes with no warranty.
Every release links the exact tag it was built from and attaches a complete source archive,
submodules included.

The two libraries it is built with are separate projects under the
[Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0):
[fluent-icons-compose](https://github.com/Bruno0416/fluent-icons-compose) (its Fluent icon geometry
stays under Microsoft's MIT licence) and
[expressive-motion-compose](https://github.com/Bruno0416/expressive-motion-compose). Third-party
components keep their own licences; the app lists each one with its full text under About >
Open-source licences, generated from [`android/licenses/`](android/licenses/).
