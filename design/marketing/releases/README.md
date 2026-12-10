# Release graphics

`release-template.svg` is the 1600 × 900 master layout, and `release-template-example.png` is a render
with placeholder fields ("vX.Y.Z", "Release title"). They are templates: no release has been announced.

To make the graphic for a real release:

```bash
.tools/venv/bin/python design/tools/marketing_release.py \
  --version v0.1.0 --title "First release" --subtitle "Wallhaven" --highlight "Browse, search and download"
```

Output goes to `build/design/releases/` (gitignored): an outlined SVG and a PNG. Text is set in
Plus Jakarta Sans and converted to paths, and long versions and titles are scaled to stay clear of
the artwork. Attach the PNG to the GitHub release only when the release itself is published.
