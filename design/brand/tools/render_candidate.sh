#!/usr/bin/env bash
# Render the standard preview set for one logo candidate, so every candidate is presented
# identically (same backgrounds, masks, sizes and scale).
#
# Usage: design/brand/tools/render_candidate.sh <candidate-dir>
# Input : <dir>/symbol.svg       full-colour adaptive icon, viewBox 0 0 108 108
#                                (groups id="background" and id="foreground")
#         <dir>/symbol-mono.svg  monochrome themed-icon layer, viewBox 0 0 108 108, transparent
# Output: preview.png light.png dark.png small-sizes.png android-preview.png grayscale.png
#         keylines.png (108 canvas with the 72 dp viewport and the 66 dp safe-zone circle)
# Launchers show only the central 72 x 72 dp of the 108 dp canvas and then apply their mask,
# so every icon render below crops that viewport first (adaptive-icon behaviour).
# Tools : rsvg-convert (librsvg) and ImageMagick 7 (`magick`).
set -euo pipefail

dir="${1:?candidate directory required}"
sym="$dir/symbol.svg"
mono="$dir/symbol-mono.svg"
for f in "$sym" "$mono"; do [ -f "$f" ] || { echo "missing $f" >&2; exit 1; }; done
command -v rsvg-convert >/dev/null || { echo "rsvg-convert not found" >&2; exit 1; }
command -v magick >/dev/null || { echo "magick (ImageMagick 7) not found" >&2; exit 1; }

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

render() { rsvg-convert -w "$2" -h "$2" "$1" -o "$3"; }
# Render the visible 72 dp viewport of a 108 dp adaptive-icon layer at $2 px.
render_viewport() {
  local big
  big=$(( $2 * 108 / 72 ))
  rsvg-convert -w "$big" -h "$big" "$1" -o "$3.big.png"
  magick "$3.big.png" -gravity center -crop "${2}x${2}+0+0" +repage "$3"
  rm -f "$3.big.png"
}

# Foreground-only SVG (background group hidden) for the transparent preview.
python3 - "$sym" "$tmp/fg.svg" <<'PY'
import re, sys
src = open(sys.argv[1], encoding="utf-8").read()
out = re.sub(r'(<g\b[^>]*\bid="background")', r'\1 display="none"', src, count=1)
open(sys.argv[2], "w", encoding="utf-8").write(out)
PY

# Masks on the 72 dp viewport at 1024 px.
S=1024
magick -size ${S}x${S} xc:none -fill white -draw "circle $((S/2)),$((S/2)) $((S/2)),0" "$tmp/m_circle.png"
magick -size ${S}x${S} xc:none -fill white -draw "roundrectangle 0,0 $((S-1)),$((S-1)) $((S*18/100)),$((S*18/100))" "$tmp/m_round.png"
python3 - "$tmp/squircle.svg" "$S" <<'PY'
import math, sys
path, s = sys.argv[1], int(sys.argv[2])
n, r, c = 4.0, s / 2, s / 2
pts = []
for i in range(720):
    t = 2 * math.pi * i / 720
    ct, st = math.cos(t), math.sin(t)
    x = c + r * math.copysign(abs(ct) ** (2 / n), ct)
    y = c + r * math.copysign(abs(st) ** (2 / n), st)
    pts.append(f"{x:.2f},{y:.2f}")
open(path, "w").write(f'<svg xmlns="http://www.w3.org/2000/svg" width="{s}" height="{s}">'
                      f'<polygon points="{" ".join(pts)}" fill="white"/></svg>')
PY
rsvg-convert "$tmp/squircle.svg" -o "$tmp/m_squircle.png"

render_viewport "$sym" $S "$tmp/full.png"
for m in circle round squircle; do
  magick "$tmp/full.png" "$tmp/m_$m.png" -compose CopyOpacity -composite "$tmp/icon_$m.png"
done

# Themed icon: mono layer tinted on a tonal circle (light and dark scheme).
render_viewport "$mono" $S "$tmp/mono.png"
themed() { # $1 bg colour, $2 tint colour, $3 out
  magick "$tmp/mono.png" -fill "$2" -colorize 100 "$tmp/tint.png"
  magick -size ${S}x${S} xc:"$1" "$tmp/tint.png" -compose Over -composite \
    "$tmp/m_circle.png" -compose CopyOpacity -composite "$3"
}
themed "#DCE3F5" "#1F3A6B" "$tmp/themed_light.png"
themed "#1F2A3D" "#C9D7F2" "$tmp/themed_dark.png"

# Wallpaper-like backgrounds (neutral synthetic gradients, no third-party imagery).
W=1400; H=900
magick -size ${W}x${H} gradient:"#2B3A55-#C97B63" -rotate 0 "$tmp/wp1.png"
magick -size ${W}x${H} gradient:"#E9E4D8-#7FA7A1" "$tmp/wp2.png"

place_row() { # $1 bg, $2 out — circle, rounded, squircle, themed (light+dark)
  local row="$tmp/row_$RANDOM.png" sz=200 gap=60 x=70 y
  y=$(( (H-sz)/2 ))
  cp "$1" "$row"
  for icon in icon_circle icon_round icon_squircle themed_light themed_dark; do
    magick "$row" \( "$tmp/$icon.png" -resize ${sz}x${sz} \) -geometry +${x}+${y} -compose Over -composite "$row"
    x=$((x+sz+gap))
  done
  mv "$row" "$2"
}
place_row "$tmp/wp1.png" "$tmp/sheet_a.png"
place_row "$tmp/wp2.png" "$tmp/sheet_b.png"
magick "$tmp/sheet_a.png" "$tmp/sheet_b.png" -append \
  -gravity north -background "#FFFFFF" -splice 0x70 -font DejaVu-Sans -pointsize 30 -fill "#222222" \
  -annotate +0+18 "circle · rounded square · squircle · themed light · themed dark" \
  "$dir/android-preview.png"

# Transparent high-resolution preview of the symbol (foreground only).
render "$tmp/fg.svg" 2048 "$dir/preview.png"

# Light and dark surfaces: full icon (circle mask) + bare foreground, same optical size.
surface() { # $1 colour, $2 out
  magick -size 1600x900 xc:"$1" \
    \( "$tmp/icon_circle.png" -resize 560x560 \) -geometry +180+170 -compose Over -composite \
    \( "$dir/preview.png" -resize 700x700 \) -geometry +800+100 -compose Over -composite "$2"
}
surface "#F4F3EF" "$dir/light.png"
surface "#141518" "$dir/dark.png"

# Small sizes: rendered directly from the SVG at each size (not downscaled), shown at 1:1,
# plus a 4x nearest-neighbour row of the four smallest sizes for pixel inspection.
cell() { # $1 size, $2 cell width, $3 cell height, $4 out
  render_viewport "$sym" "$1" "$tmp/s_$1.png"
  magick "$tmp/s_$1.png" \( "$tmp/m_circle.png" -resize "$1x$1" \) -compose CopyOpacity -composite "$tmp/sc_$1.png"
  magick -size "$2x$3" xc:"#ECECEC" "$tmp/sc_$1.png" -gravity center -geometry +0-20 -compose Over -composite \
    -gravity south -font DejaVu-Sans -pointsize 24 -fill "#333333" -annotate +0+12 "$1px" "$4"
}
row1=(); for z in 16 24 32 48 64 96; do cell "$z" 300 200 "$tmp/c_$z.png"; row1+=("$tmp/c_$z.png"); done
cell 192 600 300 "$tmp/c_192.png"; cell 512 1200 600 "$tmp/c_512.png"
magick "${row1[@]}" +append "$tmp/r1.png"
magick "$tmp/c_192.png" \( "$tmp/c_512.png" \) -background "#ECECEC" -gravity center +append "$tmp/r2.png"
zoom=()
for z in 16 24 32 48; do magick "$tmp/sc_$z.png" -filter point -resize 400% -background "#ECECEC" -gravity center -extent 230x240 "$tmp/z_$z.png"; zoom+=("$tmp/z_$z.png"); done
magick "${zoom[@]}" +append -gravity center -background "#ECECEC" -extent 1800x260 \
  -gravity northwest -font DejaVu-Sans -pointsize 22 -fill "#333333" -annotate +12+8 "16/24/32/48 px at 4x" "$tmp/r3.png"
magick "$tmp/r1.png" "$tmp/r2.png" "$tmp/r3.png" -background "#ECECEC" -gravity center -append "$dir/small-sizes.png"

# Grayscale check.
magick \( "$tmp/icon_circle.png" -colorspace Gray -resize 512x512 \) \( "$tmp/icon_squircle.png" -colorspace Gray -resize 512x512 \) \
  +append -background "#FFFFFF" -alpha remove "$dir/grayscale.png"

# Keylines: full 108 canvas, 72 dp viewport square and 66 dp safe-zone circle (dashed).
python3 - "$sym" "$tmp/keylines.svg" <<'PY'
import sys
src = open(sys.argv[1], encoding="utf-8").read()
overlay = ('<rect x="18" y="18" width="72" height="72" fill="none" stroke="#00E0FF" stroke-width="0.6"/>'
           '<circle cx="54" cy="54" r="33" fill="none" stroke="#FF2BD6" stroke-width="0.6" '
           'stroke-dasharray="2 1.5"/>')
out = src[: src.rindex("</svg>")] + overlay + "</svg>"
open(sys.argv[2], "w", encoding="utf-8").write(out)
PY
render "$tmp/keylines.svg" 1024 "$dir/keylines.png"

echo "rendered: $dir/{preview,light,dark,small-sizes,android-preview,grayscale,keylines}.png"
