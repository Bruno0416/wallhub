#!/bin/sh
# Regenerate the marketing SVG masters and their PNG exports.
#  - banners (3200 px wide, 2x), social preview 1280x640, og-image 1200x630, release example 1600x900
#  - arbitrary release graphics: .tools/venv/bin/python design/tools/marketing_release.py --help
# Needs: repo venv with fontTools (.tools/venv), rsvg-convert, magick (only for optimisation).
set -eu
here=$(cd "$(dirname "$0")" && pwd)
repo=$(cd "$here/../.." && pwd)
mk="$here/../marketing"
py="$repo/.tools/venv/bin/python"
[ -x "$py" ] || py=python3
"$py" "$here/marketing_build.py"
rsvg-convert -w 3200 "$mk/github/banner-dark.svg"  -o "$mk/github/banner-dark.png"
rsvg-convert -w 3200 "$mk/github/banner-light.svg" -o "$mk/github/banner-light.png"
rsvg-convert -w 1280 -h 640 "$mk/github/social-preview.svg" -o "$mk/github/social-preview.png"
rsvg-convert -w 1200 -h 630 "$mk/web/og-image.svg" -o "$mk/web/og-image.png"
rsvg-convert -w 1600 "$mk/releases/release-template.svg" -o "$mk/releases/release-template-example.png"
echo "marketing: done"
