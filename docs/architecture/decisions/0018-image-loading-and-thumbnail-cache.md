# 0018. Image loading: Rust fetches into a bounded disk cache, Flutter renders files

- **Status:** Accepted; amended by [ADR-0026](0026-native-android-frontend.md) (Coil 3 with an engine-backed fetcher renders the cached files instead of Flutter `Image.file`; Rust still owns fetching and the disk cache).
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Related:** [cache](../cache.md), [networking](../networking.md), [color-engine](../color-engine.md), ADR-0002, ADR-0008, NFR-PERFORMANCE-005, NFR-PERFORMANCE-006, NFR-ENERGY-003, NFR-PRIVACY-002

## Context

Grids show many thumbnails per screen, fast scrolling creates bursts, and colour analysis needs the
same bytes. Provider CDNs (`th.wallhaven.cc`, `w.wallhaven.cc`) have no documented hotlinking or rate
policy; WallHub must be polite, bounded and offline-tolerant. Rules require that Flutter makes no
provider requests and that no expensive decoding runs on the UI isolate. Flutter's `Image.network`
and `cached_network_image` do HTTP and caching on the Dart side (`cached_network_image` 4.1.1 uses
Dart HTTP and a sqflite cache). FRB returns `Vec<u8>` zero-copy in async mode, but bytes still
cross per image.

## Decision

1. **Rust owns all provider HTTP including images.** `image_request(ref, variant)` fetches into the
   disk cache (`thumbs/`, `previews/`), validates (magic bytes, size), and returns a local **file
   path** with dimensions. Flutter renders `Image.file` with `ResizeImage(cacheWidth: ...)`.
2. The cache is bounded (default 512 MiB total, user cap 128 MiB-2 GiB), LRU, atomic writes,
   single-flight per key, concurrency caps (6 thumbnails, 2 previews), interest counting with LIFO
   queue, 404 negative cache ([cache](../cache.md)).
3. The same cached bytes feed colour analysis (no second fetch) and may serve as the download source
   when a preview original is complete and verified.
4. Flutter caps its decoded `ImageCache` at about 80 MiB and uses `InteractiveViewer` for zoom; no
   `cached_network_image`, no `photo_view`.
5. Originals for download are streamed by Rust ([downloads](../downloads.md)); previews of originals
   in the detail view use the preview cache, downsampled on decode.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| `Image.network` / `cached_network_image` | Dart-side HTTP bypasses Rust rate limits, host allow-list, redaction and cache bounds; second cache; colour analysis would need the bytes again |
| Rust returns `Vec<u8>` and Flutter uses `Image.memory` | Copies every thumbnail across the bridge and holds bytes on the Dart heap; the file approach lets the engine decode from disk and keeps a persistent cache |
| Local HTTP proxy server inside the app serving cached images | Opens a localhost port (security surface), extra complexity, no benefit over file paths |
| Custom `ImageProvider` calling the bridge per tile | Same as the chosen path but keeps decoding bytes in Dart; `Image.file` is simpler and uses engine caching |
| Hotlink provider URLs directly from Flutter | Violates single-HTTP-point rule, undocumented hotlink policy, no offline support |
| In-memory only cache in Rust | No offline scrolling after restart; higher memory |

## Consequences

- Positive: one place for politeness, limits and privacy of image traffic; cache works offline;
  predictable memory; colour engine reuse; fewer bridge copies.
- Negative / costs: Rust needs file-cache machinery (index, eviction, validation); tiles require an
  async path lookup before first paint (placeholder with the known aspect ratio avoids layout
  jumps); `image_failed` feedback path for corrupt files.
- Follow-ups: tune concurrency and sizes with profiling; decide whether to add a low-quality
  placeholder (blur hash) later; confirm CDN hosts' behaviour under load during live contract checks
  (no documented limits).
