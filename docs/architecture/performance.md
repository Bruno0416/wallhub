# Performance budgets

Targets that design and tests are checked against (NFR-PERFORMANCE, [requirements](../product/requirements.md)).
These are **budgets, not measurements**: nothing exists yet. They are validated on a reference
mid-range arm64 device and on the CI emulator at v0.1.0 and recorded in the release evidence;
a missed budget needs a fix or a documented revision, not silence. Planned for v0.1.0.

## Budgets

| Area | Budget | How it is met | Measured by |
|---|---|---|---|
| Cold start to first frame (NFR-PERFORMANCE-002) | <= 1.5 s (mid-range arm64) | Core init off the first frame, splash, lazy cache index scan | Perfetto/Macrobenchmark startup trace, `adb shell am start -W` |
| `init_core` (DB open + migrate + services) | <= 300 ms warm, <= 800 ms first install | Small schema, WAL, no heavy work at init | Rust bench and startup log span |
| First page after cold start (NFR-PERFORMANCE-003) | <= 3 s on a typical connection; core overhead from `feed_open` to first `ItemsAppended` <= 100 ms excluding network | Request issued immediately, cached page shown first | Span in debug logs |
| Provider switch (NFR-PERFORMANCE-009) | preserved or loading state visible <= 300 ms | Sessions retained in memory, snapshot event | Compose UI test, device check |
| Next-page trigger (NFR-PERFORMANCE-004) | about 1.5 screens before the end | Kotlin asks `feed_next_page` early (`PREFETCH_DISTANCE`); Rust coalesces | Profile run |
| Grid scrolling (NFR-PERFORMANCE-001) | <= 1 % frames over budget (16.7 ms at 60 Hz, 8.3 ms at 120 Hz) over 30 s through 500 items | Pages of 24, thumbnails from the engine disk cache decoded by Coil at display size, no work in composition | Perfetto frame timings, `dumpsys gfxinfo`, Macrobenchmark scroll test |
| Bridge event handling | <= 2 ms main-thread time per page event | One event per page, small DTOs | Timeline |
| Thumbnail ready after request | <= 150 ms disk hit, network-bound otherwise | Concurrency 6, LIFO queue | Rust bench for cache hit |
| Library list query (10k items; NFR-PERFORMANCE-008 requires first screen <= 100 ms) | <= 15 ms per page of 50 in Rust | Keyset pagination, indexes ([schema](../data/schema.md)) | Rust bench against generated DB |
| Colour analysis per thumbnail | <= 20 ms mid-range arm64 (target, to benchmark) | <= 128 px decode, histogram pre-quantisation, no rayon | Criterion-style bench, device run |
| Decoded image memory (Coil memory cache) and total PSS | Coil memory cache about 80 MiB (target); app PSS under 400 MB in a 500-item browse session (NFR-PERFORMANCE-005) | Cap in the `ImageLoader`, decode at tile size on every tile | `dumpsys meminfo`, test of configured limits |
| Rust heap in steady state | <= 80 MiB RSS delta | Bounded sessions (about 10 MB) and caches indexes | `dumpsys meminfo` in smoke |
| Disk caches | 512 MiB default, user cap 128 MiB-2 GiB (NFR-PERFORMANCE-006), SQLite query cache <= 20 MiB | [cache](cache.md) | Settings shows sizes; tests of eviction |
| APK size (arm64-v8a release) | <= 30 MB | Single ABI splits, `image` jpeg/png/webp only, no rayon/palette, LTO, strip | CI size gate (threshold recorded in the first release) |
| Battery | no wakeups when idle | No services/timers | Android vitals review, no `Service` in manifest check |
| Network use | <= 45 API req/min per provider, bounded prefetch | Limiter | Fixture counters |

## Principles

1. Anything that can take more than ~1 ms and is not trivially small runs off the main thread
   (decoding, hashing, JSON, colour).
2. Cross the bridge with small, coarse, pre-shaped DTOs; no per-item chatty calls
   ([bridge](rust-integration.md)).
3. Bound everything: sessions, caches, queues, concurrency, retries.
4. Measure before optimising; each budget has a named measurement. Benchmarks live in
   `rust/crates/engine/benches` (plain `cargo bench` harness or small timing tests marked
   `#[ignore]`) and in instrumented/Macrobenchmark tests under `android/`; they are not run in the default gate but
   on demand and before releases.
5. Release builds: `opt-level = 3` for core crates with `lto = "thin"`, `codegen-units = 1`,
   `strip = true`, `panic = "unwind"` (needed by the JNI `catch_unwind` handling, [rust-core](rust-core.md)).
   `opt-level = "s"` is evaluated against the APK budget at the first size measurement.

## Related

[cache](cache.md) · [concurrency](concurrency.md) · [color-engine](color-engine.md) · [observability](../engineering/observability.md)
