# Brand

**Status: brand identity selection is PENDING.** No logo, palette, typography or iconography is approved. Round 1 of
logo exploration happens in project session 01 with five independent candidates produced from the
[logo brief](../../design/brand/brief.md). Candidates will live under `design/brand/` for review; only the owner can
approve one.

## Rules until approval

- Nothing in the app, store listing or documentation presents a candidate as the final identity.
- App code uses Morph defaults and a neutral placeholder seed colour ([design-system](design-system.md#deferred-until-brand-approval)).
- Approved assets go to `design/brand/final/` and are never altered afterwards
  ([design-system rules](../../.agents/rules/design-system.md)). Candidates are not copied into `app/`.
- Brand colour is independent of wallpaper-extracted colours; wallpapers remain the protagonists
  ([principles](principles.md)).

## Process

```mermaid
flowchart LR
    Brief["brief.md"] --> R1["Round 1: 5 independent candidates"]
    R1 --> Review["Evaluation table (100 pts) + owner review"]
    Review -->|owner approves one| Final["design/brand/final/"]
    Review -->|none approved| R2["Round 2 with feedback"]
    Final --> Defs["Palette, typography, iconography defined"]
    Defs --> Tokens["App design tokens + launcher icon"]
```

## What this document will contain after approval

1. The approved logo: symbol, wordmark/lockups, clear space, minimum sizes, monochrome version, usage do/don't.
2. **Palette**: brand seed colour(s), how they map to Morph colour roles (`MorphColorScheme`, `MorphVariant`), light and dark
   values, contrast verification, and the policy on Material You dynamic colour.
3. **Typography**: typeface(s), licences, mapping to Morph type roles, fallback fonts and Spanish/English glyph coverage.
4. **Iconography**: icon set (FluentIcons weights used), custom icon rules, illustration style for empty states.
5. **Android icon**: adaptive icon layers (foreground, background, monochrome), notification small icon, splash.
6. **Voice**: tone for UI copy in English and Spanish ([localization](localization.md)).
7. **Asset index**: file paths under `design/brand/final/` with checksums.

## Related

[design-system.md](design-system.md) · [`design/brand/brief.md`](../../design/brand/brief.md) ·
[`.agents/workflows/visual-design.md`](../../.agents/workflows/visual-design.md)
