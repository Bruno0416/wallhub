# Design tools

Small, reproducible generators for everything in `design/` except the master
`brand/logos/symbol.svg`, which is approved and never regenerated. All paths are resolved
relative to the repository; no tool writes absolute paths into its output.

## Requirements

| Tool | Used by | Notes |
|---|---|---|
| Python 3.11+ (stdlib) | all `.py` | |
| fontTools | `brand_wordmark.py`, `brand_symbols.py`, `marketing_*.py` | In the repo venv: `.tools/venv/bin/python -m pip install fonttools` |
| `rsvg-convert` (librsvg) | most renders | |
| ImageMagick 7 (`magick`) | montages, GIF, previews | |
| Chromium or Chrome (headless) | `previews_build.sh`, logo-animation check | |
| logo-design skill scripts | `brand_export.sh` (favicon/ICO/web icons) | Set `LOGO_SKILL_DIR` to the skill folder; the script fails clearly if missing |

## Generators

| Area | Command | Writes |
|---|---|---|
| Logo family and exports | `design/tools/brand_export.sh` (runs `brand_wordmark.py`, `brand_symbols.py`, `brand_misuse.py`) | `brand/logos/*` except `symbol.svg`, `brand/exports/**` |
| Colour, type, tokens | `python3 design/tools/tokens_build.py` (`--check` in CI-style runs); ramps: `tokens_palette.py`; sheets: `tokens_overview.py`, `tokens_typography.py`; HCT maths: `tokens_hct.py` | `system/tokens/*`, `system/accessibility/contrast-report.md`, `system/typography/type-scale.*` |
| Shapes, patterns, wallpapers | `design/tools/graphics_render.sh` (runs `graphics_build.py`, `graphics_wallpapers.py`; library `graphics_lib.py`) | `brand/graphics/**`; full-resolution wallpapers to `build/design/wallpapers/` |
| Android identity | `python3 design/tools/android_build.py`, then `design/tools/android_render.sh` | `android/**` |
| Icon sheet | `design/tools/android_iconsheet.sh` | `system/iconography/icon-sheet.png` |
| Logo animation | `python3 design/tools/android_logo_anim.py` | `system/motion/logo-animation.*` |
| Marketing | `design/tools/marketing_render.sh` (runs `marketing_build.py`; library `marketing_lib.py`) | `marketing/**` |
| Store screenshots | `.tools/venv/bin/python design/tools/marketing_store.py` (real app captures; see `marketing/store/README.md`) | `marketing/store/**`, `build/design/store/` (incl. self-contained `svg/`) |
| Release graphic | `.tools/venv/bin/python design/tools/marketing_release.py --version vX.Y.Z --title "…"` | `build/design/releases/` |
| Components and product studies | `design/tools/system_render.sh` (library `system_lib.py`) | `system/components/**`, `system/product-studies/**` |
| Presentation sheets | `design/tools/previews_build.sh` (templates in `previews/`) | `previews/*.png` |
| Asset manifest | `python3 design/tools/manifest_build.py` (`--check` to verify) | `asset-manifest.json` |

## Order after a change

Tokens → logos → graphics → Android → marketing → system → previews → manifest. Each step
reads only the outputs of earlier steps, so running the whole chain is always safe.

## Rules

- The master is read, never written. Tools parse its path data and colours.
- Final SVGs contain no live `<text>` (outlined with fontTools), no `<image>` and no external
  references. Only store compositions (`marketing/store/source/*.svg`) link `<image>`, and only
  to their own captures in `source/screens/`. Intermediate SVGs that use text or filters are rendered to PNG and discarded.
- Colours come from `system/tokens/wallhub.tokens.json` (or the generated `colors-data.json`).
- Validate with `python3 scripts/validation/check_design_assets.py`.
