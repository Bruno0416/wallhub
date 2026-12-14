//! Query building and endpoint selection (pure, no network).

use engine::data::providers::alpha_coders::{Endpoint, build_request, capabilities};
use engine::domain::model::*;

fn build(
    q: &SearchQuery,
    page: u32,
) -> engine::CoreResult<engine::data::providers::alpha_coders::BuiltRequest> {
    build_request(q, &capabilities(), page)
}

fn params(q: &SearchQuery, page: u32) -> Vec<(String, String)> {
    build(q, page)
        .unwrap()
        .params
        .into_iter()
        .map(|(k, v)| (k.to_string(), v))
        .collect()
}

fn get<'a>(p: &'a [(String, String)], k: &str) -> Option<&'a str> {
    p.iter().find(|(n, _)| n == k).map(|(_, v)| v.as_str())
}

fn kind(q: &SearchQuery) -> ErrorKind {
    build(q, 1).unwrap_err().kind
}

#[test]
fn defaults_hit_contents_mobile_newest() {
    let r = build(&SearchQuery::default(), 1).unwrap();
    assert_eq!(r.endpoint, Endpoint::Contents);
    assert_eq!(r.path, "contents");
    let p = params(&SearchQuery::default(), 1);
    assert_eq!(
        p,
        [
            ("content_type".to_string(), "mobile_wallpaper".to_string()),
            ("sort".to_string(), "newest".to_string()),
            ("page".to_string(), "1".to_string()),
        ]
    );
}

#[test]
fn catalog_sort_and_page_mapping() {
    let q = SearchQuery {
        catalog: Some(Catalog::Desktop),
        sort: SortKey::HighestRated,
        ..Default::default()
    };
    let p = params(&q, 4);
    assert_eq!(get(&p, "content_type"), Some("wallpaper"));
    assert_eq!(get(&p, "sort"), Some("highest_rated"));
    assert_eq!(get(&p, "page"), Some("4"));
    assert_eq!(get(&params(&SearchQuery::default(), 0), "page"), Some("1"));
}

#[test]
fn endpoint_selection() {
    let text = SearchQuery {
        text: "  naruto  ".into(),
        ..Default::default()
    };
    let r = build(&text, 2).unwrap();
    assert_eq!(r.endpoint, Endpoint::Search("naruto".into()));
    assert_eq!(r.path, "search");
    assert!(r.params.contains(&("term", "naruto".to_string())));

    let tag = SearchQuery {
        tag_id: Some(" 246230 ".into()),
        ..Default::default()
    };
    let r = build(&tag, 1).unwrap();
    assert_eq!(r.endpoint, Endpoint::Tag("246230".into()));
    assert_eq!(r.path, "tags/246230");

    let random = SearchQuery {
        sort: SortKey::Random,
        ..Default::default()
    };
    let r = build(&random, 1).unwrap();
    assert_eq!(r.endpoint, Endpoint::Random);
    assert_eq!(r.path, "random");
    let names: Vec<_> = r.params.iter().map(|(k, _)| *k).collect();
    assert_eq!(
        names,
        ["content_type"],
        "random takes neither sort nor page"
    );

    // Whitespace-only text is no text.
    let blank = SearchQuery {
        text: "   ".into(),
        ..Default::default()
    };
    assert_eq!(build(&blank, 1).unwrap().endpoint, Endpoint::Contents);
}

#[test]
fn invalid_text_and_ids() {
    let long = SearchQuery {
        text: "x".repeat(129),
        ..Default::default()
    };
    assert_eq!(kind(&long), ErrorKind::InvalidQuery);
    let max = SearchQuery {
        text: "é".repeat(128),
        ..Default::default()
    };
    assert!(build(&max, 1).is_ok(), "128 characters, not bytes");
    let ctl = SearchQuery {
        text: "a\nb".into(),
        ..Default::default()
    };
    assert_eq!(kind(&ctl), ErrorKind::InvalidQuery);
    for id in ["", "12a", "1/../2", "-5", "1 2"] {
        let q = SearchQuery {
            tag_id: Some(id.into()),
            ..Default::default()
        };
        assert_eq!(kind(&q), ErrorKind::InvalidQuery, "{id:?}");
    }
    let both = SearchQuery {
        tag_id: Some("5".into()),
        text: "naruto".into(),
        ..Default::default()
    };
    assert_eq!(kind(&both), ErrorKind::InvalidQuery);
    for (text, tag) in [("naruto", None), ("", Some("5"))] {
        let q = SearchQuery {
            sort: SortKey::Random,
            text: text.into(),
            tag_id: tag.map(String::from),
            ..Default::default()
        };
        assert_eq!(kind(&q), ErrorKind::InvalidQuery);
    }
}

#[test]
fn min_resolution_maps_to_width_height_operator() {
    let q = SearchQuery {
        min_resolution: Some(Resolution {
            width: 1080,
            height: 1920,
        }),
        ..Default::default()
    };
    let p = params(&q, 1);
    assert_eq!(get(&p, "width"), Some("1080"));
    assert_eq!(get(&p, "height"), Some("1920"));
    assert_eq!(get(&p, "operator"), Some("min"));
    let zero = SearchQuery {
        min_resolution: Some(Resolution {
            width: 0,
            height: 10,
        }),
        ..Default::default()
    };
    assert_eq!(kind(&zero), ErrorKind::InvalidQuery);
}

#[test]
fn orientation_maps_to_ratio_range() {
    for (o, lo, hi) in [
        (OrientationFilter::Portrait, "0.1", "0.99"),
        (OrientationFilter::Landscape, "1.01", "10"),
        (OrientationFilter::Square, "0.99", "1.01"),
    ] {
        let q = SearchQuery {
            orientation: o,
            ..Default::default()
        };
        let p = params(&q, 1);
        assert_eq!(get(&p, "min_ratio"), Some(lo), "{o:?}");
        assert_eq!(get(&p, "max_ratio"), Some(hi), "{o:?}");
    }
    let any = params(&SearchQuery::default(), 1);
    assert_eq!(get(&any, "min_ratio"), None);
    assert_eq!(get(&any, "max_ratio"), None);
}

#[test]
fn explicit_ratios_win_and_use_the_envelope() {
    let q = SearchQuery {
        orientation: OrientationFilter::Landscape,
        ratios: vec![
            AspectRatioSpec {
                width: 9,
                height: 16,
            },
            AspectRatioSpec {
                width: 9,
                height: 20,
            },
        ],
        ..Default::default()
    };
    let p = params(&q, 1);
    // 9/20 = 0.45 -> 0.4455 ; 9/16 = 0.5625 -> 0.568125 -> 0.5681
    assert_eq!(get(&p, "min_ratio"), Some("0.4455"));
    assert_eq!(get(&p, "max_ratio"), Some("0.5681"));
    let zero = SearchQuery {
        ratios: vec![AspectRatioSpec {
            width: 0,
            height: 1,
        }],
        ..Default::default()
    };
    assert_eq!(kind(&zero), ErrorKind::InvalidQuery);
}

#[test]
fn unsupported_fields_are_rejected_not_ignored() {
    let cases: Vec<(&str, SearchQuery)> = vec![
        (
            "required tag",
            SearchQuery {
                required_tags: vec!["a".into()],
                ..Default::default()
            },
        ),
        (
            "excluded tag",
            SearchQuery {
                excluded_tags: vec!["a".into()],
                ..Default::default()
            },
        ),
        (
            "uploader",
            SearchQuery {
                uploader: Some("u".into()),
                ..Default::default()
            },
        ),
        (
            "similar",
            SearchQuery {
                similar_to: Some("1".into()),
                ..Default::default()
            },
        ),
        (
            "file type",
            SearchQuery {
                file_type: Some(FileType::Png),
                ..Default::default()
            },
        ),
        (
            "category",
            SearchQuery {
                categories: vec![WallpaperCategory::Anime],
                ..Default::default()
            },
        ),
        (
            "sketchy",
            SearchQuery {
                ratings: vec![ContentRating::Sketchy],
                ..Default::default()
            },
        ),
        (
            "restricted",
            SearchQuery {
                ratings: vec![ContentRating::Safe, ContentRating::Restricted],
                ..Default::default()
            },
        ),
        (
            "exact resolution",
            SearchQuery {
                exact_resolutions: vec![Resolution {
                    width: 1,
                    height: 1,
                }],
                ..Default::default()
            },
        ),
        (
            "time range",
            SearchQuery {
                time_range: Some(TimeRange::Week),
                ..Default::default()
            },
        ),
        (
            "views sort",
            SearchQuery {
                sort: SortKey::Views,
                ..Default::default()
            },
        ),
        (
            "relevance sort",
            SearchQuery {
                sort: SortKey::Relevance,
                ..Default::default()
            },
        ),
        (
            "toplist sort",
            SearchQuery {
                sort: SortKey::Toplist,
                ..Default::default()
            },
        ),
    ];
    for (name, q) in cases {
        assert_eq!(kind(&q), ErrorKind::UnsupportedCapability, "{name}");
    }
}

#[test]
fn safe_rating_colour_and_fit_are_accepted() {
    // Safe is the only rating; colour and fit are local refinements applied by the feed.
    let q = SearchQuery {
        ratings: vec![ContentRating::Safe],
        color: Some(0x123456),
        ..Default::default()
    };
    let p = params(&q, 1);
    assert!(p.iter().all(|(k, _)| k != "color" && k != "colors"));
}

#[test]
fn capabilities_match_the_contract() {
    let c = capabilities();
    assert!(c.text_search && c.tag_id_filter && c.tag_suggestions && c.random_single_batch);
    assert!(
        !c.tag_filters && !c.uploader_filter && !c.similar && !c.sort_order && !c.seeded_random
    );
    assert_eq!(
        c.sorts,
        [SortKey::DateAdded, SortKey::HighestRated, SortKey::Random]
    );
    assert_eq!(c.catalogs, [Catalog::Mobile, Catalog::Desktop]);
    assert_eq!(c.default_catalog, Some(Catalog::Mobile));
    assert_eq!((c.page_size, c.max_page), (30, Some(200)));
    assert_eq!(c.color_filter, FilterSupport::LocalRefinement);
    assert_eq!(c.fit_screen, FilterSupport::LocalRefinement);
    assert_eq!(c.orientation, FilterSupport::Native);
    assert_eq!(c.ratings.len(), 1);
}
