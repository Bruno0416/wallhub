//! FeedManager behaviour with a scripted fake provider (no network).

use std::sync::atomic::{AtomicUsize, Ordering};
use std::sync::{Arc, Mutex};
use std::time::Duration;

use engine::application::pagination::{FeedManager, LOOKAHEAD_BUDGET};
use engine::data::providers::{BoxFuture, PageRequest, Provider, ProviderRegistry};
use engine::domain::model::*;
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
        _ => 0,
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
