#!/usr/bin/env bash
# Render design/system/iconography/icon-sheet.png: every WallHub concept in Line (inactive) and Filled (active),
# straight from the fonts of fluent_icons_kit (the icon source Morph Expressive 1.0.0 itself uses).
# Fails if a name is missing from either set, so the table in iconography/README.md stays verified.
# Usage: design/tools/android_iconsheet.sh [path-to-fluent_icons_kit]
# Needs: ImageMagick 7 (`magick`).
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
K="${1:-$HOME/.pub-cache/hosted/pub.dev/fluent_icons_kit-0.1.2}"
G="$K/lib/src/generated"
[ -f "$G/line_icons.g.dart" ] || { echo "fluent_icons_kit not found at $K" >&2; exit 1; }
out="$root/design/system/iconography/icon-sheet.png"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
lbl() { python3 "$root/design/tools/system_label.py" "$4" "$1" "$2" "$3"; }   # text size colour out

# concept:icon_name (kept in sync with iconography/README.md)
items=(explore:compass_northwest search:search providers:globe filters:filter colours:color resolution:slide_size
       orientation:orientation sort:arrow_sort favourites:heart folders:folder downloads:arrow_download history:history
       settings:settings external:open info:info error:error_circle cache:storage clear-cache:broom)

cp_of() { grep -o "IconData get $2 => const IconData(0x[0-9a-f]*" "$G/$1_icons.g.dart" | grep -o "0x[0-9a-f]*" || true; }
cells=()
for it in "${items[@]}"; do
  concept="${it%%:*}"; name="${it#*:}"
  col=()
  for style in line filled; do
    cp="$(cp_of $style "$name")"
    [ -n "$cp" ] || { echo "MISSING $name in $style" >&2; exit 1; }
    ch="$(python3 -c "print(chr($cp))")"
    font="$K/assets/fonts/FluentKit$( [ $style = line ] && echo Line || echo Filled ).ttf"
    magick -size 120x70 xc:"#FBFAFF" -font "$font" -pointsize 48 -fill "#1B1B22" -gravity center -annotate +0+0 "$ch" "$tmp/${concept}_$style.png"
    col+=("$tmp/${concept}_$style.png")
  done
  lbl "$concept" 12 "#444444" "$tmp/l1.png"; lbl "$name" 12 "#444444" "$tmp/l2.png"
  magick "${col[@]}" -append \( -size 120x44 xc:"#FBFAFF" "$tmp/l1.png" -gravity center -geometry +0-9 -composite \
    "$tmp/l2.png" -gravity center -geometry +0+9 -composite \) -append "$tmp/col_$concept.png"
  cells+=("$tmp/col_$concept.png")
done
lbl "Fluent System Icons via fluent_icons_kit 0.1.2: top = Line (inactive), bottom = Filled (active)" 14 "#444444" "$tmp/title.png"
# two rows of 9
magick "${cells[@]:0:9}" +append "$tmp/r1.png"; magick "${cells[@]:9:9}" +append "$tmp/r2.png"
magick "$tmp/r1.png" "$tmp/r2.png" -background "#FBFAFF" -append -bordercolor "#FBFAFF" -border 20 \
  -gravity northwest -splice 0x24 "$tmp/title.png" -geometry +20+6 -composite "$out"
echo "wrote $out"
