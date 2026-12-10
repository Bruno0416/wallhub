# Brand decision record

Record of how the WallHub logo was chosen. The exploration files (briefs, candidates, variants,
comparison sheets, review notes and the round tools) were removed from the active tree once the
final identity was in place. They remain in Git history at the commits below; nothing was rewritten.

## Outcome

| Item | Value |
|---|---|
| Approved logo | "Swatch Fan": four tapered colour swatches fanning from a white hub dot |
| Source | Round 03, candidate **E**, palette variant **p3 ("aurora")** |
| Approved by | Owner, session 01 (final identity brief), closing [OQ-010](../project/open-questions.md) |
| Canonical master | [`design/brand/logos/symbol.svg`](../../design/brand/logos/symbol.svg) |
| Master provenance | Copy of `design/brand/rounds/round-03/E/p3/symbol.svg` at commit `acc5797`, with only the root `width`/`height` removed. Geometry and colours are byte-identical. |

## Rounds

| Round | Commit (PR) | What it contained | Result |
|---|---|---|---|
| 01 | `20861af` (#8) | Five independent candidates from a shared brief: A "Two Panels" (abstract W), B "Strata" (layers), C "Gallery hub", D "Squish W", E "Swatch Fan" | Owner shortlisted A, B, C and E |
| 02 | `4408fb5` (#9) | Three variants each of A, B, C and E, answering owner feedback (A legibility, B stroke confidence, C back to the original idea, E more options while keeping the original) | Owner: the original E "wins by a wide margin" |
| 03 | `acc5797` (#10) | Original E refined: every hard corner given a tangent fillet r = 2.0 units; three palettes keeping the lavender front card `#B8A1FF` (p1 analogous cool, p2 warm complement, p3 aurora) | Owner approved E / p3 |

To inspect the explorations: `git show acc5797 --stat`, or check out any file with
`git show acc5797:design/brand/rounds/round-03/review.md`.

## Why E / p3

- **Most original silhouette** across all rounds. A fan of swatches says *choice and variety*
  without drawing a picture frame, a mountain or a letter W, which are the clichés of the category.
- **Ownable details**: the tapered swatches, the constant gap and the hub dot seed the whole graphic
  language (patterns, wallpapers, logo animation) without new geometry.
- **Softened corners** (round 03) align the mark with the rounded Morph Expressive shape language.
- **p3 palette**: a fresh mint → azure → violet ramp that leads into the lavender front card, on a
  deep night-blue tile. It is calmer than p2 and more distinctive than the all-blue p1.

## Known constraints carried into the system

- The white hub disappears on white. Light backgrounds use the functional variant
  `symbol-light.svg` (hub in Night) without changing the master.
- Mint and lavender are below 3:1 on white, so the full-colour symbol on white is used large or on
  the Night tile. See [`design/brand/guidelines/logo-usage.md`](../../design/brand/guidelines/logo-usage.md).
- Below 24 px the gaps close; favicons use the Night tile version.

## Related

[brand.md](brand.md) · [`design/README.md`](../../design/README.md) ·
[decisions index](../project/decisions.md)
