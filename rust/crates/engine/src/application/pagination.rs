//! Feed sessions: generations, single-flight, dedup, seed, bounded local refinement.
//! Owner: provider team (B1). Design: docs/architecture/pagination.md, ADR-0017.
//!
//! One session exists per `(provider_id, context)`. `open` on an existing key keeps the `feed_id`
//! and bumps the generation: the previous session is cancelled and every call carrying the old
//! generation fails with `Cancelled`. Page loads run in a spawned task so that all concurrent
//! `next_page` calls of one generation join the same request (single-flight): they all receive
//! the same `FeedPage`; callers must treat a repeated page as already delivered.

use std::collections::{HashMap, HashSet};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, Mutex, MutexGuard};
use std::time::{SystemTime, UNIX_EPOCH};

use futures_util::stream::{self, StreamExt};
use tokio::sync::watch;
use tokio_util::sync::CancellationToken;

use crate::data::providers::ProviderRegistry;
use crate::domain::colors::{self, CLOSE_DISTANCE};
use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{
    ErrorKind, ExclusionMode, ExclusionStatus, FeedHandle, FeedPage, FilterSupport,
    OrientationFilter, PaletteMatch, RefinementStatus, SearchQuery, SortKey, WallpaperSummary,
};
use crate::domain::provider::{BoxFuture, CancelToken, PageRequest, Provider};
use crate::domain::query::validate_color_query;
use crate::domain::tags::{self, TagExclusions};

/// Maximum remote pages fetched by one `next_page` call while local filters empty the result.
pub const LOOKAHEAD_BUDGET: u32 = 4;
/// Look-ahead for providers whose per-minute quota is at most [`SMALL_QUOTA_PER_MINUTE`]: a
/// refinement must never burn their request budget.
pub const LOOKAHEAD_BUDGET_SMALL_QUOTA: u32 = 2;
/// Per-minute quota at or below which [`LOOKAHEAD_BUDGET_SMALL_QUOTA`] applies.
pub const SMALL_QUOTA_PER_MINUTE: u32 = 30;
/// Most hidden tags sent to a provider that excludes them natively (`-tag` terms). Measured live
/// on Wallhaven 2026-12-12: 30 terms (268 characters) are accepted; more are reported `Partial`.
pub const MAX_NATIVE_EXCLUSIONS: usize = 30;
/// Longest run of native exclusion terms (`-tag` / `-"two words"`, with separators), the length
/// verified live; longer lists send what fits and report `Partial`.
pub const MAX_NATIVE_EXCLUSION_CHARS: usize = 268;
/// Palette extractions running at once during colour refinement.
const PALETTE_CONCURRENCY: usize = 6;
/// Largest OKLab distance between the requested colour and the closest palette colour of an
/// item for it to pass colour refinement. Reuses the "close" bound of `ColorMatchQuality`
/// (OQ-012): a looser bound would show visibly different wallpapers as matches.
pub const COLOR_REFINEMENT_THRESHOLD: f64 = CLOSE_DISTANCE;

/// Port to the dominant-colour extraction (implemented by `application::palette`). Used only
/// for providers whose colour filter is `LocalRefinement`.
pub trait PaletteSource: Send + Sync {
    fn palette<'a>(
        &'a self,
        item: &'a WallpaperSummary,
        cancel: &'a CancelToken,
    ) -> BoxFuture<'a, CoreResult<Vec<u32>>>;
}
/// Pages that bring only duplicates, in a row, before the feed is declared finished.
const MAX_NO_PROGRESS: u32 = 2;
/// Consecutive pages with no items at all, and no `last_page` declared by the provider, before the
/// feed is declared finished (a provider may drop every item of a page, e.g. unsupported formats).
const MAX_EMPTY_PAGES: u32 = 3;

type Flight = watch::Receiver<Option<CoreResult<FeedPage>>>;

fn lock<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(|p| p.into_inner())
}

struct SessionData {
    seen: HashSet<String>,
    next_page: u32,
    last_page: Option<u32>,
    total: Option<u64>,
    seed: Option<String>,
    end: bool,
    cap_reached: bool,
    no_progress: u32,
    empty_streak: u32,
}

struct Session {
    generation: u64,
    provider: Arc<dyn Provider>,
    /// Effective provider query (native exclusions merged into `excluded_tags`).
    query: SearchQuery,
    /// Hidden tags applied locally from each item's tags (`LocalRefinement` providers only).
    local_exclusions: TagExclusions,
    exclusion_status: Option<ExclusionStatus>,
    cancel: CancellationToken,
    data: Mutex<SessionData>,
    flight: Mutex<Option<Flight>>,
}

struct Feed {
    provider_id: String,
    context: String,
    session: Arc<Session>,
}

#[derive(Default)]
struct State {
    feeds: HashMap<u64, Feed>,
    keys: HashMap<(String, String), u64>,
    /// Latest open reserved per `(provider, context)` ([`FeedManager::reserve_open`]).
    tickets: HashMap<(String, String), u64>,
}

pub struct FeedManager {
    registry: Arc<ProviderRegistry>,
    palette: Option<Arc<dyn PaletteSource>>,
    state: Mutex<State>,
    next_id: AtomicU64,
    seed_counter: AtomicU64,
    next_ticket: AtomicU64,
}

impl FeedManager {
    pub fn new(registry: Arc<ProviderRegistry>) -> Self {
        Self {
            registry,
            palette: None,
            state: Mutex::new(State::default()),
            next_id: AtomicU64::new(1),
            seed_counter: AtomicU64::new(0),
            next_ticket: AtomicU64::new(0),
        }
    }

    /// Enables colour refinement for providers declaring `FilterSupport::LocalRefinement`.
    pub fn with_palette(mut self, palette: Arc<dyn PaletteSource>) -> Self {
        self.palette = Some(palette);
        self
    }

    /// Opens (or replaces) the session for `(provider_id, context)` without hidden tags.
    pub fn open(
        &self,
        provider_id: &str,
        context: &str,
        query: SearchQuery,
    ) -> CoreResult<FeedHandle> {
        self.open_with(provider_id, context, query, TagExclusions::default())
    }

    /// Opens (or replaces) the session for `(provider_id, context)`, honouring the user's hidden
    /// tags as the provider allows (`Capabilities::tag_exclusion`). Replacing bumps the
    /// generation and cancels in-flight requests of the previous one.
    /// Reserves the next open of `(provider_id, context)` before work that may finish out of
    /// order (reading the hidden tags). Pass the ticket to [`Self::open_reserved`]: an open whose
    /// ticket is no longer the latest is refused with `Cancelled`, so a slow earlier open can
    /// never replace a later one.
    pub fn reserve_open(&self, provider_id: &str, context: &str) -> u64 {
        let ticket = self.next_ticket.fetch_add(1, Ordering::Relaxed) + 1;
        let key = (provider_id.to_string(), context.to_string());
        lock(&self.state).tickets.insert(key, ticket);
        ticket
    }

    /// [`Self::open_with`] for a ticket from [`Self::reserve_open`].
    pub fn open_reserved(
        &self,
        ticket: u64,
        provider_id: &str,
        context: &str,
        query: SearchQuery,
        exclusions: TagExclusions,
    ) -> CoreResult<FeedHandle> {
        self.open_inner(Some(ticket), provider_id, context, query, exclusions)
    }

    pub fn open_with(
        &self,
        provider_id: &str,
        context: &str,
        query: SearchQuery,
        exclusions: TagExclusions,
    ) -> CoreResult<FeedHandle> {
        self.open_inner(None, provider_id, context, query, exclusions)
    }

    fn open_inner(
        &self,
        ticket: Option<u64>,
        provider_id: &str,
        context: &str,
        mut query: SearchQuery,
        exclusions: TagExclusions,
    ) -> CoreResult<FeedHandle> {
        let provider = self.registry.get(provider_id)?;
        let caps = &provider.descriptor().capabilities;
        if query.catalog.is_none() {
            query.catalog = caps.default_catalog;
        }
        validate_color_query(caps, &query)?;
        let (local_exclusions, exclusion_status) =
            plan_exclusions(caps.tag_exclusion, &mut query, exclusions);
        let needs_palette = (query.color.is_some()
            && caps.color_filter == FilterSupport::LocalRefinement)
            || (!query.palette.is_empty() && caps.palette_search == FilterSupport::LocalRefinement);
        if needs_palette && self.palette.is_none() {
            return Err(CoreError::new(
                ErrorKind::UnsupportedCapability,
                "colour refinement needs a palette source",
            ));
        }
        // A single-batch random feed has no paging, hence no seed to keep stable.
        let seed =
            if query.sort == SortKey::Random && caps.seeded_random && !caps.random_single_batch {
                Some(
                    query
                        .seed
                        .clone()
                        .filter(|s| !s.is_empty())
                        .unwrap_or_else(|| self.generate_seed()),
                )
            } else {
                None
            };
        let key = (provider_id.to_string(), context.to_string());
        let mut st = lock(&self.state);
        if let Some(t) = ticket
            && st.tickets.get(&key).is_some_and(|latest| *latest != t)
        {
            return Err(CoreError::cancelled());
        }
        let (feed_id, generation) = match st.keys.get(&key).copied() {
            Some(id) => {
                let prev = st.feeds.get(&id).map(|f| {
                    f.session.cancel.cancel();
                    f.session.generation
                });
                (id, prev.unwrap_or(0) + 1)
            }
            None => (self.next_id.fetch_add(1, Ordering::Relaxed), 1),
        };
        let session = Arc::new(Session {
            generation,
            provider,
            query,
            local_exclusions,
            exclusion_status,
            cancel: CancellationToken::new(),
            data: Mutex::new(SessionData {
                seen: HashSet::new(),
                next_page: 1,
                last_page: None,
                total: None,
                seed,
                end: false,
                cap_reached: false,
                no_progress: 0,
                empty_streak: 0,
            }),
            flight: Mutex::new(None),
        });
        st.keys.insert(key, feed_id);
        st.feeds.insert(
            feed_id,
            Feed {
                provider_id: provider_id.to_string(),
                context: context.to_string(),
                session,
            },
        );
        Ok(FeedHandle {
            feed_id,
            generation,
        })
    }

    /// Loads the next page. Returns `Cancelled` if `generation` is stale or the feed was closed.
    /// A failed load keeps the cursor: calling again retries the same page.
    pub async fn next_page(&self, feed_id: u64, generation: u64) -> CoreResult<FeedPage> {
        let session = {
            let st = lock(&self.state);
            match st.feeds.get(&feed_id) {
                Some(f) if f.session.generation == generation => f.session.clone(),
                _ => return Err(CoreError::cancelled()),
            }
        };
        let mut rx: Flight = {
            let mut flight = lock(&session.flight);
            match flight.as_ref() {
                Some(rx) => rx.clone(),
                None => {
                    let (tx, rx) = watch::channel(None);
                    *flight = Some(rx.clone());
                    let s = session.clone();
                    let palette = self.palette.clone();
                    tokio::spawn(async move {
                        let result = load(&s, palette.as_deref()).await;
                        // Clear before publishing so a later caller starts a fresh load.
                        lock(&s.flight).take();
                        let _ = tx.send(Some(result));
                    });
                    rx
                }
            }
        };
        loop {
            if let Some(r) = rx.borrow().clone() {
                return r;
            }
            if rx.changed().await.is_err() {
                return Err(CoreError::unexpected(
                    "page load task ended without a result",
                ));
            }
        }
    }

    pub fn close(&self, feed_id: u64) {
        let mut st = lock(&self.state);
        if let Some(feed) = st.feeds.remove(&feed_id) {
            feed.session.cancel.cancel();
            st.keys.remove(&(feed.provider_id, feed.context));
        }
    }

    /// Drops every session of a provider (credential change) so restricted results never remain.
    pub fn invalidate_provider(&self, provider_id: &str) {
        let mut st = lock(&self.state);
        let ids: Vec<u64> = st
            .feeds
            .iter()
            .filter(|(_, f)| f.provider_id == provider_id)
            .map(|(id, _)| *id)
            .collect();
        for id in ids {
            if let Some(feed) = st.feeds.remove(&id) {
                feed.session.cancel.cancel();
                st.keys.remove(&(feed.provider_id, feed.context));
            }
        }
    }

    /// 6-character `[a-zA-Z0-9]` seed derived from time and a counter (no rand dependency).
    fn generate_seed(&self) -> String {
        const ALPHABET: &[u8; 62] =
            b"abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        let nanos = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map(|d| d.as_nanos() as u64)
            .unwrap_or(0);
        let n = self.seed_counter.fetch_add(1, Ordering::Relaxed);
        // splitmix64 finaliser
        let mut z = nanos ^ n.wrapping_mul(0x9E37_79B9_7F4A_7C15);
        z = (z ^ (z >> 30)).wrapping_mul(0xBF58_476D_1CE4_E5B9);
        z = (z ^ (z >> 27)).wrapping_mul(0x94D0_49BB_1331_11EB);
        z ^= z >> 31;
        (0..6)
            .map(|_| {
                let c = ALPHABET[(z % 62) as usize] as char;
                z /= 62;
                c
            })
            .collect()
    }
}

/// Decides how hidden tags apply to a feed. Searched tags are lifted first (a search for a hidden
/// tag is not emptied by its own exclusion). `Native`: merged into `query.excluded_tags` (at most
/// [`MAX_NATIVE_EXCLUSIONS`]), except with an exact tag id, which the provider cannot combine
/// with other terms. `LocalRefinement`: returned for [`passes_local`]. Returns the local set and
/// the status reported with every page (`None` when no hidden tag applies to this provider).
pub fn plan_exclusions(
    support: FilterSupport,
    query: &mut SearchQuery,
    mut exclusions: TagExclusions,
) -> (TagExclusions, Option<ExclusionStatus>) {
    let active = exclusions.len() as u32;
    if active == 0 {
        return (TagExclusions::default(), None);
    }
    let lifted = exclusions.lift_searched(
        &query.text,
        &query.required_tags,
        query.tag_id.as_deref(),
        None,
    );
    let status = |mode| {
        Some(ExclusionStatus {
            active,
            mode,
            lifted: lifted.clone(),
        })
    };
    match support {
        // The provider shows the exact tag's own feed and cannot exclude anything from it.
        FilterSupport::Native if query.tag_id.is_some() => (
            TagExclusions::default(),
            Some(ExclusionStatus {
                active,
                mode: ExclusionMode::NotApplicable,
                lifted: Vec::new(),
            }),
        ),
        FilterSupport::Native => {
            let mut sent = 0usize;
            let mut chars = 0usize;
            let mut truncated = false;
            for name in exclusions.names() {
                if query
                    .excluded_tags
                    .iter()
                    .any(|t| tags::normalize(t) == *name)
                {
                    continue;
                }
                // `-name` or `-"multi word"`, plus one separator.
                let quotes = if name.contains(' ') { 2 } else { 0 };
                let term = name.chars().count() + 1 + quotes + 1;
                if sent == MAX_NATIVE_EXCLUSIONS || chars + term > MAX_NATIVE_EXCLUSION_CHARS {
                    truncated = true;
                    break;
                }
                query.excluded_tags.push(name.clone());
                sent += 1;
                chars += term;
            }
            let mode = if truncated {
                ExclusionMode::Partial
            } else {
                ExclusionMode::Native
            };
            (TagExclusions::default(), status(mode))
        }
        FilterSupport::LocalRefinement => (exclusions, status(ExclusionMode::LocalRefinement)),
        FilterSupport::Unsupported => (
            TagExclusions::default(),
            status(ExclusionMode::NotApplicable),
        ),
    }
}

/// Local refinement predicate: orientation (a safety net on top of the native filter), fit and
/// hidden tags (from the tags each listing item carries; items without tags pass).
fn passes_local(query: &SearchQuery, hidden: &TagExclusions, item: &WallpaperSummary) -> bool {
    if !hidden.is_empty() && hidden.hides(&item.tags) {
        return false;
    }
    let orientation_ok = match query.orientation {
        OrientationFilter::Any => true,
        OrientationFilter::Portrait => item.height > item.width,
        OrientationFilter::Landscape => item.width > item.height,
        OrientationFilter::Square => item.width == item.height,
    };
    orientation_ok
        && query
            .fit
            .as_ref()
            .is_none_or(|f| crate::domain::fit::accepts(f, item.width, item.height))
}

/// Keeps the items whose palette matches `targets` (`mode`: any or every colour within the
/// "close" bound, `colors::palette_score` with equal weights). Extraction runs with bounded
/// concurrency and stops on cancellation. Returns the kept items (order preserved) and the
/// discarded count.
async fn refine_by_palette(
    s: &Session,
    palette: &dyn PaletteSource,
    targets: &[u32],
    mode: PaletteMatch,
    items: Vec<WallpaperSummary>,
) -> CoreResult<(Vec<WallpaperSummary>, u32)> {
    let cancel = &s.cancel;
    let checked: Vec<(WallpaperSummary, bool)> = stream::iter(items)
        .map(|item| async move {
            let verdict = tokio::select! {
                _ = cancel.cancelled() => Err(CoreError::cancelled()),
                r = palette.palette(&item, cancel) => r,
            };
            // A failed extraction keeps the item out (counted as discarded), except when the
            // whole feed is being cancelled.
            match verdict {
                Ok(colors) => {
                    let weighted = colors::uniform_weights(&colors);
                    let ok = colors::palette_score(targets, &weighted, mode).is_some();
                    Ok((item, ok))
                }
                Err(e) if e.is_cancelled() => Err(e),
                Err(e) => {
                    tracing::debug!(kind = ?e.kind, "palette extraction failed; item discarded");
                    Ok((item, false))
                }
            }
        })
        .buffered(PALETTE_CONCURRENCY)
        .collect::<Vec<CoreResult<_>>>()
        .await
        .into_iter()
        .collect::<CoreResult<_>>()?;
    let mut kept = Vec::new();
    let mut dropped = 0u32;
    for (item, ok) in checked {
        if ok {
            kept.push(item);
        } else {
            dropped += 1;
        }
    }
    Ok((kept, dropped))
}

async fn load(s: &Session, palette: Option<&dyn PaletteSource>) -> CoreResult<FeedPage> {
    let caps = &s.provider.descriptor().capabilities;
    let budget = match s.provider.descriptor().quota {
        Some(q) if q.per_minute <= SMALL_QUOTA_PER_MINUTE => LOOKAHEAD_BUDGET_SMALL_QUOTA,
        _ => LOOKAHEAD_BUDGET,
    };
    let color_target: Option<(Vec<u32>, PaletteMatch)> = match s.query.color {
        Some(c) if caps.color_filter == FilterSupport::LocalRefinement => {
            Some((vec![c], PaletteMatch::Any))
        }
        _ if !s.query.palette.is_empty()
            && caps.palette_search == FilterSupport::LocalRefinement =>
        {
            Some((s.query.palette.clone(), s.query.palette_match))
        }
        _ => None,
    };
    let single_batch = s.query.sort == SortKey::Random && caps.random_single_batch;
    let mut color_refined = false;
    let mut out: Vec<WallpaperSummary> = Vec::new();
    let mut scanned = 0u32;
    let mut discarded = 0u32;
    let mut last_fetched = 0u32;
    loop {
        if s.cancel.is_cancelled() {
            return Err(CoreError::cancelled());
        }
        let (page_no, seed) = {
            let mut d = lock(&s.data);
            if d.end {
                break;
            }
            if caps.max_page.is_some_and(|cap| d.next_page > cap) {
                // Never request beyond the cap.
                d.end = true;
                d.cap_reached = true;
                break;
            }
            (d.next_page, d.seed.clone())
        };
        let request = match seed {
            Some(seed) => PageRequest::Seeded {
                seed,
                page: page_no,
            },
            None => PageRequest::Page(page_no),
        };
        let page = s.provider.search(&s.query, request, &s.cancel).await?;
        // Never publish a result that arrived after the session was replaced or closed.
        if s.cancel.is_cancelled() {
            return Err(CoreError::cancelled());
        }
        scanned += 1;
        last_fetched = page_no;
        let raw = page.items.len();
        let declared_last = page.last_page.is_some();
        let mut fresh = 0usize;
        let mut candidates: Vec<WallpaperSummary> = Vec::new();
        {
            let mut d = lock(&s.data);
            d.next_page = page_no + 1;
            d.last_page = page.last_page.or(d.last_page);
            d.total = page.total.or(d.total);
            if s.query.sort == SortKey::Random
                && let Some(echo) = page.seed.clone()
            {
                d.seed = Some(echo);
            }
            for item in page.items {
                if !d.seen.insert(item.key.external_id.clone()) {
                    continue;
                }
                fresh += 1;
                if passes_local(&s.query, &s.local_exclusions, &item) {
                    candidates.push(item);
                } else {
                    discarded += 1;
                }
            }
            if raw > 0 && fresh == 0 {
                d.no_progress += 1;
            } else {
                d.no_progress = 0;
            }
            if raw == 0 {
                d.empty_streak += 1;
            } else {
                d.empty_streak = 0;
            }
            if (raw == 0 && (declared_last || d.empty_streak >= MAX_EMPTY_PAGES))
                || d.last_page.is_some_and(|l| page_no >= l)
                || d.no_progress >= MAX_NO_PROGRESS
                || single_batch
            {
                d.end = true;
            } else if caps.max_page.is_some_and(|cap| page_no >= cap)
                && raw >= caps.page_size as usize
            {
                // Full page at the plan cap: the catalogue continues but the plan stops here.
                d.end = true;
                d.cap_reached = true;
            }
        }
        if let (Some((targets, mode)), Some(source)) = (&color_target, palette) {
            color_refined = true;
            let (kept, dropped) = refine_by_palette(s, source, targets, *mode, candidates).await?;
            // Never publish a result that arrived after the session was replaced or closed.
            if s.cancel.is_cancelled() {
                return Err(CoreError::cancelled());
            }
            discarded += dropped;
            candidates = kept;
        }
        out.extend(candidates);
        let end = lock(&s.data).end;
        if end || !out.is_empty() || scanned >= budget {
            break;
        }
    }
    let d = lock(&s.data);
    let budget_exhausted = out.is_empty() && !d.end && scanned >= budget;
    let fit_refined = s.query.fit.is_some() && caps.fit_screen == FilterSupport::LocalRefinement;
    let hidden_refined = !s.local_exclusions.is_empty();
    let refined =
        fit_refined || color_refined || hidden_refined || discarded > 0 || budget_exhausted;
    Ok(FeedPage {
        generation: s.generation,
        items: out,
        page: if last_fetched == 0 {
            d.next_page.saturating_sub(1)
        } else {
            last_fetched
        },
        last_page: d.last_page,
        total: d.total,
        end_reached: d.end,
        page_cap_reached: d.cap_reached,
        refinement: refined.then_some(RefinementStatus {
            pages_scanned: scanned,
            items_discarded: discarded,
            budget_exhausted,
        }),
        exclusions: s.exclusion_status.clone(),
    })
}
