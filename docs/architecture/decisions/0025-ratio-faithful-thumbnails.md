# 0025. Ratio-faithful grid thumbnails

- **Status:** Accepted
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Related:** [provider-system](../provider-system.md),
  [ADR-0024](0024-kotlin-rust-jni-bridge.md)

## Context

The native grid is a staggered layout where each tile keeps the wallpaper's aspect ratio. The
Wallhaven listing offers three thumbnails per item: `thumbs.large` and `thumbs.small` are fixed
crops (300x200, 16:10) that cut portrait wallpapers, `thumbs.original` keeps the aspect ratio.
Until now `WallpaperSummary.thumb_url` was `thumbs.large`, which would show a cropped image inside
a tile with a different ratio.

## Decision

`WallpaperSummary.thumb_url` is the ratio-preserving variant: `thumbs.original`, falling back to
`large`, then `small` when the provider omits it. `preview_url` is unchanged (`original`, falling
back to `large`). The tile reserves `width / height` from the summary, so no layout shift happens
when the image loads. The change is in the Wallhaven normaliser only; the generic model and UI
stay provider-agnostic, and any provider must document whether its `thumb_url` preserves the ratio.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Keep `large` and crop with `ContentScale.Crop` | Cuts portrait wallpapers; the tile shows a different picture than the detail. |
| Letterbox the 300x200 crop | The crop already lost content; letterboxing cannot restore it. |
| Add a second field `grid_thumb_url` | Duplicates a value that only one variant makes sense for in the grid; widens the contract without a consumer. |

## Consequences

- Positive: faithful tiles, no re-crop, `thumb_url` and `preview_url` may now be the same URL
  (the image cache keys by URL and kind, so each is cached once per kind).
- Negative / costs: `original` thumbnails are larger than `large` crops (tens of kB); the grid
  loads slightly more data per tile.
- Follow-ups: if bandwidth becomes an issue, size the request through a provider-declared
  thumbnail width rather than reverting to crops.
