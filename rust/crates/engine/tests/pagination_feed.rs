//! FeedManager behaviour with a scripted fake provider (no network).

use std::sync::atomic::{AtomicUsize, Ordering};
use std::sync::{Arc, Mutex};
use std::time::Duration;

use engine::application::pagination::{
    FeedManager, LOOKAHEAD_BUDGET, MAX_NATIVE_EXCLUSION_CHARS, MAX_NATIVE_EXCLUSIONS,
};
use engine::data::providers::{BoxFuture, PageRequest, Provider, ProviderRegistry};
use engine::domain::model::*;
use engine::domain::tags::{TagExclusions, normalize};
use engine::{CoreError, CoreResult};
use tokio_util::sync::CancellationToken;

type Script = dyn Fn(&SearchQuery, &PageRequest, usize) -> CoreResult<SearchPage> + Send + Sync;

struct Fake {
    descriptor: ProviderDescriptor,
    script: Box<Script>,
    calls: Mutex<Vec<PageRequest>>,
    /// Delay per query text, to script out-of-order completion.
    delays: Vec<(String, u64)>,
    count: AtomicUsize,
}

impl Provider for Fake {
    fn descriptor(&self) -> &ProviderDescriptor {
        &self.descriptor
    }
    fn search<'a>(
        &'a self,
        query: &'a SearchQuery,
        page: PageRequest,
        _cancel: &'a CancellationToken, // deliberately ignored: worst case provider
    ) -> BoxFuture<'a, CoreResult<SearchPage>> {
        Box::pin(async move {
            let n = self.count.fetch_add(1, Ordering::SeqCst);
            self.calls.lock().unwrap().push(page.clone());
            if let Some((_, ms)) = self.delays.iter().find(|(t, _)| *t == query.text) {
                tokio::time::sleep(Duration::from_millis(*ms)).await;
            }
            (self.script)(query, &page, n)
        })
    }
    fn detail<'a>(
        &'a self,
        _: &'a str,
        _: &'a CancellationToken,
    ) -> BoxFuture<'a, CoreResult<WallpaperDetail>> {
        Box::pin(async { Err(CoreError::unexpected("unused")) })
    }
    fn validate_credential<'a>(&'a self, _: &'a str) -> BoxFuture<'a, CoreResult<bool>> {
        Box::pin(async { Ok(true) })
    }
    fn is_image_url(&self, _: &str) -> bool {
        false
    }
}

fn item(provider: &str, id: &str, w: u32, h: u32) -> WallpaperSummary {
    WallpaperSummary {
        key: WallpaperKey {
            provider_id: provider.into(),
            external_id: id.into(),
        },
        width: w,
        height: h,
        file_size: None,
        mime: None,
        category: None,
        rating: ContentRating::Safe,
        thumb_url: String::new(),
        preview_url: String::new(),
        original_url: String::new(),
        page_url: String::new(),
        source_url: None,
        colors: vec![],
        favorites: None,
        views: None,
        created_at: None,
        md5: None,
        attribution: None,
        tones: Vec::new(),
        download_availability: None,
        tags: Vec::new(),
    }
}

fn page_of(
    ids: Vec<String>,
    page: u32,
    last: u32,
    w: u32,
    h: u32,
    seed: Option<&str>,
) -> SearchPage {
    SearchPage {
        items: ids.iter().map(|i| item("fake", i, w, h)).collect(),
        page,
        last_page: Some(last),
        total: None,
        seed: seed.map(str::to_string),
    }
}

fn page_no(r: &PageRequest) -> u32 {
    match r {
        PageRequest::Page(n) | PageRequest::Seeded { page: n, .. } => *n,
    }
}

fn fake_descriptor(id: &str) -> ProviderDescriptor {
    let mut d = engine::data::providers::wallhaven::descriptor();
    d.id = id.into();
    d
}

fn setup_with(
    id: &str,
    delays: Vec<(String, u64)>,
    script: Box<Script>,
) -> (Arc<Fake>, FeedManager) {
    let fake = Arc::new(Fake {
        descriptor: fake_descriptor(id),
        script,
        calls: Mutex::new(vec![]),
        delays,
        count: AtomicUsize::new(0),
    });
    let mut reg = ProviderRegistry::empty();
    reg.register(fake.clone());
    (fake, FeedManager::new(Arc::new(reg)))
}

/// 24 items per page, ids `{text}-{page}-{i}`, `last` pages in total.
fn standard(last: u32) -> Box<Script> {
    Box::new(move |q, r, _| {
        let p = page_no(r);
        if p > last {
            return Ok(page_of(vec![], p, last, 1920, 1080, None));
        }
        let ids = (0..24).map(|i| format!("{}-{p}-{i}", q.text)).collect();
        Ok(page_of(ids, p, last, 1920, 1080, None))
    })
}

fn q(text: &str) -> SearchQuery {
    SearchQuery {
        text: text.into(),
        ..Default::default()
    }
}

#[tokio::test]
async fn pages_of_24_with_independent_cursor() {
    let (fake, fm) = setup_with("fake", vec![], standard(3));
    let h = fm.open("fake", "explore", q("a")).unwrap();
    let p1 = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(
        (
            p1.items.len(),
            p1.page,
            p1.last_page,
            p1.end_reached,
            p1.generation
        ),
        (24, 1, Some(3), false, h.generation)
    );
    let p2 = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!((p2.items.len(), p2.page), (24, 2));
    assert_eq!(
        *fake.calls.lock().unwrap(),
        vec![PageRequest::Page(1), PageRequest::Page(2)]
    );
    assert!(p1.refinement.is_none());
}

#[tokio::test]
async fn end_detection_from_last_page_and_empty() {
    let (fake, fm) = setup_with("fake", vec![], standard(2));
    let h = fm.open("fake", "c", q("a")).unwrap();
    assert!(
        !fm.next_page(h.feed_id, h.generation)
            .await
            .unwrap()
            .end_reached
    );
    let last = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert!(last.end_reached && last.items.len() == 24);
    let after = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert!(after.end_reached && after.items.is_empty());
    assert_eq!(
        fake.calls.lock().unwrap().len(),
        2,
        "no request after the end"
    );

    let (_f, fm) = setup_with(
        "fake",
        vec![],
        Box::new(|_, r, _| Ok(page_of(vec![], page_no(r), 9, 1, 1, None))),
    );
    let h = fm.open("fake", "c", q("a")).unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert!(p.end_reached && p.items.is_empty());
}

#[tokio::test]
async fn dedup_across_pages() {
    let (_f, fm) = setup_with(
        "fake",
        vec![],
        Box::new(|_, r, _| {
            let p = page_no(r);
            // page 2 repeats the last 10 ids of page 1 and adds 14 new ones
            let ids = (0..24).map(|i| format!("id{}", (p - 1) * 14 + i)).collect();
            Ok(page_of(ids, p, 5, 1920, 1080, None))
        }),
    );
    let h = fm.open("fake", "c", q("")).unwrap();
    let a = fm.next_page(h.feed_id, h.generation).await.unwrap();
    let b = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!((a.items.len(), b.items.len()), (24, 14));
    let mut all: Vec<_> = a
        .items
        .iter()
        .chain(&b.items)
        .map(|i| i.key.external_id.clone())
        .collect();
    all.sort();
    all.dedup();
    assert_eq!(all.len(), 38);
}

#[tokio::test]
async fn pages_with_only_duplicates_end_the_feed() {
    let (fake, fm) = setup_with(
        "fake",
        vec![],
        Box::new(|_, r, _| {
            let ids = (0..24).map(|i| format!("same{i}")).collect();
            Ok(page_of(ids, page_no(r), 50, 1920, 1080, None))
        }),
    );
    let h = fm.open("fake", "c", q("")).unwrap();
    let first = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(first.items.len(), 24);
    let second = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert!(second.items.is_empty() && second.end_reached);
    assert!(fake.calls.lock().unwrap().len() <= 1 + LOOKAHEAD_BUDGET as usize);
}

#[tokio::test]
async fn mountains_then_cyberpunk_out_of_order() {
    // "mountains" answers slowly, "cyberpunk" quickly: the late answer must never surface.
    let (fake, fm) = setup_with("fake", vec![("mountains".into(), 250)], standard(5));
    let a = fm.open("fake", "explore", q("mountains")).unwrap();
    let fm = Arc::new(fm);
    let fm2 = fm.clone();
    let slow = tokio::spawn(async move { fm2.next_page(a.feed_id, a.generation).await });
    tokio::time::sleep(Duration::from_millis(30)).await;
    let b = fm.open("fake", "explore", q("cyberpunk")).unwrap();
    assert_eq!(b.feed_id, a.feed_id);
    assert!(b.generation > a.generation);
    let fast = fm.next_page(b.feed_id, b.generation).await.unwrap();
    assert!(
        fast.items
            .iter()
            .all(|i| i.key.external_id.starts_with("cyberpunk"))
    );
    let late = slow.await.unwrap();
    assert_eq!(late.unwrap_err().kind, ErrorKind::Cancelled);
    // old generation is refused afterwards, new one keeps working
    assert_eq!(
        fm.next_page(a.feed_id, a.generation)
            .await
            .unwrap_err()
            .kind,
        ErrorKind::Cancelled
    );
    let next = fm.next_page(b.feed_id, b.generation).await.unwrap();
    assert!(
        next.items
            .iter()
            .all(|i| i.key.external_id.starts_with("cyberpunk-2-"))
    );
    assert_eq!(fake.calls.lock().unwrap().len(), 3);
}

#[tokio::test]
async fn closed_and_unknown_feeds_are_cancelled() {
    let (_f, fm) = setup_with("fake", vec![], standard(3));
    let h = fm.open("fake", "c", q("a")).unwrap();
    fm.close(h.feed_id);
    assert_eq!(
        fm.next_page(h.feed_id, h.generation)
            .await
            .unwrap_err()
            .kind,
        ErrorKind::Cancelled
    );
    assert_eq!(
        fm.next_page(999, 1).await.unwrap_err().kind,
        ErrorKind::Cancelled
    );
    assert_eq!(
        fm.open("nope", "c", q("a")).unwrap_err().kind,
        ErrorKind::NotFound
    );
    // reopening after close gives a fresh working feed
    let h2 = fm.open("fake", "c", q("a")).unwrap();
    assert_eq!(
        fm.next_page(h2.feed_id, h2.generation).await.unwrap().page,
        1
    );
}

#[tokio::test]
async fn close_while_in_flight_never_succeeds_late() {
    let (_f, fm) = setup_with("fake", vec![("a".into(), 150)], standard(3));
    let fm = Arc::new(fm);
    let h = fm.open("fake", "c", q("a")).unwrap();
    let fm2 = fm.clone();
    let t = tokio::spawn(async move { fm2.next_page(h.feed_id, h.generation).await });
    tokio::time::sleep(Duration::from_millis(20)).await;
    fm.close(h.feed_id);
    assert_eq!(t.await.unwrap().unwrap_err().kind, ErrorKind::Cancelled);
}

#[tokio::test]
async fn single_flight_joins_concurrent_calls() {
    let (fake, fm) = setup_with("fake", vec![("a".into(), 100)], standard(5));
    let h = fm.open("fake", "c", q("a")).unwrap();
    let (x, y, z) = tokio::join!(
        fm.next_page(h.feed_id, h.generation),
        fm.next_page(h.feed_id, h.generation),
        fm.next_page(h.feed_id, h.generation),
    );
    let (x, y, z) = (x.unwrap(), y.unwrap(), z.unwrap());
    assert_eq!(fake.calls.lock().unwrap().len(), 1, "one remote request");
    assert_eq!((&x, &y), (&y, &z));
    assert_eq!(x.items.len(), 24);
    // the next call moves on to page 2
    assert_eq!(fm.next_page(h.feed_id, h.generation).await.unwrap().page, 2);
}

#[tokio::test]
async fn random_seed_is_generated_once_and_kept() {
    let (fake, fm) = setup_with("fake", vec![], standard(5));
    let query = SearchQuery {
        sort: SortKey::Random,
        ..Default::default()
    };
    let h = fm.open("fake", "c", query.clone()).unwrap();
    for _ in 0..3 {
        fm.next_page(h.feed_id, h.generation).await.unwrap();
    }
    let seeds: Vec<String> = fake
        .calls
        .lock()
        .unwrap()
        .iter()
        .map(|r| match r {
            PageRequest::Seeded { seed, .. } => seed.clone(),
            other => panic!("expected seeded request, got {other:?}"),
        })
        .collect();
    assert_eq!(seeds.len(), 3);
    assert!(seeds.iter().all(|s| *s == seeds[0]));
    assert!(seeds[0].len() == 6 && seeds[0].bytes().all(|b| b.is_ascii_alphanumeric()));
    // another session gets its own seed
    let h2 = fm.open("fake", "other", query).unwrap();
    fm.next_page(h2.feed_id, h2.generation).await.unwrap();
    let calls = fake.calls.lock().unwrap();
    assert_ne!(
        calls[3],
        PageRequest::Seeded {
            seed: seeds[0].clone(),
            page: 1
        }
    );
}

#[tokio::test]
async fn user_seed_is_used_and_api_echo_is_adopted() {
    let (fake, fm) = setup_with(
        "fake",
        vec![],
        Box::new(|_, r, _| {
            let ids = (0..24).map(|i| format!("p{}-{i}", page_no(r))).collect();
            Ok(page_of(ids, page_no(r), 9, 1, 1, Some("ECHOed1")))
        }),
    );
    let query = SearchQuery {
        sort: SortKey::Random,
        seed: Some("mine12".into()),
        ..Default::default()
    };
    let h = fm.open("fake", "c", query).unwrap();
    fm.next_page(h.feed_id, h.generation).await.unwrap();
    fm.next_page(h.feed_id, h.generation).await.unwrap();
    let calls = fake.calls.lock().unwrap();
    assert_eq!(
        calls[0],
        PageRequest::Seeded {
            seed: "mine12".into(),
            page: 1
        }
    );
    assert_eq!(
        calls[1],
        PageRequest::Seeded {
            seed: "ECHOed1".into(),
            page: 2
        }
    );
}

#[tokio::test]
async fn non_random_sort_never_uses_a_seed() {
    let (fake, fm) = setup_with("fake", vec![], standard(5));
    let h = fm.open("fake", "c", q("a")).unwrap();
    fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(fake.calls.lock().unwrap()[0], PageRequest::Page(1));
}

#[tokio::test]
async fn failed_page_keeps_cursor_and_delivered_items() {
    let (fake, fm) = setup_with(
        "fake",
        vec![],
        Box::new(|query, r, n| {
            if n == 1 {
                return Err(CoreError::new(ErrorKind::ConnectionFailure, "boom"));
            }
            standard(5)(query, r, n)
        }),
    );
    let h = fm.open("fake", "c", q("a")).unwrap();
    let p1 = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(p1.items.len(), 24);
    let err = fm.next_page(h.feed_id, h.generation).await.unwrap_err();
    assert_eq!(err.kind, ErrorKind::ConnectionFailure);
    let retry = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(retry.page, 2);
    assert!(
        retry
            .items
            .iter()
            .all(|i| i.key.external_id.starts_with("a-2-"))
    );
    let pages: Vec<u32> = fake.calls.lock().unwrap().iter().map(page_no).collect();
    assert_eq!(pages, vec![1, 2, 2], "the failed page is requested again");
}

#[tokio::test]
async fn refinement_budget_is_bounded_and_resumable() {
    // Everything is landscape; the user asked for portrait, filtered locally.
    let (fake, fm) = setup_with("fake", vec![], standard(40));
    let query = SearchQuery {
        orientation: OrientationFilter::Portrait,
        ..q("a")
    };
    let h = fm.open("fake", "c", query).unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert!(p.items.is_empty() && !p.end_reached);
    let r = p.refinement.unwrap();
    assert_eq!(
        (r.pages_scanned, r.items_discarded, r.budget_exhausted),
        (LOOKAHEAD_BUDGET, 24 * LOOKAHEAD_BUDGET, true)
    );
    assert_eq!(fake.calls.lock().unwrap().len(), LOOKAHEAD_BUDGET as usize);
    // continuing resumes after the scanned pages
    fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(
        page_no(&fake.calls.lock().unwrap()[LOOKAHEAD_BUDGET as usize]),
        LOOKAHEAD_BUDGET + 1
    );
}

#[tokio::test]
async fn refinement_keeps_matching_items_and_reports_discards() {
    let (_f, fm) = setup_with(
        "fake",
        vec![],
        Box::new(|_, r, _| {
            let p = page_no(r);
            let mut page = page_of(
                (0..24).map(|i| format!("{p}-{i}")).collect(),
                p,
                9,
                1920,
                1080,
                None,
            );
            for it in page.items.iter_mut().take(6) {
                std::mem::swap(&mut it.width, &mut it.height); // 6 portrait items
            }
            Ok(page)
        }),
    );
    let query = SearchQuery {
        orientation: OrientationFilter::Portrait,
        ..q("a")
    };
    let h = fm.open("fake", "c", query).unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(p.items.len(), 6);
    assert!(p.items.iter().all(|i| i.height > i.width));
    let r = p.refinement.unwrap();
    assert_eq!(
        (r.pages_scanned, r.items_discarded, r.budget_exhausted),
        (1, 18, false)
    );
}

#[tokio::test]
async fn invalidate_provider_drops_only_that_provider() {
    let a = Arc::new(Fake {
        descriptor: fake_descriptor("alpha"),
        script: standard(5),
        calls: Mutex::new(vec![]),
        delays: vec![("slow".into(), 150)],
        count: AtomicUsize::new(0),
    });
    let b = Arc::new(Fake {
        descriptor: fake_descriptor("beta"),
        script: standard(5),
        calls: Mutex::new(vec![]),
        delays: vec![],
        count: AtomicUsize::new(0),
    });
    let mut reg = ProviderRegistry::empty();
    reg.register(a.clone());
    reg.register(b.clone());
    let fm = Arc::new(FeedManager::new(Arc::new(reg)));
    let ha = fm.open("alpha", "c1", q("slow")).unwrap();
    let ha2 = fm.open("alpha", "c2", q("x")).unwrap();
    let hb = fm.open("beta", "c1", q("x")).unwrap();
    assert_ne!(ha.feed_id, ha2.feed_id);
    fm.next_page(ha2.feed_id, ha2.generation).await.unwrap();
    let fm2 = fm.clone();
    let inflight = tokio::spawn(async move { fm2.next_page(ha.feed_id, ha.generation).await });
    tokio::time::sleep(Duration::from_millis(20)).await;
    fm.invalidate_provider("alpha");
    assert_eq!(
        inflight.await.unwrap().unwrap_err().kind,
        ErrorKind::Cancelled
    );
    assert_eq!(
        fm.next_page(ha2.feed_id, ha2.generation)
            .await
            .unwrap_err()
            .kind,
        ErrorKind::Cancelled
    );
    assert!(fm.next_page(hb.feed_id, hb.generation).await.is_ok());
    // a fresh session starts from page 1 again
    let fresh = fm.open("alpha", "c2", q("x")).unwrap();
    assert_eq!(
        fm.next_page(fresh.feed_id, fresh.generation)
            .await
            .unwrap()
            .page,
        1
    );
}

#[tokio::test]
async fn contexts_are_independent_per_provider() {
    let (fake, fm) = setup_with("fake", vec![], standard(5));
    let a = fm.open("fake", "explore", q("a")).unwrap();
    let b = fm.open("fake", "search", q("b")).unwrap();
    assert_ne!(a.feed_id, b.feed_id);
    fm.next_page(a.feed_id, a.generation).await.unwrap();
    fm.next_page(a.feed_id, a.generation).await.unwrap();
    let pb = fm.next_page(b.feed_id, b.generation).await.unwrap();
    assert_eq!(pb.page, 1, "pagination state is per session");
    assert_eq!(fake.calls.lock().unwrap().len(), 3);
}

#[tokio::test]
async fn reopen_resets_cursor_and_dedup() {
    let (_f, fm) = setup_with("fake", vec![], standard(5));
    let a = fm.open("fake", "c", q("a")).unwrap();
    fm.next_page(a.feed_id, a.generation).await.unwrap();
    let b = fm.open("fake", "c", q("a")).unwrap();
    assert_eq!(b.generation, a.generation + 1);
    let p = fm.next_page(b.feed_id, b.generation).await.unwrap();
    assert_eq!((p.page, p.items.len()), (1, 24));
}

// ---- v0.2.0: page cap, single batch, catalogue default, colour refinement -----------------------

use engine::application::pagination::{LOOKAHEAD_BUDGET_SMALL_QUOTA, PaletteSource};

fn setup_caps(
    caps: impl FnOnce(&mut ProviderDescriptor),
    script: Box<Script>,
    palette: Option<Arc<dyn PaletteSource>>,
) -> (Arc<Fake>, FeedManager) {
    let mut d = fake_descriptor("fake");
    caps(&mut d);
    let fake = Arc::new(Fake {
        descriptor: d,
        script,
        calls: Mutex::new(vec![]),
        delays: vec![],
        count: AtomicUsize::new(0),
    });
    let mut reg = ProviderRegistry::empty();
    reg.register(fake.clone());
    let fm = FeedManager::new(Arc::new(reg));
    let fm = match palette {
        Some(p) => fm.with_palette(p),
        None => fm,
    };
    (fake, fm)
}

#[tokio::test]
async fn page_cap_reached_flag_after_full_last_allowed_page() {
    let (fake, fm) = setup_caps(|d| d.capabilities.max_page = Some(2), standard(100), None);
    let h = fm.open("fake", "c", q("a")).unwrap();
    let p1 = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert!(!p1.end_reached && !p1.page_cap_reached);
    let p2 = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(p2.page, 2);
    assert_eq!(p2.items.len(), 24);
    assert!(p2.end_reached && p2.page_cap_reached);
    // Further calls never request page 3.
    let p3 = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert!(p3.items.is_empty() && p3.end_reached && p3.page_cap_reached);
    let pages: Vec<u32> = fake.calls.lock().unwrap().iter().map(page_no).collect();
    assert_eq!(pages, vec![1, 2]);
}

#[tokio::test]
async fn short_page_before_cap_is_a_normal_end() {
    let script: Box<Script> = Box::new(|q, r, _| {
        let p = page_no(r);
        let n = if p == 2 { 5 } else { 24 };
        let ids = (0..n).map(|i| format!("{}-{p}-{i}", q.text)).collect();
        Ok(SearchPage {
            items: page_of(ids, p, 0, 1920, 1080, None).items,
            page: p,
            last_page: None,
            total: None,
            seed: None,
        })
    });
    let (_fake, fm) = setup_caps(|d| d.capabilities.max_page = Some(10), script, None);
    let h = fm.open("fake", "c", q("a")).unwrap();
    fm.next_page(h.feed_id, h.generation).await.unwrap();
    let p2 = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(p2.items.len(), 5);
    // A short page is the plan's own end only when it is empty; the cap is not involved.
    assert!(!p2.page_cap_reached);
}

#[tokio::test]
async fn empty_page_before_cap_ends_without_cap_flag() {
    let (_fake, fm) = setup_caps(|d| d.capabilities.max_page = Some(10), standard(1), None);
    let h = fm.open("fake", "c", q("a")).unwrap();
    let p1 = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert!(p1.end_reached && !p1.page_cap_reached);
}

#[tokio::test]
async fn random_single_batch_makes_one_request_and_ends() {
    let (fake, fm) = setup_caps(
        |d| {
            d.capabilities.random_single_batch = true;
            d.capabilities.seeded_random = false;
        },
        standard(50),
        None,
    );
    let query = SearchQuery {
        sort: SortKey::Random,
        ..q("a")
    };
    let h = fm.open("fake", "c", query.clone()).unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(p.items.len(), 24);
    assert!(p.end_reached && !p.page_cap_reached);
    let again = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert!(again.items.is_empty() && again.end_reached);
    assert_eq!(fake.calls.lock().unwrap().len(), 1);
    assert_eq!(fake.calls.lock().unwrap()[0], PageRequest::Page(1));
    // Reshuffle: a new open fetches a fresh batch.
    let h2 = fm.open("fake", "c", query).unwrap();
    let p = fm.next_page(h2.feed_id, h2.generation).await.unwrap();
    assert_eq!(p.items.len(), 24);
    assert_eq!(fake.calls.lock().unwrap().len(), 2);
}

#[tokio::test]
async fn default_catalog_is_injected_when_missing() {
    let seen = Arc::new(Mutex::new(Vec::<Option<Catalog>>::new()));
    let s = seen.clone();
    let script: Box<Script> = Box::new(move |q, r, _| {
        s.lock().unwrap().push(q.catalog);
        Ok(page_of(
            vec![format!("x{}", page_no(r))],
            page_no(r),
            9,
            1,
            1,
            None,
        ))
    });
    let (_fake, fm) = setup_caps(
        |d| {
            d.capabilities.catalogs = vec![Catalog::Mobile, Catalog::Desktop];
            d.capabilities.default_catalog = Some(Catalog::Mobile);
        },
        script,
        None,
    );
    let h = fm.open("fake", "c", q("a")).unwrap();
    fm.next_page(h.feed_id, h.generation).await.unwrap();
    let explicit = SearchQuery {
        catalog: Some(Catalog::Desktop),
        ..q("a")
    };
    let h = fm.open("fake", "d", explicit).unwrap();
    fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(
        *seen.lock().unwrap(),
        vec![Some(Catalog::Mobile), Some(Catalog::Desktop)]
    );
}

/// Palette by external id: `red-*` close to the target, `blue-*` far, `bad-*` fails to load.
struct FakePalette {
    started: AtomicUsize,
    gate: Option<Duration>,
}

impl PaletteSource for FakePalette {
    fn palette<'a>(
        &'a self,
        item: &'a WallpaperSummary,
        cancel: &'a CancellationToken,
    ) -> BoxFuture<'a, CoreResult<Vec<u32>>> {
        Box::pin(async move {
            self.started.fetch_add(1, Ordering::SeqCst);
            if let Some(d) = self.gate {
                tokio::select! {
                    _ = cancel.cancelled() => return Err(CoreError::cancelled()),
                    _ = tokio::time::sleep(d) => {}
                }
            }
            let id = &item.key.external_id;
            if id.contains("bad") {
                Err(CoreError::new(ErrorKind::InvalidResponse, "no palette"))
            } else if id.contains("red") {
                Ok(vec![0x0000ff, 0xff0102])
            } else {
                Ok(vec![0x0000ff])
            }
        })
    }
}

fn palette(gate: Option<Duration>) -> Arc<FakePalette> {
    Arc::new(FakePalette {
        started: AtomicUsize::new(0),
        gate,
    })
}

fn local_color(d: &mut ProviderDescriptor) {
    d.capabilities.color_filter = FilterSupport::LocalRefinement;
}

fn colour_query() -> SearchQuery {
    SearchQuery {
        color: Some(0xff0000),
        ..q("a")
    }
}

/// Per page: 2 red, 1 blue, 1 bad.
fn mixed(last: u32) -> Box<Script> {
    Box::new(move |_, r, _| {
        let p = page_no(r);
        let ids = vec![
            format!("red-{p}-0"),
            format!("blue-{p}-1"),
            format!("bad-{p}-2"),
            format!("red-{p}-3"),
        ];
        Ok(page_of(ids, p, last, 1, 1, None))
    })
}

#[tokio::test]
async fn colour_refinement_keeps_close_items_and_discards_the_rest() {
    let (_fake, fm) = setup_caps(local_color, mixed(9), Some(palette(None)));
    let h = fm.open("fake", "c", colour_query()).unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    let ids: Vec<_> = p.items.iter().map(|i| i.key.external_id.as_str()).collect();
    assert_eq!(ids, vec!["red-1-0", "red-1-3"]);
    let r = p.refinement.expect("refinement reported");
    assert_eq!(r.items_discarded, 2); // one far, one failed load
    assert_eq!(r.pages_scanned, 1);
    assert!(!r.budget_exhausted);
}

#[tokio::test]
async fn colour_refinement_budget_for_small_quota_provider_is_two_pages() {
    let script: Box<Script> = Box::new(|_, r, _| {
        let p = page_no(r);
        Ok(page_of(vec![format!("blue-{p}-0")], p, 50, 1, 1, None))
    });
    let (fake, fm) = setup_caps(
        |d| {
            local_color(d);
            d.quota = Some(QuotaPolicy {
                per_minute: 30,
                per_day: None,
            });
        },
        script,
        Some(palette(None)),
    );
    let h = fm.open("fake", "c", colour_query()).unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert!(p.items.is_empty() && !p.end_reached);
    let r = p.refinement.unwrap();
    assert!(r.budget_exhausted);
    assert_eq!(r.pages_scanned, LOOKAHEAD_BUDGET_SMALL_QUOTA);
    assert_eq!(fake.calls.lock().unwrap().len(), 2);
}

#[tokio::test]
async fn colour_refinement_budget_for_regular_provider_is_the_default() {
    let script: Box<Script> = Box::new(|_, r, _| {
        let p = page_no(r);
        Ok(page_of(vec![format!("blue-{p}-0")], p, 50, 1, 1, None))
    });
    let (fake, fm) = setup_caps(
        |d| {
            local_color(d);
            d.quota = None;
        },
        script,
        Some(palette(None)),
    );
    let h = fm.open("fake", "c", colour_query()).unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert!(p.refinement.unwrap().budget_exhausted);
    assert_eq!(fake.calls.lock().unwrap().len() as u32, LOOKAHEAD_BUDGET);
}

#[tokio::test]
async fn local_colour_query_without_palette_source_is_rejected() {
    let (_fake, fm) = setup_caps(local_color, standard(3), None);
    let e = fm.open("fake", "c", colour_query()).unwrap_err();
    assert_eq!(e.kind, ErrorKind::UnsupportedCapability);
    // No colour: fine without a source.
    assert!(fm.open("fake", "c", q("a")).is_ok());
}

#[tokio::test]
async fn native_colour_filter_does_not_use_the_palette_source() {
    let pal = palette(None);
    let (_fake, fm) = setup_caps(
        |d| d.capabilities.color_filter = FilterSupport::Native,
        standard(3),
        Some(pal.clone()),
    );
    let h = fm.open("fake", "c", colour_query()).unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(p.items.len(), 24);
    assert_eq!(pal.started.load(Ordering::SeqCst), 0);
}

#[tokio::test(start_paused = true)]
async fn cancelling_mid_refinement_drops_results() {
    let pal = palette(Some(Duration::from_secs(30)));
    let (_fake, fm) = setup_caps(local_color, mixed(9), Some(pal.clone()));
    let fm = Arc::new(fm);
    let h = fm.open("fake", "c", colour_query()).unwrap();
    let fm2 = fm.clone();
    let task = tokio::spawn(async move { fm2.next_page(h.feed_id, h.generation).await });
    // Let the page arrive and the extraction start.
    while pal.started.load(Ordering::SeqCst) == 0 {
        tokio::task::yield_now().await;
    }
    fm.close(h.feed_id);
    let r = task.await.unwrap();
    assert!(r.unwrap_err().is_cancelled());
}

fn undeclared(items: Vec<String>, page: u32) -> SearchPage {
    SearchPage {
        items: items.iter().map(|i| item("fake", i, 1920, 1080)).collect(),
        page,
        last_page: None,
        total: None,
        seed: None,
    }
}

#[tokio::test]
async fn pages_emptied_by_the_provider_do_not_end_the_feed() {
    let (fake, fm) = setup_with(
        "fake",
        vec![],
        Box::new(|_, r, _| {
            let p = page_no(r);
            let ids = if p >= 3 {
                vec![format!("x-{p}")]
            } else {
                vec![]
            };
            Ok(undeclared(ids, p))
        }),
    );
    let h = fm.open("fake", "c", q("a")).unwrap();
    let page = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(page.items.len(), 1, "scanned past two emptied pages");
    assert!(!page.end_reached);
    assert_eq!(fake.calls.lock().unwrap().len(), 3);
}

#[tokio::test]
async fn endless_empty_pages_without_last_page_end_after_three() {
    let (fake, fm) = setup_with(
        "fake",
        vec![],
        Box::new(|_, r, _| Ok(undeclared(vec![], page_no(r)))),
    );
    let h = fm.open("fake", "c", q("a")).unwrap();
    let page = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert!(page.end_reached && page.items.is_empty());
    assert_eq!(fake.calls.lock().unwrap().len(), 3);
}

// ---- v0.3.0: palette refinement (Any / All) and colour query validation ---------------------

fn local_palette(d: &mut ProviderDescriptor) {
    d.capabilities.palette_search = FilterSupport::LocalRefinement;
}

fn palette_query(colors: Vec<u32>, mode: PaletteMatch) -> SearchQuery {
    SearchQuery {
        palette: colors,
        palette_match: mode,
        ..q("a")
    }
}

async fn refined_ids(fm: &FeedManager, query: SearchQuery) -> (Vec<String>, RefinementStatus) {
    let h = fm.open("fake", "c", query).unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    (
        p.items.into_iter().map(|i| i.key.external_id).collect(),
        p.refinement.expect("refinement reported"),
    )
}

#[tokio::test]
async fn palette_refinement_any_keeps_items_matching_one_target() {
    let (_fake, fm) = setup_caps(local_palette, mixed(9), Some(palette(None)));
    // Red items have red and blue, blue items only blue: "red or green" keeps the red ones.
    let (ids, r) = refined_ids(
        &fm,
        palette_query(vec![0xff0000, 0x00ff00], PaletteMatch::Any),
    )
    .await;
    assert_eq!(ids, ["red-1-0", "red-1-3"]);
    assert_eq!(r.items_discarded, 2);
    // "blue or green": every loadable item.
    let (ids, _) = refined_ids(
        &fm,
        palette_query(vec![0x0000ff, 0x00ff00], PaletteMatch::Any),
    )
    .await;
    assert_eq!(ids, ["red-1-0", "blue-1-1", "red-1-3"]);
}

#[tokio::test]
async fn palette_refinement_all_needs_every_target() {
    let (_fake, fm) = setup_caps(local_palette, mixed(1), Some(palette(None)));
    let (ids, _) = refined_ids(
        &fm,
        palette_query(vec![0xff0000, 0x0000ff], PaletteMatch::All),
    )
    .await;
    assert_eq!(ids, ["red-1-0", "red-1-3"]);
    let (ids, r) = refined_ids(
        &fm,
        palette_query(vec![0xff0000, 0x00ff00], PaletteMatch::All),
    )
    .await;
    assert!(ids.is_empty());
    assert_eq!(r.items_discarded, 4);
}

#[tokio::test]
async fn colour_queries_are_validated_at_open() {
    let (_fake, fm) = setup_caps(
        |d| {
            local_palette(d);
            local_color(d);
        },
        standard(3),
        Some(palette(None)),
    );
    let too_few = palette_query(vec![0xff0000], PaletteMatch::Any);
    assert_eq!(
        fm.open("fake", "c", too_few).unwrap_err().kind,
        ErrorKind::InvalidQuery
    );
    let too_many = palette_query(vec![1, 2, 3, 4, 5, 6], PaletteMatch::Any);
    assert_eq!(
        fm.open("fake", "c", too_many).unwrap_err().kind,
        ErrorKind::InvalidQuery
    );
    let both = SearchQuery {
        color: Some(0xff0000),
        ..palette_query(vec![1, 2], PaletteMatch::Any)
    };
    assert_eq!(
        fm.open("fake", "c", both).unwrap_err().kind,
        ErrorKind::InvalidQuery
    );

    // A provider without palette search refuses palettes instead of ignoring them.
    let (_fake, plain) = setup_caps(
        |d| d.capabilities.palette_search = FilterSupport::Unsupported,
        standard(3),
        Some(palette(None)),
    );
    let e = plain
        .open("fake", "c", palette_query(vec![1, 2], PaletteMatch::Any))
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::UnsupportedCapability);
}

// ---- hidden tags ------------------------------------------------------------------------------

fn hidden(names: &[&str]) -> TagExclusions {
    let tags: Vec<HiddenTag> = names
        .iter()
        .enumerate()
        .map(|(i, n)| HiddenTag {
            id: i as i64,
            name: n.to_string(),
            normalized: normalize(n),
            provider_id: None,
            tag_id: None,
            enabled: true,
            created_at: 0,
        })
        .collect();
    TagExclusions::for_provider(&tags, "fake")
}

fn tagged(id: &str, tags: &[&str]) -> WallpaperSummary {
    let mut it = item("fake", id, 1080, 1920);
    it.tags = tags
        .iter()
        .map(|t| TagRef {
            id: None,
            name: t.to_string(),
        })
        .collect();
    it
}

#[tokio::test]
async fn native_exclusions_reach_the_provider_query_and_are_reported() {
    let seen: Arc<Mutex<Vec<Vec<String>>>> = Arc::default();
    let s2 = seen.clone();
    let (_f, fm) = setup_caps(
        |d| d.capabilities.tag_exclusion = FilterSupport::Native,
        Box::new(move |q, r, _| {
            s2.lock().unwrap().push(q.excluded_tags.clone());
            Ok(page_of(vec!["x".into()], page_no(r), 1, 1080, 1920, None))
        }),
        None,
    );
    let query = SearchQuery {
        excluded_tags: vec!["Model".into()],
        ..q("sunset")
    };
    let h = fm
        .open_with("fake", "c", query, hidden(&["model", "Long  Hair"]))
        .unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(
        seen.lock().unwrap()[0],
        ["Model", "long hair"],
        "no duplicate term"
    );
    let st = p.exclusions.unwrap();
    assert_eq!((st.active, st.mode), (2, ExclusionMode::Native));
    assert!(st.lifted.is_empty());
}

#[tokio::test]
async fn native_exclusions_are_capped_and_marked_partial() {
    let (_f, fm) = setup_caps(
        |d| d.capabilities.tag_exclusion = FilterSupport::Native,
        Box::new(|q, r, _| {
            assert_eq!(q.excluded_tags.len(), MAX_NATIVE_EXCLUSIONS);
            Ok(page_of(vec!["x".into()], page_no(r), 1, 1080, 1920, None))
        }),
        None,
    );
    let names: Vec<String> = (0..MAX_NATIVE_EXCLUSIONS + 3)
        .map(|i| format!("t{i}"))
        .collect();
    let refs: Vec<&str> = names.iter().map(String::as_str).collect();
    let h = fm.open_with("fake", "c", q(""), hidden(&refs)).unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(p.exclusions.unwrap().mode, ExclusionMode::Partial);
}

#[tokio::test]
async fn exact_tag_search_cannot_combine_native_exclusions() {
    let (_f, fm) = setup_caps(
        |d| d.capabilities.tag_exclusion = FilterSupport::Native,
        Box::new(|q, r, _| {
            assert!(
                q.excluded_tags.is_empty(),
                "id: cannot be combined (live 2026-12-12)"
            );
            Ok(page_of(vec!["x".into()], page_no(r), 1, 1080, 1920, None))
        }),
        None,
    );
    let query = SearchQuery {
        tag_id: Some("37".into()),
        ..q("")
    };
    let h = fm
        .open_with("fake", "c", query, hidden(&["model"]))
        .unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(p.exclusions.unwrap().mode, ExclusionMode::NotApplicable);
}

#[tokio::test]
async fn searching_a_hidden_tag_lifts_it_for_that_search() {
    let (_f, fm) = setup_caps(
        |d| d.capabilities.tag_exclusion = FilterSupport::Native,
        Box::new(|q, r, _| {
            assert_eq!(q.excluded_tags, ["model"]);
            Ok(page_of(vec!["x".into()], page_no(r), 1, 1080, 1920, None))
        }),
        None,
    );
    let h = fm
        .open_with("fake", "c", q(" Portrait "), hidden(&["portrait", "model"]))
        .unwrap();
    let st = fm
        .next_page(h.feed_id, h.generation)
        .await
        .unwrap()
        .exclusions
        .unwrap();
    assert_eq!(st.lifted, ["portrait"]);
    assert_eq!(st.active, 2);
}

#[tokio::test]
async fn local_exclusions_drop_tagged_items_exactly_and_keep_untagged_ones() {
    let (_f, fm) = setup_caps(
        |d| d.capabilities.tag_exclusion = FilterSupport::LocalRefinement,
        Box::new(|_, r, _| {
            Ok(SearchPage {
                items: vec![
                    tagged("a", &["Portrait", "Model"]),
                    tagged("b", &["portrait display"]),
                    tagged("c", &[]),
                    tagged("d", &["MODEL"]),
                ],
                page: page_no(r),
                last_page: Some(1),
                total: None,
                seed: None,
            })
        }),
        None,
    );
    let h = fm
        .open_with("fake", "c", q(""), hidden(&["model"]))
        .unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    let ids: Vec<&str> = p.items.iter().map(|i| i.key.external_id.as_str()).collect();
    assert_eq!(ids, ["b", "c"]);
    assert_eq!(p.refinement.unwrap().items_discarded, 2);
    assert_eq!(p.exclusions.unwrap().mode, ExclusionMode::LocalRefinement);
}

#[tokio::test]
async fn fully_hidden_pages_scan_on_within_budget_and_never_end_the_feed() {
    // Every item of every page is hidden: the feed scans a bounded number of pages, reports the
    // budget as exhausted (manual "scan more") and is not declared finished.
    let (fake, fm) = setup_caps(
        |d| d.capabilities.tag_exclusion = FilterSupport::LocalRefinement,
        Box::new(|_, r, _| {
            let p = page_no(r);
            Ok(SearchPage {
                items: (0..24)
                    .map(|i| tagged(&format!("{p}-{i}"), &["model"]))
                    .collect(),
                page: p,
                last_page: Some(50),
                total: None,
                seed: None,
            })
        }),
        None,
    );
    let h = fm
        .open_with("fake", "c", q(""), hidden(&["model"]))
        .unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert!(p.items.is_empty() && !p.end_reached);
    let r = p.refinement.unwrap();
    assert!(r.budget_exhausted);
    assert_eq!(fake.calls.lock().unwrap().len(), r.pages_scanned as usize);
}

#[tokio::test]
async fn without_hidden_tags_no_status_is_reported() {
    let (_f, fm) = setup_with("fake", vec![], standard(1));
    let h = fm
        .open_with("fake", "c", q("a"), TagExclusions::default())
        .unwrap();
    assert!(
        fm.next_page(h.feed_id, h.generation)
            .await
            .unwrap()
            .exclusions
            .is_none()
    );
}

// ---- review fixes (session 11) -----------------------------------------------------------------

fn tag_ref(id: &str, name: &str) -> TagRef {
    TagRef {
        id: Some(id.into()),
        name: name.into(),
    }
}

#[tokio::test]
async fn local_exact_tag_search_is_never_hidden_by_its_own_globally_hidden_name() {
    // "fashion" is hidden for every provider (no id). Searching the exact tag 42 ("Fashion") must
    // keep its items; another hidden tag on the same items still hides them.
    let (_f, fm) = setup_caps(
        |d| d.capabilities.tag_exclusion = FilterSupport::LocalRefinement,
        Box::new(|_, r, _| {
            let mut a = item("fake", "a", 1080, 1920);
            a.tags = vec![tag_ref("42", "Fashion")];
            let mut b = item("fake", "b", 1080, 1920);
            b.tags = vec![tag_ref("42", "Fashion"), tag_ref("7", "Model")];
            Ok(SearchPage {
                items: vec![a, b],
                page: page_no(r),
                last_page: Some(1),
                total: None,
                seed: None,
            })
        }),
        None,
    );
    let query = SearchQuery {
        tag_id: Some("42".into()),
        ..q("")
    };
    let h = fm
        .open_with("fake", "c", query, hidden(&["fashion", "model"]))
        .unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    let ids: Vec<&str> = p.items.iter().map(|i| i.key.external_id.as_str()).collect();
    assert_eq!(ids, ["a"]);
    let st = p.exclusions.unwrap();
    assert_eq!(st.mode, ExclusionMode::LocalRefinement);
    assert!(
        st.lifted.iter().all(|l| l != "42"),
        "ids are never reported as names"
    );
}

#[tokio::test]
async fn exact_tag_search_lifts_the_entry_hidden_with_that_id_by_name() {
    let (_f, fm) = setup_caps(
        |d| d.capabilities.tag_exclusion = FilterSupport::LocalRefinement,
        Box::new(|_, r, _| {
            let mut a = item("fake", "a", 1080, 1920);
            a.tags = vec![tag_ref("42", "Fashion")];
            Ok(SearchPage {
                items: vec![a],
                page: page_no(r),
                last_page: Some(1),
                total: None,
                seed: None,
            })
        }),
        None,
    );
    let scoped = vec![HiddenTag {
        id: 1,
        name: "Fashion".into(),
        normalized: "fashion".into(),
        provider_id: Some("fake".into()),
        tag_id: Some("42".into()),
        enabled: true,
        created_at: 0,
    }];
    let query = SearchQuery {
        tag_id: Some("42".into()),
        ..q("")
    };
    let h = fm
        .open_with(
            "fake",
            "c",
            query,
            TagExclusions::for_provider(&scoped, "fake"),
        )
        .unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    assert_eq!(p.items.len(), 1);
    assert_eq!(p.exclusions.unwrap().lifted, ["fashion"]);
}

#[tokio::test]
async fn native_exact_tag_search_reports_not_applicable_without_lifted_names() {
    let (_f, fm) = setup_caps(
        |d| d.capabilities.tag_exclusion = FilterSupport::Native,
        Box::new(|_, r, _| Ok(page_of(vec!["x".into()], page_no(r), 1, 1080, 1920, None))),
        None,
    );
    let scoped = vec![HiddenTag {
        id: 1,
        name: "anime".into(),
        normalized: "anime".into(),
        provider_id: Some("fake".into()),
        tag_id: Some("1".into()),
        enabled: true,
        created_at: 0,
    }];
    let query = SearchQuery {
        tag_id: Some("1".into()),
        ..q("")
    };
    let h = fm
        .open_with(
            "fake",
            "c",
            query,
            TagExclusions::for_provider(&scoped, "fake"),
        )
        .unwrap();
    let st = fm
        .next_page(h.feed_id, h.generation)
        .await
        .unwrap()
        .exclusions
        .unwrap();
    assert_eq!(st.mode, ExclusionMode::NotApplicable);
    assert!(st.lifted.is_empty());
}

#[tokio::test]
async fn native_exclusions_are_bounded_by_length_too() {
    let sent: Arc<Mutex<Vec<String>>> = Arc::default();
    let s2 = sent.clone();
    let (_f, fm) = setup_caps(
        |d| d.capabilities.tag_exclusion = FilterSupport::Native,
        Box::new(move |q, r, _| {
            *s2.lock().unwrap() = q.excluded_tags.clone();
            Ok(page_of(vec!["x".into()], page_no(r), 1, 1080, 1920, None))
        }),
        None,
    );
    // Ten 60-character tags: far fewer than 30 terms, far more than the verified length.
    let names: Vec<String> = (0..10).map(|i| format!("{i}{}", "x".repeat(59))).collect();
    let refs: Vec<&str> = names.iter().map(String::as_str).collect();
    let h = fm.open_with("fake", "c", q(""), hidden(&refs)).unwrap();
    let p = fm.next_page(h.feed_id, h.generation).await.unwrap();
    let total: usize = sent.lock().unwrap().iter().map(|t| t.len() + 2).sum();
    assert!(total <= MAX_NATIVE_EXCLUSION_CHARS, "{total}");
    assert_eq!(sent.lock().unwrap().len(), 4);
    assert_eq!(p.exclusions.unwrap().mode, ExclusionMode::Partial);
}

#[tokio::test]
async fn a_stale_reserved_open_never_replaces_a_later_one() {
    let (_f, fm) = setup_caps(
        |_| {},
        Box::new(|_, r, _| Ok(page_of(vec!["x".into()], page_no(r), 1, 1080, 1920, None))),
        None,
    );
    let first = fm.reserve_open("fake", "c");
    let second = fm.reserve_open("fake", "c");
    let later = fm
        .open_reserved(second, "fake", "c", q("b"), TagExclusions::default())
        .unwrap();
    let stale = fm
        .open_reserved(first, "fake", "c", q("a"), TagExclusions::default())
        .unwrap_err();
    assert_eq!(stale.kind, ErrorKind::Cancelled);
    assert!(fm.next_page(later.feed_id, later.generation).await.is_ok());
}
