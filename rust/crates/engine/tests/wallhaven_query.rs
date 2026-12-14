//! Query builder table tests: every parameter and the encoding edge cases.

use engine::data::providers::wallhaven::{PALETTE, build_search_params, capabilities};
use engine::domain::model::*;

fn build(q: &SearchQuery) -> Result<Vec<(&'static str, String)>, CoreErr> {
    build_with(q, false, 1, None)
}

type CoreErr = engine::CoreError;

fn build_with(
    q: &SearchQuery,
    key: bool,
    page: u32,
    seed: Option<&str>,
) -> Result<Vec<(&'static str, String)>, CoreErr> {
    build_search_params(q, &capabilities(), key, page, seed)
}

fn get<'a>(p: &'a [(&'static str, String)], k: &str) -> Option<&'a str> {
    p.iter().find(|(n, _)| *n == k).map(|(_, v)| v.as_str())
}

fn kind(q: &SearchQuery) -> ErrorKind {
    build(q).unwrap_err().kind
}

#[test]
fn defaults() {
    let p = build(&SearchQuery::default()).unwrap();
    assert_eq!(get(&p, "categories"), Some("111"));
    assert_eq!(get(&p, "purity"), Some("100"));
    assert_eq!(get(&p, "sorting"), Some("date_added"));
    assert_eq!(get(&p, "order"), Some("desc"));
    assert_eq!(get(&p, "page"), Some("1"));
    for absent in [
        "q",
        "topRange",
        "seed",
        "colors",
        "ratios",
        "atleast",
        "resolutions",
    ] {
        assert_eq!(get(&p, absent), None, "{absent}");
    }
}

#[test]
fn categories_bitmask() {
    use WallpaperCategory::*;
    let cases: [(&[WallpaperCategory], &str); 5] = [
        (&[], "111"),
        (&[General], "100"),
        (&[Anime], "010"),
        (&[People, General], "101"),
        (&[General, Anime, People], "111"),
    ];
    for (cats, want) in cases {
        let q = SearchQuery {
            categories: cats.to_vec(),
            ..Default::default()
        };
        assert_eq!(
            get(&build(&q).unwrap(), "categories"),
            Some(want),
            "{cats:?}"
        );
    }
}

#[test]
fn ratings_bitmask_and_auth() {
    use ContentRating::*;
    let q = |r: &[ContentRating]| SearchQuery {
        ratings: r.to_vec(),
        ..Default::default()
    };
    assert_eq!(get(&build(&q(&[])).unwrap(), "purity"), Some("100"));
    assert_eq!(get(&build(&q(&[Sketchy])).unwrap(), "purity"), Some("010"));
    assert_eq!(
        get(&build(&q(&[Safe, Sketchy])).unwrap(), "purity"),
        Some("110")
    );
    assert_eq!(kind(&q(&[Restricted])), ErrorKind::AuthenticationRequired);
    assert_eq!(
        kind(&q(&[Safe, Restricted])),
        ErrorKind::AuthenticationRequired
    );
    let p = build_with(&q(&[Safe, Sketchy, Restricted]), true, 1, None).unwrap();
    assert_eq!(get(&p, "purity"), Some("111"));
}

#[test]
fn sorts_and_order() {
    for (s, want) in [
        (SortKey::DateAdded, "date_added"),
        (SortKey::Relevance, "relevance"),
        (SortKey::Views, "views"),
        (SortKey::Favorites, "favorites"),
        (SortKey::Toplist, "toplist"),
        (SortKey::Random, "random"),
    ] {
        let q = SearchQuery {
            sort: s,
            order: SortOrder::Ascending,
            ..Default::default()
        };
        let p = build(&q).unwrap();
        assert_eq!(get(&p, "sorting"), Some(want));
        if s == SortKey::Random {
            assert_eq!(get(&p, "order"), None);
        } else {
            assert_eq!(get(&p, "order"), Some("asc"));
        }
    }
}

#[test]
fn time_range_only_with_toplist() {
    let q = SearchQuery {
        time_range: Some(TimeRange::Week),
        ..Default::default()
    };
    assert_eq!(
        get(&build(&q).unwrap(), "topRange"),
        None,
        "dropped without toplist"
    );
    let table = [
        (TimeRange::Day, "1d"),
        (TimeRange::ThreeDays, "3d"),
        (TimeRange::Week, "1w"),
        (TimeRange::Month, "1M"),
        (TimeRange::ThreeMonths, "3M"),
        (TimeRange::SixMonths, "6M"),
        (TimeRange::Year, "1y"),
    ];
    for (r, want) in table {
        let q = SearchQuery {
            sort: SortKey::Toplist,
            time_range: Some(r),
            ..Default::default()
        };
        assert_eq!(get(&build(&q).unwrap(), "topRange"), Some(want));
    }
    let q = SearchQuery {
        sort: SortKey::Toplist,
        ..Default::default()
    };
    assert_eq!(
        get(&build(&q).unwrap(), "topRange"),
        Some("1M"),
        "default range"
    );
}

#[test]
fn seed_only_with_random() {
    let q = SearchQuery {
        sort: SortKey::Random,
        ..Default::default()
    };
    assert_eq!(
        get(&build_with(&q, false, 2, Some("abC123")).unwrap(), "seed"),
        Some("abC123")
    );
    let q2 = SearchQuery {
        sort: SortKey::Random,
        seed: Some("zzzzzz".into()),
        ..Default::default()
    };
    assert_eq!(get(&build(&q2).unwrap(), "seed"), Some("zzzzzz"));
    let q3 = SearchQuery {
        seed: Some("zzzzzz".into()),
        ..Default::default()
    };
    assert_eq!(
        get(&build_with(&q3, false, 1, Some("abC123")).unwrap(), "seed"),
        None
    );
    for bad in ["short", "toolong1", "ab c12", "ab-c12", "äbcdef"] {
        let q = SearchQuery {
            sort: SortKey::Random,
            seed: Some(bad.into()),
            ..Default::default()
        };
        assert_eq!(kind(&q), ErrorKind::InvalidQuery, "{bad}");
    }
}

#[test]
fn text_tags_uploader_similar_type() {
    let q = SearchQuery {
        text: "  mountain lake ".into(),
        required_tags: vec!["night sky".into(), "+snow".into()],
        excluded_tags: vec!["-people".into(), "car".into()],
        uploader: Some("@alice".into()),
        similar_to: Some("94x38z".into()),
        file_type: Some(FileType::Jpeg),
        ..Default::default()
    };
    assert_eq!(
        get(&build(&q).unwrap(), "q"),
        Some("mountain lake +\"night sky\" +snow -people -car @alice like:94x38z type:jpg")
    );
    let q = SearchQuery {
        file_type: Some(FileType::Png),
        ..Default::default()
    };
    assert_eq!(get(&build(&q).unwrap(), "q"), Some("type:png"));
}

#[test]
fn tag_id_rules() {
    let q = SearchQuery {
        tag_id: Some("1234".into()),
        ..Default::default()
    };
    assert_eq!(get(&build(&q).unwrap(), "q"), Some("id:1234"));
    for other in [
        SearchQuery {
            text: "x".into(),
            ..Default::default()
        },
        SearchQuery {
            required_tags: vec!["x".into()],
            ..Default::default()
        },
        SearchQuery {
            uploader: Some("bob".into()),
            ..Default::default()
        },
        SearchQuery {
            file_type: Some(FileType::Png),
            ..Default::default()
        },
    ] {
        let q = SearchQuery {
            tag_id: Some("1".into()),
            ..other
        };
        assert_eq!(kind(&q), ErrorKind::InvalidQuery);
    }
    for bad in ["", "12a", "-1"] {
        let q = SearchQuery {
            tag_id: Some(bad.into()),
            ..Default::default()
        };
        assert_eq!(kind(&q), ErrorKind::InvalidQuery, "{bad}");
    }
}

#[test]
fn invalid_terms_rejected() {
    for q in [
        SearchQuery {
            required_tags: vec!["  ".into()],
            ..Default::default()
        },
        SearchQuery {
            required_tags: vec!["a\"b".into()],
            ..Default::default()
        },
        SearchQuery {
            excluded_tags: vec!["-".into()],
            ..Default::default()
        },
        SearchQuery {
            uploader: Some("two words".into()),
            ..Default::default()
        },
        SearchQuery {
            similar_to: Some("bad id!".into()),
            ..Default::default()
        },
        SearchQuery {
            text: "a\nb".into(),
            ..Default::default()
        },
    ] {
        assert_eq!(kind(&q), ErrorKind::InvalidQuery, "{q:?}");
    }
}

#[test]
fn resolutions_and_ratios() {
    let q = SearchQuery {
        min_resolution: Some(Resolution {
            width: 1080,
            height: 2400,
        }),
        exact_resolutions: vec![
            Resolution {
                width: 1920,
                height: 1080,
            },
            Resolution {
                width: 1920,
                height: 1200,
            },
        ],
        ratios: vec![
            AspectRatioSpec {
                width: 16,
                height: 9,
            },
            AspectRatioSpec {
                width: 16,
                height: 10,
            },
        ],
        ..Default::default()
    };
    let p = build(&q).unwrap();
    assert_eq!(get(&p, "atleast"), Some("1080x2400"));
    assert_eq!(get(&p, "resolutions"), Some("1920x1080,1920x1200"));
    assert_eq!(get(&p, "ratios"), Some("16x9,16x10"));
    let zero = SearchQuery {
        min_resolution: Some(Resolution {
            width: 0,
            height: 5,
        }),
        ..Default::default()
    };
    assert_eq!(kind(&zero), ErrorKind::InvalidQuery);
}

#[test]
fn orientation_is_native_ratios() {
    for (o, want) in [
        (OrientationFilter::Portrait, Some("portrait")),
        (OrientationFilter::Landscape, Some("landscape")),
        (OrientationFilter::Square, Some("1x1")),
        (OrientationFilter::Any, None),
    ] {
        let q = SearchQuery {
            orientation: o,
            ..Default::default()
        };
        assert_eq!(get(&build(&q).unwrap(), "ratios"), want);
    }
    // Explicit ratios win; orientation stays a local predicate.
    let q = SearchQuery {
        orientation: OrientationFilter::Portrait,
        ratios: vec![AspectRatioSpec {
            width: 9,
            height: 20,
        }],
        ..Default::default()
    };
    assert_eq!(get(&build(&q).unwrap(), "ratios"), Some("9x20"));
}

fn fit_filter(
    w: u32,
    h: u32,
    max_upscale_percent: Option<u16>,
    allow_upscaling: bool,
) -> FitFilter {
    FitFilter {
        screen: ScreenSpec {
            width_px: w,
            height_px: h,
        },
        max_class: FitClass::Flexible,
        allow_upscaling,
        max_upscale_percent,
    }
}

#[test]
fn fit_narrows_orientation_and_minimum_size() {
    // Portrait phone, default fit (≤ 1.5× upscale): portrait ratios, at least 720x1600.
    let q = SearchQuery {
        fit: Some(fit_filter(1080, 2400, Some(50), true)),
        ..Default::default()
    };
    let p = build(&q).unwrap();
    assert_eq!(get(&p, "ratios"), Some("portrait"));
    assert_eq!(get(&p, "atleast"), Some("720x1600"));

    // Landscape screen: landscape ratios.
    let q = SearchQuery {
        fit: Some(fit_filter(2400, 1080, Some(50), true)),
        ..Default::default()
    };
    let p = build(&q).unwrap();
    assert_eq!(get(&p, "ratios"), Some("landscape"));
    assert_eq!(get(&p, "atleast"), Some("1600x720"));

    // No upscaling: the screen itself is the minimum.
    let q = SearchQuery {
        fit: Some(fit_filter(1080, 2400, None, false)),
        ..Default::default()
    };
    assert_eq!(get(&build(&q).unwrap(), "atleast"), Some("1080x2400"));

    // Unbounded upscaling: no size bound, orientation still narrowed.
    let q = SearchQuery {
        fit: Some(fit_filter(1080, 2400, None, true)),
        ..Default::default()
    };
    let p = build(&q).unwrap();
    assert_eq!(get(&p, "atleast"), None);
    assert_eq!(get(&p, "ratios"), Some("portrait"));
}

#[test]
fn fit_combines_with_the_users_own_choices() {
    // The user's minimum wins where it is larger, component-wise.
    let q = SearchQuery {
        fit: Some(fit_filter(1080, 2400, Some(50), true)),
        min_resolution: Some(Resolution {
            width: 1440,
            height: 1440,
        }),
        ..Default::default()
    };
    assert_eq!(get(&build(&q).unwrap(), "atleast"), Some("1440x1600"));
    // An explicit orientation or explicit ratios are never overridden by the fit.
    let q = SearchQuery {
        fit: Some(fit_filter(1080, 2400, Some(50), true)),
        orientation: OrientationFilter::Square,
        ..Default::default()
    };
    assert_eq!(get(&build(&q).unwrap(), "ratios"), Some("1x1"));
    let q = SearchQuery {
        fit: Some(fit_filter(1080, 2400, Some(50), true)),
        ratios: vec![AspectRatioSpec {
            width: 9,
            height: 16,
        }],
        ..Default::default()
    };
    assert_eq!(get(&build(&q).unwrap(), "ratios"), Some("9x16"));
    // A square screen implies no orientation.
    let q = SearchQuery {
        fit: Some(fit_filter(2000, 2000, Some(50), true)),
        ..Default::default()
    };
    assert_eq!(get(&build(&q).unwrap(), "ratios"), None);
}

#[test]
fn colours() {
    assert_eq!(PALETTE.len(), 29);
    for c in PALETTE {
        let q = SearchQuery {
            color: Some(c),
            ..Default::default()
        };
        let v = build(&q).unwrap();
        let s = get(&v, "colors").unwrap();
        assert_eq!(s.len(), 6);
        assert!(
            s.bytes()
                .all(|b| b.is_ascii_digit() || (b'a'..=b'f').contains(&b))
        );
        assert_eq!(u32::from_str_radix(s, 16).unwrap(), c);
    }
    let q = SearchQuery {
        color: Some(0x123456),
        ..Default::default()
    };
    assert_eq!(kind(&q), ErrorKind::InvalidQuery);
}

#[test]
fn page_is_at_least_one() {
    let q = SearchQuery::default();
    assert_eq!(
        get(&build_with(&q, false, 0, None).unwrap(), "page"),
        Some("1")
    );
    assert_eq!(
        get(&build_with(&q, false, 7, None).unwrap(), "page"),
        Some("7")
    );
}

#[test]
fn encoding_round_trips_special_characters() {
    let q = SearchQuery {
        text: "ñandú & co=1 #x %41 +plus 日本".into(),
        required_tags: vec!["a&b".into()],
        ..Default::default()
    };
    let params = build(&q).unwrap();
    let mut url = url::Url::parse("https://wallhaven.cc/api/v1/search").unwrap();
    url.query_pairs_mut()
        .extend_pairs(params.iter().map(|(k, v)| (*k, v.as_str())));
    let raw = url.query().unwrap();
    // Nothing structural leaks into the query string.
    assert!(!raw.contains(' ') && !raw.contains('#') && !raw.contains("co=1"));
    assert!(raw.contains("%26") && raw.contains("%2B") && raw.contains("%25"));
    let back: Vec<(String, String)> = url
        .query_pairs()
        .map(|(k, v)| (k.into(), v.into()))
        .collect();
    for (k, v) in &params {
        assert!(
            back.iter().any(|(bk, bv)| bk == k && bv == v),
            "{k} round trip"
        );
    }
    let qv = get(&params, "q").unwrap();
    assert!(qv.contains("ñandú & co=1 #x %41 +plus 日本") && !qv.contains("+\""));
}

#[test]
fn unsupported_capabilities_are_rejected() {
    let mut caps = capabilities();
    caps.sorts.retain(|s| *s != SortKey::Views);
    caps.file_types.clear();
    let q = SearchQuery {
        sort: SortKey::Views,
        ..Default::default()
    };
    let e = build_search_params(&q, &caps, false, 1, None).unwrap_err();
    assert_eq!(e.kind, ErrorKind::UnsupportedCapability);
    let q = SearchQuery {
        file_type: Some(FileType::Png),
        ..Default::default()
    };
    let e = build_search_params(&q, &caps, false, 1, None).unwrap_err();
    assert_eq!(e.kind, ErrorKind::UnsupportedCapability);
}

#[test]
fn capabilities_match_docs() {
    let c = capabilities();
    assert_eq!(c.page_size, 24);
    assert_eq!(c.pagination, PaginationKind::Page);
    assert_eq!(c.orientation, FilterSupport::Native);
    assert_eq!(c.fit_screen, FilterSupport::LocalRefinement);
    assert_eq!(c.default_time_range, Some(TimeRange::Month));
    assert!(
        c.ratings
            .iter()
            .any(|r| r.rating == ContentRating::Restricted && r.requires_auth)
    );
    assert!(c.ratings.iter().filter(|r| r.requires_auth).count() == 1);
}
