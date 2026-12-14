# Android identity assets

Everything here derives from the master [`design/brand/logos/symbol.svg`](../brand/logos/symbol.svg) (read-only). Generate with
`python3 design/tools/android_build.py` (vector sources) then `design/tools/android_render.sh` (PNG previews and the store icon).

Specs relied on (checked 2026-12-10): Android adaptive icons (108 x 108 dp layers, 66 dp never-clipped safe zone, visible
72 dp viewport masked by the OEM, optional single `monochrome` layer for themed icons, vectors preferred), the Android 12+ splash
screen page, and the Google Play icon specifications (512 x 512 px, 32-bit PNG, sRGB, at most 1024 KB, full square: Play applies
its own rounded mask, radius 30 percent of the icon size, and its own shadow; no mask or shadow in the artwork).

## Contents

| Folder | Files | Purpose |
|---|---|---|
| `adaptive-icon/` | `ic_launcher_{foreground,background,monochrome}.svg` and `.xml`, `ic_launcher.xml`, `ic_launcher_composite.png`, `ic_launcher_keylines.png` | The launcher icon. **To be copied into `app/android/app/src/main/res/` in v0.1.0** (`.xml` layers to `drawable/`, `ic_launcher.xml` to `mipmap-anydpi/`). Reference resources, not an Android project. |
| `legacy-icons/` | `README.md` only | Decision: no bitmap launcher icons are needed at minSdk 29. |
| `distribution/` | `play_store_icon_512.png`, `symbol_transparent_1024.png` | Play listing icon; transparent symbol for documentation. |
| `splash/` | `splash.md`, `res/`, previews | Splash specification (the launch fan), generated splash colours and previews. |
| `previews/` | masks, launcher light/dark, themed icons, small sizes | Evidence of how the icon behaves. |

## Layer decisions

- **Foreground**: the master's `foreground` group, verbatim. Max radius 31.9 dp, inside the 66 dp safe circle (radius 33). No mask
  baked in. Hub white, swatches in brand colours.
- **Background**: flat `brand.night` #0E1A2B, 108 x 108, in the main icon. (The master's `<rect>` has no `width`/`height`, so
  SVG 1.1 renderers such as librsvg draw it as nothing; the derived background layer gives it the explicit size. The master was
  not touched. Worth fixing in the master by its owner.)
- **Monochrome** (themed icon, Android 13+): the same geometry in a single colour, alpha only (fill `#000000` in SVG,
  `#FF000000` in the VectorDrawable; the system tints it). Recognition holds because the design depends on shape and the
  constant gaps, not on colour: the four wedges stay separate and the hub dot sits clear of the fan (see
  `previews/themed-icons.png`, three hues, light and dark). No extra knock-out was needed.
- **VectorDrawable**: path data is copied verbatim, including the `A` arc commands (supported by VectorDrawable `pathData`).
  The hub circle becomes two arcs because VectorDrawable has no `<circle>`. `xmllint` confirms well-formed XML; not yet compiled
  by AAPT2 (no Android project exists), which is a v0.1.0 check.
- **Manifest**: `ic_launcher.xml` has background, foreground and monochrome. No `roundIcon`.

## Previews and findings

- `previews/masks.png`: circle, squircle (superellipse n = 4), rounded square, teardrop on the 72 dp viewport. The symbol
  clears all four masks.
- `previews/launcher-light.png`, `launcher-dark.png`: synthetic original wallpapers and placeholder neighbours; the Night tile
  holds on light and dark wallpapers.
- `previews/themed-icons.png`: monochrome layer tinted lavender, green and orange, light and dark plates.
- `previews/small-sizes.png`: 24, 32, 36, 40, 48 dp rendered from the vectors at 1:1 and 4x. The four wedges remain separate down to
  36 dp; at 24 dp the gaps are about one pixel and the fan reads as a single shape, with the hub still visible. 24 dp is only used
  in notification-like contexts that need a monochrome glyph anyway (not provided in v0.1.0; WallHub has no persistent
  services).
- **Moving / parallax**: launchers move the foreground and background layers independently (up to roughly 18 dp each way, inside
  the 108 dp canvas) when the user drags or on some wallpaper-parallax launchers. The symbol is inside the safe zone, so it is
  never clipped, but the white hub may drift against the fan's Night edge by a few dp: nothing aligns to the background, so
  there is no seam to expose. Not testable on a device from here.

## Distribution icon

`play_store_icon_512.png`: the 72 dp launcher viewport of background + foreground, rendered to 512 x 512, sRGB, full square,
no mask, no shadow, 32-bit PNG (RGBA, fully opaque). Using the launcher viewport keeps the store icon in the same proportions
users see on the home screen; the symbol's farthest extent is 89 percent of the half-width, well inside Play's 30 percent corner
rounding. `symbol_transparent_1024.png` is the foreground only, transparent, on the same 72 dp viewport.
