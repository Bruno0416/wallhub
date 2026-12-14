//! Dominant colours of a wallpaper (FR-COLOR-006).
//!
//! The provider palette wins when present. Otherwise the thumbnail goes through the image cache,
//! is decoded on the blocking pool into a tiny sample and reduced to at most five colours with a
//! deterministic OKLab-merged histogram. Results are memoised in a bounded in-memory LRU.

use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, Mutex};

use crate::application::pagination::PaletteSource;
use crate::domain::colors::{self, WeightedColor};
use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{ImageKind, WallpaperKey, WallpaperSummary};
use crate::domain::provider::{BoxFuture, CancelToken};
use crate::infrastructure::cache::ImageCache;
use crate::infrastructure::decode::{self, Sample};

/// Most colours returned per wallpaper.
pub const MAX_COLORS: usize = 5;
/// Memoised wallpapers kept in memory.
const MEMO_CAPACITY: usize = 512;
/// Pixels with alpha below this are ignored.
const MIN_ALPHA: u8 = 32;
/// OKLab distance under which two colours are one colour.
const MERGE_DISTANCE: f64 = 0.10;

pub struct PaletteService {
    cache: Arc<ImageCache>,
    memo: Mutex<Memo>,
    decodes: AtomicU64,
}

#[derive(Default)]
struct Memo {
    entries: HashMap<WallpaperKey, (Vec<u32>, u64)>,
    tick: u64,
}

impl PaletteService {
    pub fn new(cache: Arc<ImageCache>) -> Self {
        Self {
            cache,
            memo: Mutex::new(Memo::default()),
            decodes: AtomicU64::new(0),
        }
    }

    /// How many images were decoded so far (cache and memo hits do not count).
    pub fn decode_count(&self) -> u64 {
        self.decodes.load(Ordering::Relaxed)
    }

    /// Up to five `0xRRGGBB` colours, heaviest first. Shape matches `PaletteSource::palette`.
    pub fn palette<'a>(
        &'a self,
        item: &'a WallpaperSummary,
        cancel: &'a CancelToken,
    ) -> BoxFuture<'a, CoreResult<Vec<u32>>> {
        Box::pin(self.compute(item, cancel))
    }

    async fn compute(&self, item: &WallpaperSummary, cancel: &CancelToken) -> CoreResult<Vec<u32>> {
        if !item.colors.is_empty() {
            return Ok(item.colors.clone());
        }
        if let Some(hit) = self.recall(&item.key) {
            return Ok(hit);
        }
        let path = tokio::select! {
            biased;
            _ = cancel.cancelled() => return Err(CoreError::cancelled()),
            p = self.cache.fetch(&item.key.provider_id, &item.thumb_url, ImageKind::Thumbnail) => p?,
        };
        if cancel.is_cancelled() {
            return Err(CoreError::cancelled());
        }
        self.decodes.fetch_add(1, Ordering::Relaxed);
        let path = PathBuf::from(path);
        let palette = tokio::task::spawn_blocking(move || {
            decode::decode_sample(&path).map(|s| dominant_colors(&s))
        })
        .await
        .map_err(|e| CoreError::unexpected(format!("palette task: {e}")))??;
        self.remember(item.key.clone(), palette.clone());
        Ok(palette)
    }

    fn recall(&self, key: &WallpaperKey) -> Option<Vec<u32>> {
        let mut memo = self.memo.lock().unwrap_or_else(|p| p.into_inner());
        memo.tick += 1;
        let tick = memo.tick;
        memo.entries.get_mut(key).map(|(colors, used)| {
            *used = tick;
            colors.clone()
        })
    }

    fn remember(&self, key: WallpaperKey, palette: Vec<u32>) {
        let mut memo = self.memo.lock().unwrap_or_else(|p| p.into_inner());
        memo.tick += 1;
        let tick = memo.tick;
        memo.entries.insert(key, (palette, tick));
        if memo.entries.len() > MEMO_CAPACITY
            && let Some(oldest) = memo
                .entries
                .iter()
                .min_by_key(|(_, (_, used))| *used)
                .map(|(k, _)| k.clone())
        {
            memo.entries.remove(&oldest);
        }
    }
}

impl PaletteSource for PaletteService {
    fn palette<'a>(
        &'a self,
        item: &'a WallpaperSummary,
        cancel: &'a CancelToken,
    ) -> BoxFuture<'a, CoreResult<Vec<u32>>> {
        PaletteService::palette(self, item, cancel)
    }
}

/// Deterministic dominant colours of a sample: a 4-bit-per-channel histogram whose bins are
/// visited heaviest first and merged into clusters closer than `MERGE_DISTANCE` in OKLab.
pub fn dominant_colors(sample: &Sample) -> Vec<u32> {
    dominant_colors_weighted(sample)
        .into_iter()
        .map(|c| c.rgb)
        .collect()
}

/// [`dominant_colors`] with the share of counted pixels each colour represents (weights sum to
/// 1 for a non-empty sample).
pub fn dominant_colors_weighted(sample: &Sample) -> Vec<WeightedColor> {
    #[derive(Default, Clone, Copy)]
    struct Bin {
        count: u64,
        r: u64,
        g: u64,
        b: u64,
    }
    let mut bins = vec![Bin::default(); 16 * 16 * 16];
    for px in sample.rgba.chunks_exact(4) {
        if px[3] < MIN_ALPHA {
            continue;
        }
        let idx = (usize::from(px[0] >> 4) << 8)
            | (usize::from(px[1] >> 4) << 4)
            | usize::from(px[2] >> 4);
        let bin = &mut bins[idx];
        bin.count += 1;
        bin.r += u64::from(px[0]);
        bin.g += u64::from(px[1]);
        bin.b += u64::from(px[2]);
    }
    let mut order: Vec<(u64, usize)> = bins
        .iter()
        .enumerate()
        .filter(|(_, b)| b.count > 0)
        .map(|(i, b)| (b.count, i))
        .collect();
    // Heaviest first; ties by bin index for determinism.
    order.sort_by(|a, b| b.0.cmp(&a.0).then(a.1.cmp(&b.1)));

    let mut clusters: Vec<Cluster> = Vec::new();
    for (count, idx) in order {
        let b = bins[idx];
        let incoming = Cluster {
            weight: count,
            r: b.r,
            g: b.g,
            b: b.b,
        };
        let nearest = clusters
            .iter()
            .enumerate()
            .map(|(i, c)| (i, colors::distance(incoming.rgb(), c.rgb())))
            .min_by(|a, c| a.1.total_cmp(&c.1));
        match nearest {
            Some((i, d)) if d < MERGE_DISTANCE => clusters[i].absorb(&incoming),
            _ => clusters.push(incoming),
        }
    }
    // Too many distinct colours: repeatedly merge the closest pair (ties: lowest indices).
    while clusters.len() > MAX_COLORS {
        let mut best = (0usize, 1usize, f64::MAX);
        for i in 0..clusters.len() {
            for j in (i + 1)..clusters.len() {
                let d = colors::distance(clusters[i].rgb(), clusters[j].rgb());
                if d < best.2 {
                    best = (i, j, d);
                }
            }
        }
        let other = clusters.remove(best.1);
        clusters[best.0].absorb(&other);
    }
    // Stable: equal weights keep discovery order.
    clusters.sort_by_key(|c| std::cmp::Reverse(c.weight));
    let total: u64 = clusters.iter().map(|c| c.weight).sum();
    clusters
        .into_iter()
        .map(|c| WeightedColor {
            rgb: c.rgb(),
            weight: c.weight as f64 / total.max(1) as f64,
        })
        .collect()
}

/// Pixels merged into one dominant colour: channel sums and pixel count.
struct Cluster {
    weight: u64,
    r: u64,
    g: u64,
    b: u64,
}

impl Cluster {
    fn rgb(&self) -> u32 {
        (((self.r / self.weight) as u32) << 16)
            | (((self.g / self.weight) as u32) << 8)
            | (self.b / self.weight) as u32
    }

    fn absorb(&mut self, other: &Cluster) {
        self.weight += other.weight;
        self.r += other.r;
        self.g += other.g;
        self.b += other.b;
    }
}
