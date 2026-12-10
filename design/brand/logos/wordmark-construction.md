# WallHub wordmark: construction reference

Rebuild with `design/tools/brand_wordmark.py` (uses the repo venv, fontTools). Output:
`wordmark.svg` (Night `#0E1A2B`, for light surfaces) and `wordmark-white.svg` (for dark surfaces).
Both are outlined: no `<text>`, no font needed at use time.

| Item | Decision |
|---|---|
| Text | `WallHub`, exact capitalisation (capital W and H, lowercase rest), never `Wallhub`, `WALLHUB`, `wallhub` |
| Font | Plus Jakarta Sans variable (SIL OFL 1.1), `design/system/typography/fonts/PlusJakartaSans[wght].ttf` |
| Weight | `wght` 700 (Bold). Heavy enough to hold the 4-colour symbol next to it and to survive 16 px height, still open counters |
| Units | 1000 per em, baseline y = 0, cap height 745, ascender (l, b) 757, overshoot 12 |
| Tracking | 0 (font default sidebearings) |
| Optical kerning (font units, added between the pair) | W-a -34, a-l +6, l-l +14, l-H +18, H-u +4, u-b 0 |
| ViewBox | tight to the ink: `11 -757 4060 769` (no padding; clear space is defined in `guidelines/logo-usage.md`) |

## The one modification: capsule "l"

Both `l` stems are replaced by capsules: same x-extent and height as the font's `l` (stem 131 units, height 757),
flat foot on the baseline, fully round top (radius = half the stem, 65.6). This echoes the round-ended swatches of
the symbol and the 2-unit-rounded swatch language, makes the double-l a rhythm of "two swatches", and costs nothing
in legibility (the l remains a plain vertical). Everything else (W, a, H, u, b) is unmodified font outline.

Why not more: one detail only; modifying H/b/u would read as decoration, and the weight/shape of the original
letters is part of the system typography.

## Editing

Change `WEIGHT`, `TRACKING`, `KERN` or the `l` construction in `brand_wordmark.py`, run `design/tools/brand_export.sh`
to regenerate wordmark, lockups and PNGs, and record the change here. Approved symbol geometry is never touched.
