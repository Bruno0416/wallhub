#!/usr/bin/env bash
# Regenerate every brand logo SVG and PNG export from the master design/brand/logos/symbol.svg.
# Usage: design/tools/brand_export.sh          (run from anywhere)
# Needs: repo venv (.tools/venv, fontTools), rsvg-convert, python3, the logo-design skill scripts
#        (override with LOGO_SKILL_DIR). Misuse sheet: brand_misuse.py (optional, needs ImageMagick).
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
PY="$ROOT/.tools/venv/bin/python"
SKILL="${LOGO_SKILL_DIR:-$HOME/.claude/plugins/cache/logo-design-skill/logo-design/1.4.5/skills/logo-design}"
LOGOS="$ROOT/design/brand/logos"
OUT="$ROOT/design/brand/exports"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
mkdir -p "$OUT/web"

"$PY" "$ROOT/design/tools/brand_wordmark.py"
"$PY" "$ROOT/design/tools/brand_symbols.py"

png() { # svg name width [height]
  rsvg-convert -w "$3" ${4:+-h "$4"} "$LOGOS/$1.svg" -o "$OUT/wallhub-$2-$3.png"
}
for n in 24 32 48 64 128 256 512 1024; do
  png symbol-transparent symbol-dark "$n" "$n"
  png symbol-light symbol-light "$n" "$n"
done
for n in 64 256 1024; do
  png symbol-mono-black symbol-mono-black "$n" "$n"
  png symbol-mono-white symbol-mono-white "$n" "$n"
  png symbol-grayscale symbol-grayscale "$n" "$n"
done
for n in 512 1024 2048; do
  png wordmark wordmark-light "$n"
  png wordmark-white wordmark-dark "$n"
done
for l in horizontal vertical; do
  for n in 512 1024; do
    png "lockup-$l-light" "lockup-$l-light" "$n"
    png "lockup-$l-dark" "lockup-$l-dark" "$n"
  done
done
for n in 512 1024; do
  png lockup-compact lockup-compact "$n"
  png lockup-mono-black lockup-mono-black "$n"
  png lockup-mono-white lockup-mono-white "$n"
done

"$PY" "$ROOT/design/tools/brand_misuse.py" 2>/dev/null

# Web icons: tile-based favicons (visible on any browser tab), mark-on-night icons for the rest.
"$PY" "$ROOT/design/tools/brand_symbols.py" --tile "$TMP/tile.svg"
python3 "$SKILL/scripts/export_variants.py" "$LOGOS/symbol-transparent.svg" --name wallhub --title "WallHub" \
  --web-icons --icon-bg "#0E1A2B" --icon-fg keep --icon-scale 0.62 --out-dir "$TMP/icons" --only favicon >/dev/null
mkdir -p "$TMP/fav"
python3 "$SKILL/scripts/export_variants.py" "$TMP/tile.svg" --name wallhub --title "WallHub" \
  --web-icons --icon-bg "#0E1A2B" --out-dir "$TMP/fav" --only favicon >/dev/null
cp "$TMP/icons/"{apple-touch-icon,icon-192,icon-512,maskable-512}.png "$TMP/icons/site.webmanifest" "$OUT/web/"
cp "$TMP/fav/"favicon* "$OUT/web/"
cp "$TMP/icons/head-snippet.html" "$OUT/web/"
# Test sheet (light symbol + horizontal lockup): size ladder, pixel test, one-colour, reversed, backgrounds.
python3 "$SKILL/scripts/preview_sheet.py" "$LOGOS/symbol-light.svg" "$LOGOS/lockup-horizontal-light.svg" -o "$TMP/sheet.html" >/dev/null
python3 "$SKILL/scripts/render_png.py" "$TMP/sheet.html" -o "$OUT/wallhub-logo-test-sheet.png" --width 1400 --height 2200 >/dev/null
echo "exports written to $OUT"
