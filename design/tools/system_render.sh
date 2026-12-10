#!/usr/bin/env bash
# One command that re-renders every generated design asset from the tokens and the master symbol:
#   components sheet, product studies, easing curves, Android icon/splash assets, logo animation, icon sheet.
# Usage: design/tools/system_render.sh
# Needs: python3, rsvg-convert (librsvg), ImageMagick 7 (`magick`), and fluent_icons_kit in the pub cache.
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
t="$root/design/tools"
python3 "$t/system_render.py"
python3 "$t/android_build.py"
bash "$t/android_render.sh"
python3 "$t/android_logo_anim.py"
bash "$t/android_iconsheet.sh"
