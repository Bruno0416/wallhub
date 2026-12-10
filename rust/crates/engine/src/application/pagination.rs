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

use tokio::sync::watch;
use tokio_util::sync::CancellationToken;

use crate::data::providers::ProviderRegistry;
use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{
    FeedHandle, FeedPage, OrientationFilter, RefinementStatus, SearchQuery, SortKey,
    WallpaperSummary,
};
use crate::domain::provider::{PageRequest, Provider};

/// Maximum remote pages fetched by one `next_page` call while local filters empty the result.
pub const LOOKAHEAD_BUDGET: u32 = 4;
/// Pages that bring only duplicates, in a row, before the feed is declared finished.
const MAX_NO_PROGRESS: u32 = 2;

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
    no_progress: u32,
}

struct Session {
    generation: u64,
    provider: Arc<dyn Provider>,
    query: SearchQuery,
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
}

pub struct FeedManager {
    registry: Arc<ProviderRegistry>,
    state: Mutex<State>,
    next_id: AtomicU64,
    seed_counter: AtomicU64,
}

impl FeedManager {
    pub fn new(registry: Arc<ProviderRegistry>) -> Self {
        Self {
            registry,
            state: Mutex::new(State::default()),
            next_id: AtomicU64::new(1),
            seed_counter: AtomicU64::new(0),
        }
    }

    /// Opens (or replaces) the session for `(provider_id, context)`. Replacing bumps the
    /// generation and cancels in-flight requests of the previous one.
    pub fn open(
        &self,
        provider_id: &str,
        context: &str,
        query: SearchQuery,
    ) -> CoreResult<FeedHandle> {
        let provider = self.registry.get(provider_id)?;
        let seed = if query.sort == SortKey::Random {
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
            cancel: CancellationToken::new(),
            data: Mutex::new(SessionData {
                seen: HashSet::new(),
                next_page: 1,
                last_page: None,
                total: None,
                seed,
                end: false,
                no_progress: 0,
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
                    tokio::spawn(async move {
                        let result = load(&s).await;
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

/// Local refinement predicate: orientation (a safety net on top of the native filter) and fit.
fn passes_local(query: &SearchQuery, item: &WallpaperSummary) -> bool {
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

async fn load(s: &Session) -> CoreResult<FeedPage> {
    let mut out: Vec<WallpaperSummary> = Vec::new();
    let mut scanned = 0u32;
    let mut discarded = 0u32;
    let mut last_fetched = 0u32;
    loop {
        if s.cancel.is_cancelled() {
            return Err(CoreError::cancelled());
        }
        let (page_no, seed) = {
            let d = lock(&s.data);
            if d.end {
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
        let mut fresh = 0usize;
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
                if passes_local(&s.query, &item) {
                    out.push(item);
                } else {
                    discarded += 1;
                }
            }
            if raw > 0 && fresh == 0 {
                d.no_progress += 1;
            } else {
                d.no_progress = 0;
            }
            if raw == 0
                || d.last_page.is_some_and(|l| page_no >= l)
                || d.no_progress >= MAX_NO_PROGRESS
            {
                d.end = true;
            }
        }
        let end = lock(&s.data).end;
        if end || !out.is_empty() || scanned >= LOOKAHEAD_BUDGET {
            break;
        }
    }
    let d = lock(&s.data);
    let budget_exhausted = out.is_empty() && !d.end && scanned >= LOOKAHEAD_BUDGET;
    let refined = s.query.fit.is_some() || discarded > 0 || budget_exhausted;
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
        refinement: refined.then_some(RefinementStatus {
            pages_scanned: scanned,
            items_discarded: discarded,
            budget_exhausted,
        }),
    })
}
