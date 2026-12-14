#!/bin/sh
# Regenerate the graphics SVGs (graphics_build.py) and rasterise PNGs.
#  - full-resolution wallpaper PNGs (1440x3200) -> build/design/wallpapers/ (gitignored)
#  - wallpapers-overview.png (all five side by side) -> design/brand/graphics/wallpapers/ (tracked)
#  - pattern tile PNGs (4x) and shapes-overview.png -> next to their SVGs (small, tracked)
# Needs: python3, rsvg-convert, magick.
set -eu
here=$(cd "$(dirname "$0")" && pwd)
repo=$(cd "$here/../.." && pwd)
gfx="$here/../brand/graphics"
full="$repo/build/design/wallpapers"
mkdir -p "$full"
python3 "$here/graphics_build.py"
for f in "$gfx"/wallpapers/*.svg; do
  n=$(basename "${f%.svg}")
  rsvg-convert -w 1440 -h 3200 "$f" -o "$full/$n.png"
done
tmp=$(mktemp -d)
for n in fan-bloom quiet-fan chromatic-burst amoled-orbits tide; do
  magick "$full/$n.png" -resize 360x800 "$tmp/$n.png"
done
magick "$tmp/fan-bloom.png" "$tmp/quiet-fan.png" "$tmp/chromatic-burst.png" "$tmp/amoled-orbits.png" "$tmp/tide.png" \
  -background '#0E1A2B' -splice 12x0 +append -gravity west -chop 12x0 -strip \
  "$gfx/wallpapers/wallpapers-overview.png"
rm -rf "$tmp"
for f in "$gfx"/patterns/*.svg; do
  rsvg-convert -z 4 "$f" -o "${f%.svg}.png"
done
rsvg-convert -w 1600 "$gfx/shapes/shapes-overview.svg" -o "$gfx/shapes/shapes-overview.png"
echo "graphics: done (full-res wallpapers in $full)"
