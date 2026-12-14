#!/usr/bin/env bash
# Render every raster of the Android identity from the vector layers in design/android/adaptive-icon/.
# Run `python3 design/tools/android_build.py` first when the master changes.
#
# Usage: design/tools/android_render.sh
# Needs: rsvg-convert (librsvg), ImageMagick 7 (`magick`), python3.
# Output (all under design/android/):
#   adaptive-icon/ic_launcher_composite.png, ic_launcher_keylines.png
#   distribution/play_store_icon_512.png, symbol_transparent_1024.png
#   splash/preview-light.png, preview-dark.png, splash_icon_keylines.png
#   previews/masks.png, launcher-light.png, launcher-dark.png, themed-icons.png, small-sizes.png
#
# Launchers show only the central 72 x 72 dp of the 108 dp layers and then apply their mask, so every
# "as seen on a launcher" render crops that viewport first. Wallpapers are synthetic gradients (no third-party imagery).
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
A="$root/design/android"
L="$A/adaptive-icon"
for f in ic_launcher_foreground ic_launcher_background ic_launcher_monochrome; do
  [ -f "$L/$f.svg" ] || { echo "missing $L/$f.svg (run design/tools/android_build.py)" >&2; exit 1; }
done
command -v rsvg-convert >/dev/null || { echo "rsvg-convert not found" >&2; exit 1; }
command -v magick >/dev/null || { echo "magick not found" >&2; exit 1; }
mkdir -p "$A/distribution" "$A/splash" "$A/previews"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
# Labels are drawn in Plus Jakarta Sans by system_label.py (rsvg + fontconfig on design/system/typography/fonts);
# ImageMagick's own font lookup cannot see the repository font.
lbl() { python3 "$root/design/tools/system_label.py" "$4" "$1" "$2" "$3"; }   # text size colour out
tokcolor() { python3 -c "import sys; sys.path.insert(0, '$root/design/tools'); from system_lib import ref_color; print(ref_color('$1'))"; }

SPLASH_LIGHT="$(tokcolor android.splash.background.light)"; SPLASH_DARK="$(tokcolor android.splash.background.dark)"
SPLASH_PIVOT_LIGHT="$(tokcolor android.splash.pivot.light)"; SPLASH_PIVOT_DARK="$(tokcolor android.splash.pivot.dark)"
rend() { rsvg-convert -w "$2" -h "$2" "$1" -o "$3"; }   # svg size out
# Visible 72 dp viewport of a layer at $1 px. $2 = layer svg, $3 = out, $4 = "bg" to put the background under it.
viewport() { local big=$(( $1 * 108 / 72 ))
  if [ "${4:-}" = bg ]; then
    rend "$L/ic_launcher_background.svg" $big "$tmp/vb.png"; rend "$2" $big "$tmp/vf.png"
    magick "$tmp/vb.png" "$tmp/vf.png" -compose Over -composite "$tmp/vc.png"
  else rend "$2" $big "$tmp/vc.png"; fi
  magick "$tmp/vc.png" -gravity center -crop "${1}x${1}+0+0" +repage "$3"; }

# ---------------------------------------------------------------- composite + keylines (full 108 dp canvas)
rend "$L/ic_launcher_background.svg" 1080 "$tmp/b.png"; rend "$L/ic_launcher_foreground.svg" 1080 "$tmp/f.png"
magick "$tmp/b.png" "$tmp/f.png" -compose Over -composite "$L/ic_launcher_composite.png"
python3 - "$L" "$tmp/keylines.svg" <<'PY'
import re, sys
d = sys.argv[1]
body = lambda s: re.search(r"<svg[^>]*>(.*)</svg>", open(f"{d}/{s}.svg").read(), re.S).group(1)
ov = ('<rect x="18" y="18" width="72" height="72" fill="none" stroke="#00E0FF" stroke-width="0.4"/>'
      '<circle cx="54" cy="54" r="33" fill="none" stroke="#FF2BD6" stroke-width="0.4" stroke-dasharray="1.6 1.2"/>')
open(sys.argv[2], "w").write('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">'
    + body("ic_launcher_background") + body("ic_launcher_foreground") + ov + "</svg>")
PY
rend "$tmp/keylines.svg" 1080 "$L/ic_launcher_keylines.png"

# ---------------------------------------------------------------- masks, themed icons
S=1024
python3 - "$tmp" "$S" <<'PY'
import math, sys
d, s = sys.argv[1], int(sys.argv[2])
def w(name, inner):
    open(f"{d}/m_{name}.svg", "w").write(f'<svg xmlns="http://www.w3.org/2000/svg" width="{s}" height="{s}">{inner}</svg>')
w("circle", f'<circle cx="{s/2}" cy="{s/2}" r="{s/2}" fill="#fff"/>')
w("rounded", f'<rect width="{s}" height="{s}" rx="{s*0.18}" fill="#fff"/>')
pts = []
for i in range(720):
    t = 2*math.pi*i/720; c, sn = math.cos(t), math.sin(t)
    pts.append(f"{s/2 + s/2*math.copysign(abs(c)**0.5, c):.2f},{s/2 + s/2*math.copysign(abs(sn)**0.5, sn):.2f}")
w("squircle", f'<polygon points="{" ".join(pts)}" fill="#fff"/>')   # superellipse n = 4
r, q = s/2, s*0.1   # teardrop: three round corners and one tight corner (top right)
w("teardrop", f'<path d="M{r},0 H{s-q} Q{s},0 {s},{q} V{r} A{r},{r} 0 0 1 {r},{s} A{r},{r} 0 0 1 0,{r} A{r},{r} 0 0 1 {r},0 Z" fill="#fff"/>')
PY
for m in circle rounded squircle teardrop; do rsvg-convert "$tmp/m_$m.svg" -o "$tmp/m_$m.png"; done
mask() { magick "$1" "$tmp/m_$2.png" -alpha off -compose CopyOpacity -composite "$3"; }
viewport $S "$L/ic_launcher_foreground.svg" "$tmp/full.png" bg
for m in circle rounded squircle teardrop; do mask "$tmp/full.png" $m "$tmp/icon_$m.png"; done
# Themed icon: the monochrome layer tinted on a tonal plate (the system derives the hues from the wallpaper).
viewport $S "$L/ic_launcher_monochrome.svg" "$tmp/mono.png"
themed() { magick "$tmp/mono.png" -fill "$2" -colorize 100 "$tmp/tint.png"
  magick -size ${S}x${S} xc:"$1" "$tmp/tint.png" -compose Over -composite "$tmp/m_circle.png" -alpha off -compose CopyOpacity -composite "$3"; }
themed "#E6DEFF" "#3A2C78" "$tmp/th_l1.png"; themed "#D3E8DB" "#1B4D3A" "$tmp/th_l2.png"; themed "#FFDCC8" "#7A2E00" "$tmp/th_l3.png"
themed "#3A2C78" "#E6DEFF" "$tmp/th_d1.png"; themed "#1B4D3A" "#BFEBD3" "$tmp/th_d2.png"; themed "#7A2E00" "#FFDCC8" "$tmp/th_d3.png"

cells=()
for m in circle squircle rounded teardrop; do
  lbl "$m" 22 "#333333" "$tmp/l_$m.png"
  magick -size 330x330 xc:"#ECEBF3" \( "$tmp/icon_$m.png" -resize 240x240 \) -gravity north -geometry +0+25 -compose Over -composite \
    "$tmp/l_$m.png" -gravity south -geometry +0+16 -composite "$tmp/c_$m.png"; cells+=("$tmp/c_$m.png"); done
magick "${cells[@]}" +append "$A/previews/masks.png"

th() { # light|dark row
  local bg="$1" p="$2"; shift 2
  magick -size 1000x260 xc:"$bg" \
    \( "$tmp/icon_circle.png" -resize 190x190 \) -geometry +40+35 -composite \
    \( "$tmp/th_${p}1.png" -resize 190x190 \) -geometry +300+35 -composite \
    \( "$tmp/th_${p}2.png" -resize 190x190 \) -geometry +540+35 -composite \
    \( "$tmp/th_${p}3.png" -resize 190x190 \) -geometry +780+35 -composite "$tmp/row_$p.png"; }
th "#F3F1F8" l; th "#16151D" d
magick "$tmp/row_l.png" "$tmp/row_d.png" -append "$A/previews/themed-icons.png"

# ---------------------------------------------------------------- launcher mockups (synthetic wallpapers)
W=1080; H=1500
wall_light() { magick -size ${W}x${H} gradient:"#F2D8C9-#9BB7D8" \
  \( -size ${W}x${H} xc:none -fill "#E58FA855" -draw "circle 220,1100 220,700" \) -compose Over -composite \
  \( -size ${W}x${H} xc:none -fill "#7FC8B655" -draw "circle 900,1250 900,900" \) -compose Over -composite "$1"; }
wall_dark() { magick -size ${W}x${H} gradient:"#141B3A-#3B1F52" \
  \( -size ${W}x${H} xc:none -fill "#4F8BF044" -draw "circle 800,300 800,-50" \) -compose Over -composite \
  \( -size ${W}x${H} xc:none -fill "#3DDBB533" -draw "circle 150,1250 150,950" \) -compose Over -composite "$1"; }
launcher() { # wallpaper-fn out label-colour placeholder-colour
  $1 "$tmp/wp.png"
  local out="$tmp/wp.png" sz=150 i=0 col row x y ic
  local names=(WallHub Maps Mail Notes Music Files Clock Photos Camera Phone Chat Web)
  for row in 0 1 2; do for col in 0 1 2 3; do
    x=$(( 90 + col*240 )); y=$(( 620 + row*270 ))
    if [ $i -eq 0 ]; then ic="$tmp/icon_squircle.png"; else
      ic="$tmp/ph_$i.png"; magick -size ${S}x${S} xc:"$4" "$tmp/m_squircle.png" -alpha off -compose CopyOpacity -composite "$ic"; fi
    lbl "${names[$i]}" 24 "$3" "$tmp/ln.png"
    magick "$out" \( "$ic" -resize ${sz}x${sz} \) -geometry +${x}+${y} -compose Over -composite \
      "$tmp/ln.png" -gravity northwest -geometry +$((x + 75 - $(magick identify -format %w "$tmp/ln.png") / 2))+$((y+sz+14)) -composite "$out"
    i=$((i+1)); done; done
  magick "$out" -fill "$4" -draw "roundrectangle 90,1370 990,1450 40,40" "$2"; }
launcher wall_light "$A/previews/launcher-light.png" "#1B1B22" "#FFFFFF"
launcher wall_dark "$A/previews/launcher-dark.png" "#F2F0FA" "#2E3350"

# ---------------------------------------------------------------- small sizes (rendered from the vectors, 1 px = 1 dp)
cells=(); zoom=()
for z in 24 32 36 40 48; do
  viewport $z "$L/ic_launcher_foreground.svg" "$tmp/s_$z.png" bg
  magick -size ${z}x${z} xc:none -fill white -draw "circle $((z/2)),$((z/2)) $((z/2)),0" "$tmp/sm_$z.png"
  magick "$tmp/s_$z.png" "$tmp/sm_$z.png" -alpha off -compose CopyOpacity -composite "$tmp/sc_$z.png"
  lbl "${z} dp" 18 "#333333" "$tmp/lz.png"
  magick -size 200x120 xc:"#ECEBF3" "$tmp/sc_$z.png" -gravity center -geometry +0-12 -compose Over -composite \
    "$tmp/lz.png" -gravity south -geometry +0+8 -composite "$tmp/cell_$z.png"; cells+=("$tmp/cell_$z.png")
  magick "$tmp/sc_$z.png" -filter point -resize 400% -background "#ECEBF3" -gravity center -extent $((z*4+20))x$((z*4+20)) "$tmp/zz_$z.png"; zoom+=("$tmp/zz_$z.png"); done
magick "${cells[@]}" +append "$tmp/sm_row.png"
magick "${zoom[@]}" -background "#ECEBF3" -gravity center +append "$tmp/zoom_row.png"
magick "$tmp/sm_row.png" "$tmp/zoom_row.png" -background "#ECEBF3" -gravity center -append "$A/previews/small-sizes.png"

# ---------------------------------------------------------------- distribution
# Play store icon: full square, no mask, no shadow, 32-bit sRGB PNG, 512 x 512 (Play adds its own rounded mask and shadow).
# The artwork is the 72 dp launcher viewport, so the store icon has the proportions users see on the launcher.
viewport 512 "$L/ic_launcher_foreground.svg" "$tmp/play.png" bg
magick "$tmp/play.png" -alpha on -colorspace sRGB -define png:color-type=6 "$A/distribution/play_store_icon_512.png"
# Transparent symbol for documentation: foreground only, cropped to the 72 dp viewport, 1024 px.
viewport 1024 "$L/ic_launcher_foreground.svg" "$tmp/sym.png"
magick "$tmp/sym.png" -define png:color-type=6 "$A/distribution/symbol_transparent_1024.png"

# ---------------------------------------------------------------- splash previews (360 x 780 dp phone at 1.5x = 540 x 1170 px)
# Final pose of the launch fan (res/drawable/launch_fan.xml): no icon background, so the 288 dp icon canvas (432 px)
# sits straight on the window and the hub takes the pivot colour of the mode.
splash() { # window colour, pivot colour, out
  magick -size 540x1170 xc:"$1" "$tmp/sp.png"
  sed "s/id=\"hub\" \(.*\)fill=\"#[0-9A-Fa-f]*\"/id=\"hub\" \1fill=\"$2\"/" "$L/ic_launcher_foreground.svg" > "$tmp/sf.svg"
  rend "$tmp/sf.svg" 432 "$tmp/sicon.png"
  magick "$tmp/sp.png" "$tmp/sicon.png" -gravity center -compose Over -composite "$3"; }
splash "$SPLASH_LIGHT" "$SPLASH_PIVOT_LIGHT" "$A/splash/preview-light.png"
splash "$SPLASH_DARK" "$SPLASH_PIVOT_DARK" "$A/splash/preview-dark.png"
# Keylines: 288 dp canvas, 192 dp mask circle (cyan), symbol extent at rest (magenta) and at the emblem's 1.125 peak (orange).
python3 - "$L" "$tmp/sk.svg" <<'PY'
import re, sys
body = re.search(r"<svg[^>]*>(.*)</svg>", open(sys.argv[1] + "/ic_launcher_foreground.svg").read(), re.S).group(1)
s = 288 / 108
ov = ('<circle cx="144" cy="144" r="96" fill="none" stroke="#00B8D9" stroke-width="1" stroke-dasharray="4 3"/>'
      f'<circle cx="144" cy="144" r="{31.9*s:.2f}" fill="none" stroke="#FF2BD6" stroke-width="1"/>'
      f'<circle cx="144" cy="144" r="{31.9*1.125*s:.2f}" fill="none" stroke="#FF9F1C" stroke-width="1"/>'
      '<rect x="0.5" y="0.5" width="287" height="287" fill="none" stroke="#999" stroke-width="1"/>')
open(sys.argv[2], "w").write('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 288 288"><rect width="288" height="288" fill="#0E1A2B"/>'
    f'<g transform="scale({s})">{body}</g>{ov}</svg>')
PY
rend "$tmp/sk.svg" 720 "$A/splash/splash_icon_keylines.png"
echo "rendered under $A"
