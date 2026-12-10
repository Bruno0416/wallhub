# GitHub assets

| File | Use | Size |
|---|---|---|
| `banner-dark.svg` / `.png` | Top of `README.md` in GitHub dark mode | 1600 × 460 master, PNG at 3200 px wide |
| `banner-light.svg` / `.png` | Top of `README.md` in GitHub light mode | same |
| `social-preview.svg` / `.png` | Repository social preview (link cards) | 1280 × 640 (GitHub's recommended size), content inside a central 1120 × 520 safe area |

The README selects the banner with `<picture>` and `prefers-color-scheme`, using relative paths,
so it works in the private repository without external hosting.

Regenerate with `design/tools/marketing_render.sh`.

## Social preview: manual step (owner)

GitHub has no REST or GraphQL endpoint for setting a repository's social preview image; it is set
only in the web UI. To apply it:

1. Open the repository on GitHub → **Settings** → **General**.
2. Under **Social preview**, choose **Edit** → **Upload an image…**.
3. Upload `design/marketing/github/social-preview.png`.

This does not change the repository's visibility. The repository stays private; the image only
appears in link previews for people who can access it.
