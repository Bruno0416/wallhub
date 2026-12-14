# Release graphics

`release-template.svg` is the 1600 × 900 master layout, and `release-template-example.png` is a render
with placeholder fields ("vX.Y.Z", "Release title").

Each published release keeps its banner here, in `v<version>/`, so release notes can reference it
through the release tag:

| Release | Metadata | Banner |
|---|---|---|
| v0.7.0 | [`v0.7.0/release.json`](v0.7.0/release.json) | [`release-banner.svg`](v0.7.0/release-banner.svg), [`release-banner.png`](v0.7.0/release-banner.png) |

To make the banner of a new release, write its metadata and run the generator (repo venv):

```bash
.tools/venv/bin/python design/tools/marketing_release.py \
  --metadata design/marketing/releases/v0.8.0/release.json \
  --out-dir design/marketing/releases/v0.8.0 --name release-banner
```

`release.json` holds `version` (`vMAJOR.MINOR.PATCH`, optionally `-rc.N`), `title` and the optional
`subtitle` and `highlight`; flags (`--version`, `--title`, …) override it. The generator refuses
malformed versions, multi-line fields, over-long fields and the template placeholders, escapes the
accessible title, and outlines every visible text in Plus Jakarta Sans, so the SVG needs no font.
Long versions and titles are scaled to stay clear of the artwork. It needs `fontTools` and
`rsvg-convert`, both available on a stock Ubuntu runner, so a future release workflow can run the
same command; none is wired up while GitHub Actions stays off. Attach the PNG and SVG to the GitHub
release and commit them with the release.
