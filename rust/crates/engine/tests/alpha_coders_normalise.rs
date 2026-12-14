//! Normalisation of the real captured responses (2026-12-11 keyless demo URLs) and hand-made
//! edge cases into the shared model.

mod alpha_support;

use alpha_support::fixture;
use engine::data::providers::alpha_coders::{parse_detail, parse_search};
use engine::domain::model::*;

#[test]
fn mobile_listing_normalises_and_drops_the_video_item() {
    let page = parse_search(fixture("mobile.json").as_bytes(), 1).unwrap();
    // 30 raw items, one is an mp4 inside the mobile catalogue: not a still wallpaper.
    assert_eq!(page.items.len(), 29);
    assert_eq!(page.last_page, None, "a full raw page of 30 may have more");
    assert_eq!((page.page, page.total, page.seed), (1, None, None));
    assert!(
        page.items
            .iter()
            .all(|i| i.key.provider_id == "alpha-coders")
    );
    assert!(page.items.iter().all(|i| i.rating == ContentRating::Safe));
    assert!(
        page.items
            .iter()
            .all(|i| i.category.is_none() && i.colors.is_empty())
    );
    assert!(page.items.iter().all(|i| i.source_url.is_none()));
    assert!(
        page.items
            .iter()
            .all(|i| i.original_url.starts_with("https://"))
    );
    assert!(!page.items.iter().any(|i| i.key.external_id == "3656631"));

    let first = &page.items[0];
    assert_eq!(first.key.external_id, "3589607");
    assert_eq!((first.width, first.height), (1632, 2912));
    assert_eq!(first.file_size, Some(5_839_363));
    assert_eq!(first.mime.as_deref(), Some("image/png"));
    assert_eq!(
        first.thumb_url,
        "https://mfiles.alphacoders.com/101/thumb-350-1013143.webp"
    );
    assert_eq!(
        first.preview_url,
        "https://mfiles.alphacoders.com/101/thumb-1920-1013143.png"
    );
    assert_eq!(
        first.original_url,
        "https://mfiles.alphacoders.com/101/1013143.png"
    );
    assert_eq!(
        first.page_url,
        "https://mobile.alphacoders.com/wallpapers/view/1013143"
    );
    assert_eq!(first.favorites, Some(738));
    assert_eq!(first.views, Some(74_341));
    assert_eq!(first.created_at, Some(1_712_561_846_000));
    assert_eq!(
        first.md5.as_deref(),
        Some("e165d23ed1def69934dfd464661c1e9e")
    );
}

#[test]
fn desktop_listing_keeps_webp_with_its_mime() {
    let page = parse_search(fixture("desktop.json").as_bytes(), 1).unwrap();
    assert_eq!(page.items.len(), 30);
    let webp = page
        .items
        .iter()
        .find(|i| i.key.external_id == "3656842")
        .unwrap();
    assert_eq!(webp.mime.as_deref(), Some("image/webp"));
}

#[test]
fn short_raw_page_is_the_last_page() {
    let page = parse_search(fixture("last_page.json").as_bytes(), 7).unwrap();
    assert_eq!(page.items.len(), 29);
    // Documented contract (api/instructions, 2026-12-12): fewer than 30 items ends the list.
    assert_eq!((page.page, page.last_page), (7, Some(7)));
}

#[test]
fn listing_items_carry_their_tags() {
    let page = parse_search(fixture("mobile.json").as_bytes(), 1).unwrap();
    let tagged = page.items.iter().filter(|i| !i.tags.is_empty()).count();
    assert!(tagged > 0, "the captured listing carries tags per item");
    assert!(
        page.items
            .iter()
            .flat_map(|i| &i.tags)
            .all(|t| !t.name.trim().is_empty())
    );
}

#[test]
fn empty_page_is_the_last_page() {
    let page = parse_search(fixture("empty.json").as_bytes(), 3).unwrap();
    assert!(page.items.is_empty());
    assert_eq!(page.last_page, Some(3));
}

#[test]
fn unusable_items_are_dropped_not_fatal() {
    // avatar, missing src, non-object id: only the first item survives.
    let page = parse_search(fixture("mixed.json").as_bytes(), 1).unwrap();
    assert_eq!(page.items.len(), 1);
    assert_eq!(page.items[0].key.external_id, "3589607");
}

#[test]
fn tolerant_fields_and_fallbacks() {
    let body = r#"{"success":true,"contents":[{
        "content_id":"77","content_type":"wallpaper","width":10,"height":20,
        "src":"https://images.alphacoders.com/1/2.jpg","thumb_350":"https://images.alphacoders.com/1/t350.jpg",
        "thumb_800":"https://images.alphacoders.com/1/t800.jpg","file_type":"jpg",
        "md5_checksum":"NOT-A-HASH","created":"garbage","unknown_field":{"a":1}}]}"#;
    let page = parse_search(body.as_bytes(), 1).unwrap();
    let i = &page.items[0];
    assert_eq!(i.key.external_id, "77");
    assert_eq!(i.mime.as_deref(), Some("image/jpeg"));
    assert_eq!(
        i.thumb_url, "https://images.alphacoders.com/1/t350.jpg",
        "falls back to thumb_350"
    );
    assert_eq!(
        i.preview_url, "https://images.alphacoders.com/1/t800.jpg",
        "thumb_800 without 1920"
    );
    assert_eq!(
        (i.md5.clone(), i.created_at, i.favorites, i.views),
        (None, None, None, None)
    );
}

#[test]
fn md5_is_lowercased_when_well_formed() {
    let body = r#"{"success":true,"contents":[{
        "content_id":1,"content_type":"wallpaper","width":1,"height":1,
        "src":"https://images.alphacoders.com/1.png","thumb":"https://images.alphacoders.com/t.webp",
        "md5_checksum":"E165D23ED1DEF69934DFD464661C1E9E"}]}"#;
    let page = parse_search(body.as_bytes(), 1).unwrap();
    assert_eq!(
        page.items[0].md5.as_deref(),
        Some("e165d23ed1def69934dfd464661c1e9e")
    );
}

#[test]
fn malformed_listing_is_invalid_response() {
    for body in ["not json", r#"{"success":true}"#, r#"[]"#] {
        let e = parse_search(body.as_bytes(), 1).unwrap_err();
        assert_eq!(e.kind, ErrorKind::InvalidResponse, "{body}");
    }
}

#[test]
fn detail_carries_tags_and_uploader() {
    let d = parse_detail(fixture("detail.json").as_bytes()).unwrap();
    assert_eq!(d.summary.key.external_id, "3589607");
    assert_eq!(d.uploader.as_deref(), Some("patrika"));
    let names: Vec<_> = d
        .tags
        .iter()
        .map(|t| (t.id.as_str(), t.name.as_str()))
        .collect();
    assert_eq!(
        names,
        [
            ("125132", "Anime"),
            ("108020", "Jujutsu Kaisen"),
            ("93110", "Satoru Gojo")
        ]
    );
    assert!(
        d.tags
            .iter()
            .all(|t| t.category.is_none() && t.rating == ContentRating::Safe)
    );
}

#[test]
fn detail_of_a_non_wallpaper_is_invalid_response() {
    let e = parse_detail(br#"{"success":true,"content":{"content_id":1,"content_type":"avatar"}}"#)
        .unwrap_err();
    assert_eq!(e.kind, ErrorKind::InvalidResponse);
}
