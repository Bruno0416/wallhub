//! Normaliser tests against recorded fixtures (see tests/fixtures/wallhaven/README.md).

mod wallhaven_support;

use engine::data::providers::wallhaven::{parse_detail, parse_search, parse_timestamp_ms};
use engine::domain::model::*;
use wallhaven_support::fixture;

#[test]
fn search_page_one_has_24_normalised_items() {
    let page = parse_search(fixture("search_page1.json").as_bytes()).unwrap();
    assert_eq!(page.items.len(), 24);
    assert_eq!((page.page, page.last_page), (1, Some(921)));
    assert_eq!(page.total, Some(22099));
    assert_eq!(page.seed, None);
    let first = &page.items[0];
    assert_eq!(
        first.key,
        WallpaperKey {
            provider_id: "wallhaven".into(),
            external_id: "21jqpy".into()
        }
    );
    assert_eq!(first.rating, ContentRating::Safe);
    assert!(first.width > 0 && first.height > 0);
    assert!(
        first.thumb_url.starts_with("https://th.wallhaven.cc/orig/"),
        "grid uses the ratio-preserving thumbnail (ADR-0025)"
    );
    assert!(
        first
            .preview_url
            .starts_with("https://th.wallhaven.cc/orig/")
    );
    assert!(
        first
            .original_url
            .starts_with("https://w.wallhaven.cc/full/")
    );
    assert_eq!(first.page_url, "https://wallhaven.cc/w/21jqpy");
    assert!(
        first
            .mime
            .as_deref()
            .is_some_and(|m| m.starts_with("image/"))
    );
    assert!(first.created_at.is_some() && first.file_size.is_some());
    assert!(first.favorites.is_some() && first.views.is_some());
    for it in &page.items {
        assert!(it.colors.iter().all(|c| *c <= 0xffffff));
        assert!(
            it.source_url.as_deref() != Some(""),
            "empty source becomes None"
        );
    }
}

#[test]
fn colours_and_timestamps_are_parsed() {
    let page = parse_search(fixture("search_random.json").as_bytes()).unwrap();
    let it = page
        .items
        .iter()
        .find(|i| i.key.external_id == "4vl2jl")
        .unwrap();
    assert_eq!(
        it.colors,
        vec![0x999999, 0x996633, 0xcccccc, 0xe7d8b1, 0x424153]
    );
    assert_eq!(it.created_at, parse_timestamp_ms("2015-07-31 10:50:58"));
    assert_eq!(it.created_at, Some(1_438_339_858_000));
    assert_eq!(it.source_url, None);
    assert_eq!(it.category, Some(WallpaperCategory::General));
}

#[test]
fn random_page_echoes_seed() {
    let page = parse_search(fixture("search_random.json").as_bytes()).unwrap();
    assert_eq!(page.seed.as_deref(), Some("FGzwtq"));
}

#[test]
fn last_and_empty_pages() {
    let last = parse_search(fixture("search_last_page.json").as_bytes()).unwrap();
    assert_eq!(last.items.len(), 5);
    assert_eq!(Some(last.page), last.last_page);
    let empty = parse_search(fixture("search_empty.json").as_bytes()).unwrap();
    assert!(empty.items.is_empty());
    assert_eq!(empty.total, Some(0));
}

#[test]
fn portrait_fixture_is_all_portrait() {
    let page = parse_search(fixture("search_portrait.json").as_bytes()).unwrap();
    assert!(!page.items.is_empty() && page.items.iter().all(|i| i.height > i.width));
}

#[test]
fn detail_has_tags_and_uploader() {
    let d = parse_detail(fixture("detail.json").as_bytes()).unwrap();
    assert_eq!(d.summary.key.external_id, "21jqpy");
    assert_eq!(d.uploader.as_deref(), Some("jrmnt"));
    assert!(!d.tags.is_empty());
    let t = &d.tags[0];
    assert_eq!((t.id.as_str(), t.name.as_str()), ("4641", "Pokémon"));
    assert_eq!(t.category.as_deref(), Some("Games"));
    assert_eq!(t.rating, ContentRating::Safe);
}

#[test]
fn purity_mapping() {
    let mut doc: serde_json::Value =
        serde_json::from_str(&fixture("search_last_page.json")).unwrap();
    for (i, p) in ["sfw", "sketchy", "nsfw"].iter().enumerate() {
        doc["data"][i]["purity"] = (*p).into();
    }
    let page = parse_search(doc.to_string().as_bytes()).unwrap();
    let r: Vec<_> = page.items.iter().take(3).map(|i| i.rating).collect();
    assert_eq!(
        r,
        vec![
            ContentRating::Safe,
            ContentRating::Sketchy,
            ContentRating::Restricted
        ]
    );
    doc["data"][0]["purity"] = "weird".into();
    assert_eq!(
        parse_search(doc.to_string().as_bytes()).unwrap_err().kind,
        ErrorKind::InvalidResponse
    );
}

#[test]
fn malformed_documents_are_invalid_response() {
    let good = fixture("search_last_page.json");
    let cases: Vec<Vec<u8>> = vec![
        b"".to_vec(),
        b"not json".to_vec(),
        b"{}".to_vec(),
        fixture("error_401.json").into_bytes(),
        good.as_bytes()[..good.len() / 2].to_vec(),
        br#"{"data":[{"id":"x"}],"meta":{}}"#.to_vec(),
        br#"{"data":[],"meta":{"current_page":"1"}}"#.to_vec(),
        br#"{"data":null,"meta":null}"#.to_vec(),
    ];
    for c in cases {
        assert_eq!(
            parse_search(&c).unwrap_err().kind,
            ErrorKind::InvalidResponse,
            "{}",
            String::from_utf8_lossy(&c)
        );
        assert_eq!(
            parse_detail(&c).unwrap_err().kind,
            ErrorKind::InvalidResponse
        );
    }
    let mut doc: serde_json::Value = serde_json::from_str(&good).unwrap();
    doc["data"][0]["dimension_x"] = 0.into();
    assert_eq!(
        parse_search(doc.to_string().as_bytes()).unwrap_err().kind,
        ErrorKind::InvalidResponse
    );
    let mut doc: serde_json::Value = serde_json::from_str(&good).unwrap();
    doc["data"][0]["thumbs"] = serde_json::json!({});
    assert_eq!(
        parse_search(doc.to_string().as_bytes()).unwrap_err().kind,
        ErrorKind::InvalidResponse
    );
}

#[test]
fn optional_fields_may_be_missing() {
    let doc = r##"{"data":[{"id":"abc123","url":"https://wallhaven.cc/w/abc123","purity":"sfw",
        "dimension_x":10,"dimension_y":20,"path":"https://w.wallhaven.cc/full/ab/wallhaven-abc123.png",
        "thumbs":{"small":"https://th.wallhaven.cc/small/ab/abc123.jpg"}}],
        "meta":{"current_page":1,"last_page":1,"total":1,"seed":null}}"##;
    let page = parse_search(doc.as_bytes()).unwrap();
    let it = &page.items[0];
    assert_eq!(
        (
            it.favorites,
            it.views,
            it.created_at,
            it.mime.clone(),
            it.category
        ),
        (None, None, None, None, None)
    );
    assert_eq!(
        it.thumb_url, it.preview_url,
        "falls back to the only thumbnail"
    );
    assert!(it.colors.is_empty());
}
