# Store screenshots

Screenshots for Google Play-style listings (Orion Store, GitHub Releases) and for the root README.
Seven 9:16 compositions. The real app, shown in a drawn phone, is the hero. The layout follows the
composition system of the owner's Folio gallery (badge, header band, phone, enlarged backdrop shape,
callout, day/night split), rebuilt with WallHub's palette, typeface, icons and captures. No Folio
file, text or capture is used.

| Path | Contents | Versioned |
|---|---|---|
| `source/<nn>-<name>.svg` | Editable masters: text as outlines, Fluent icons as paths, the captures **linked** from `source/screens/` | yes |
| `source/screens/*.png` | Device captures (1080×2400), never edited | yes |
| `1080x1920/*.png` | Store and README exports, sRGB, opaque, rendered by Chromium | yes |
| `build/design/store/svg/*.svg` | Self-contained SVGs: the capture bytes embedded as base64 | no (regenerate) |
| `build/design/store/webp/*.webp` | WebP exports, 1080×1920, quality 92 | no (regenerate) |
| `build/design/store/resvg/*.png` | Second-renderer check (resvg); the script prints the pixel difference | no (regenerate) |
| `build/design/store/contact-sheet.png` | The seven slides in a row | no (regenerate) |

Regenerate with `.tools/venv/bin/python design/tools/marketing_store.py` (fontTools, Chromium,
resvg, cwebp, ImageMagick 7). Copy, theme, shape, icon, capture, callout and credit of each slide
live in `SLIDES` and `SPLIT` in that script.

## System

- **Grid (1080×1920)**:
  - Badge: 120 px at top 96.
  - Header band: y 232–568. Headline: Plus Jakarta Sans SemiBold, 72/80. Subtitle: 40/54.
  - Phone: 586×1273 at y 584, 12 px bezel, screen radius 44, side buttons.
  - Callout: 840 px wide at y 1224, radius 40.
- **Backdrop**: the slide's badge shape, enlarged to 1700 px, turned 12° and shifted 90 px to one
  side, in one flat tonal colour.
- **Shapes**: Material 3 Expressive outlines in the spirit of `androidx.graphics.shapes`, one per
  slide: Cookie 9, Squircle, Clover 4, Arch, Sunny, Pentagon and Clover 8.
- **Badge**: Lavender `#B8A1FF` with a deep violet Fluent filled icon.
- **Themes**: light (`#F9F9FF`, backdrop `#E8DDFF`, Night text), dark (`#111318`) and AMOLED
  (`#000000`), alternating. Each capture uses the same theme as its slide.
- **Day and night (07)**: the same Explore screen captured in the light theme and in the dark theme
  with AMOLED on, at the same scroll position. It is shown as one phone split down the middle, with
  the canvas, backdrop and header split with it.
- **Credit line**: at the bottom of every slide, naming the source the wallpapers were found on.
- **Language**: English only; the store listing has no localized screenshot set yet.
- **Icon path data**: `design/tools/store_icons.json`, copied unchanged from Fluent System Icons
  (Microsoft, MIT).

| Slide | Theme | Capture |
|---|---|---|
| 01 Find your next wallpaper | light | Wallhaven, `mountains`, sorted by favourites |
| 02 One source at a time | dark | Alpha Coders, `nature` |
| 03 Search by colour | light | Wallhaven, `sunset` + `#FF9900`, General only, by favourites; callout from the search form |
| 04 Every detail, up close | dark | Viewer of an Alpha Coders result |
| 05 Save the full resolution | light | Viewer after saving a Wallhaven result |
| 06 Keep your favourites close | AMOLED | Library, Favourites |
| 07 Bright by day, black at night | split | Alpha Coders `nature`, light and AMOLED |

## Portability

The masters link their captures (`href="screens/…"`), so they stay small and editable. Opened away
from `source/` the link does not resolve; for anything viewed on its own use the PNG/WebP exports
or the self-contained SVGs in `build/design/store/svg/`.

## How the captures were made

- **App**: the 0.7.0 debug build (same UI code as the release build), on 14 December 2026, with the
  Wallhaven and Alpha Coders base URLs pointed at the local QA fixture server
  (`rust/crates/engine/examples/fixture_server.rs`) in gallery mode: `FIXTURE_GALLERY=<dir>` serves
  the 38 artworks listed in [`image-credits.json`](image-credits.json), cropped to 1080×1920, as one
  page of results. A query keeps the works with a tag it names, a colour those whose dominant
  colours are near it, and each work's author is shown as the uploader. Debug builds read the
  override from `files/debug-base-urls.json` (written with `adb shell run-as`); release builds
  never do.
- **Screens**: Explore home (1), Alpha Coders "forest" (2), "fantasy" with the cyan colour filter
  (3), a viewer and a download (4, 5), seven favourites from both sources on AMOLED (6) and
  "abstract" in light and AMOLED (7). Favourites, the download and the Alpha Coders fixture key
  were set on that emulator.
- **Device**: an emulator (API 37, 16 KB pages, 1080×2400, 420 dpi) with the SystemUI demo-mode
  status bar (09:41, full battery, full Wi-Fi, no notifications). No personal device or account was
  used.

## Rights

No provider content appears in these images. Wallhaven states that "all images remain property of
their original owners", and Alpha Coders that its images are "for private personal, non commercial
use", so their wallpapers cannot be used in promotional material. The works shown are digital
paintings, illustrations, 3D wallpapers and space images published under CC BY or CC BY-SA by their
authors (David Revoy and Pepper&Carrot, Blender Studio, GNOME and KDE wallpaper artists, ESA/Webb,
Wikimedia Commons artists); each slide's bottom line credits the works it shows, and
[`CREDITS.md`](CREDITS.md) lists them all. The provider names in the app bars are the app's real
UI; the works are not from those providers. The slides themselves are CC BY-SA 4.0.
