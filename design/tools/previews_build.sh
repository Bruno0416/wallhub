#!/usr/bin/env bash
# Render the presentation sheets in design/previews/ from the HTML templates in
# design/tools/previews/ (which reference the real assets in design/ by relative path).
# Usage: design/tools/previews_build.sh        (run from anywhere)
# Needs: chromium (or google-chrome) for headless screenshots, ImageMagick 7 (magick).
# The sheets are presentation material, not sources: regenerate them after asset changes.
set -euo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
root="$(cd "$here/../.." && pwd)"
out="$root/design/previews"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

browser="$(command -v chromium || command -v chromium-browser || command -v google-chrome || true)"
if [[ -z "$browser" ]]; then
  echo "previews_build: chromium/google-chrome not found" >&2
  exit 1
fi
command -v magick >/dev/null || { echo "previews_build: ImageMagick 7 (magick) not found" >&2; exit 1; }

mkdir -p "$out"
for name in identity-sheet android-overview; do
  "$browser" --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=1 \
    --allow-file-access-from-files --user-data-dir="$tmp/profile" \
    --window-size=1600,6000 --screenshot="$tmp/$name.png" \
    "file://$here/previews/$name.html" >/dev/null 2>&1
  # Cut the unused canvas below the footer, then restore a bottom margin.
  magick "$tmp/$name.png" -define trim:edges=south -trim +repage \
    -background "#F9F9FF" -gravity south -splice 0x24 -strip "$out/$name.png"
  echo "wrote design/previews/$name.png ($(magick identify -format '%wx%h' "$out/$name.png"))"
done
