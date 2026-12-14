//! Centralised Wallhaven query builder. Every request parameter is produced here and encoded by
//! `url::Url::query_pairs_mut`; nothing is concatenated into a URL by hand.

use crate::domain::error::{CoreError, CoreResult};
use crate::domain::fit;
use crate::domain::model::{
    Capabilities, ContentRating, ErrorKind, FileType, OrientationFilter, SearchQuery, SortKey,
    SortOrder, TimeRange, WallpaperCategory,
};

/// The 29 colours the API accepts (docs/providers/wallhaven.md), `0xRRGGBB`.
pub const PALETTE: [u32; 29] = [
    0x660000, 0x990000, 0xcc0000, 0xcc3333, 0xea4c88, 0x993399, 0x663399, 0x333399, 0x0066cc,
    0x0099cc, 0x66cccc, 0x77cc33, 0x669900, 0x336600, 0x666600, 0x999900, 0xcccc33, 0xffff00,
    0xffcc33, 0xff9900, 0xff6600, 0xcc6633, 0x996633, 0x663300, 0x000000, 0x999999, 0xcccccc,
    0xffffff, 0x424153,
];

fn invalid(detail: &str) -> CoreError {
    CoreError::new(ErrorKind::InvalidQuery, detail)
}

fn unsupported(detail: &str) -> CoreError {
    CoreError::new(ErrorKind::UnsupportedCapability, detail)
}

/// True for `[a-zA-Z0-9]{6}`.
pub fn is_valid_seed(seed: &str) -> bool {
    seed.len() == 6 && seed.bytes().all(|b| b.is_ascii_alphanumeric())
}

fn clean_term(raw: &str, what: &str) -> CoreResult<String> {
    let t = raw.trim().trim_start_matches(['+', '-', '@']).trim();
    if t.is_empty() {
        return Err(invalid(&format!("empty {what}")));
    }
    if t.chars().any(|c| c.is_control() || c == '"') {
        return Err(invalid(&format!("illegal character in {what}")));
    }
    Ok(t.to_string())
}

/// A tag term; multi-word tags are quoted so they stay one term.
fn tag_term(prefix: char, raw: &str) -> CoreResult<String> {
    let t = clean_term(raw, "tag")?;
    if t.chars().any(char::is_whitespace) {
        Ok(format!("{prefix}\"{t}\""))
    } else {
        Ok(format!("{prefix}{t}"))
    }
}

fn time_range_param(r: TimeRange) -> &'static str {
    match r {
        TimeRange::Day => "1d",
        TimeRange::ThreeDays => "3d",
        TimeRange::Week => "1w",
        TimeRange::Month => "1M",
        TimeRange::ThreeMonths => "3M",
        TimeRange::SixMonths => "6M",
        TimeRange::Year => "1y",
    }
}

fn sort_param(s: SortKey) -> &'static str {
    match s {
        SortKey::DateAdded => "date_added",
        SortKey::Relevance => "relevance",
        SortKey::Random => "random",
        SortKey::Views => "views",
        SortKey::Favorites => "favorites",
        SortKey::Toplist => "toplist",
        // Not in the capabilities: rejected by the capability check before this is reached.
        SortKey::HighestRated | SortKey::Downloads | SortKey::Oldest => "toplist",
    }
}

fn bit(on: bool) -> char {
    if on { '1' } else { '0' }
}

/// Builds the ordered `(name, value)` pairs of `GET /search`.
///
/// `seed` is the effective random seed (from the feed or the query); it is only emitted with
/// `SortKey::Random`. `has_credential` tells whether a key is stored: Restricted content without
/// one fails with `AuthenticationRequired` before any request.
pub fn build_search_params(
    q: &SearchQuery,
    caps: &Capabilities,
    has_credential: bool,
    page: u32,
    seed: Option<&str>,
) -> CoreResult<Vec<(&'static str, String)>> {
    let mut terms: Vec<String> = Vec::new();
    let text = q.text.trim();
    if !text.is_empty() {
        if text.chars().any(char::is_control) {
            return Err(invalid("control character in text"));
        }
        terms.push(text.to_string());
    }
    for t in &q.required_tags {
        terms.push(tag_term('+', t)?);
    }
    for t in &q.excluded_tags {
        terms.push(tag_term('-', t)?);
    }
    if let Some(u) = &q.uploader {
        let u = clean_term(u, "uploader")?;
        if u.chars().any(char::is_whitespace) {
            return Err(invalid("uploader contains whitespace"));
        }
        terms.push(format!("@{u}"));
    }
    if let Some(sim) = &q.similar_to {
        let sim = sim.trim();
        if sim.is_empty() || !sim.bytes().all(|b| b.is_ascii_alphanumeric()) {
            return Err(invalid("similar_to must be a wallpaper id"));
        }
        terms.push(format!("like:{sim}"));
    }
    if let Some(ft) = q.file_type {
        if !caps.file_types.contains(&ft) {
            return Err(unsupported("file type"));
        }
        terms.push(
            match ft {
                FileType::Png => "type:png",
                FileType::Jpeg => "type:jpg",
            }
            .to_string(),
        );
    }
    if let Some(id) = &q.tag_id {
        let id = id.trim();
        if id.is_empty() || !id.bytes().all(|b| b.is_ascii_digit()) {
            return Err(invalid("tag_id must be numeric"));
        }
        if !terms.is_empty() {
            return Err(invalid("tag_id cannot be combined with other search terms"));
        }
        terms.push(format!("id:{id}"));
    }

    let mut params: Vec<(&'static str, String)> = Vec::new();
    if !terms.is_empty() {
        params.push(("q", terms.join(" ")));
    }

    // Categories: bitmask general/anime/people, provider default 111.
    let cats = if q.categories.is_empty() {
        &caps.default_categories
    } else {
        &q.categories
    };
    if let Some(c) = cats.iter().find(|c| !caps.categories.contains(c)) {
        return Err(unsupported(&format!("category {c:?}")));
    }
    params.push((
        "categories",
        [
            WallpaperCategory::General,
            WallpaperCategory::Anime,
            WallpaperCategory::People,
        ]
        .iter()
        .map(|c| bit(cats.contains(c)))
        .collect(),
    ));

    // Purity: bitmask sfw/sketchy/nsfw, default 100.
    let ratings: &[ContentRating] = if q.ratings.is_empty() {
        &[ContentRating::Safe]
    } else {
        &q.ratings
    };
    for r in ratings {
        let cap = caps
            .ratings
            .iter()
            .find(|c| c.rating == *r)
            .ok_or_else(|| unsupported("rating"))?;
        if cap.requires_auth && !has_credential {
            return Err(CoreError::new(
                ErrorKind::AuthenticationRequired,
                "restricted content needs an API key",
            ));
        }
    }
    params.push((
        "purity",
        [
            ContentRating::Safe,
            ContentRating::Sketchy,
            ContentRating::Restricted,
        ]
        .iter()
        .map(|r| bit(ratings.contains(r)))
        .collect(),
    ));

    if !caps.sorts.contains(&q.sort) {
        return Err(unsupported("sort"));
    }
    params.push(("sorting", sort_param(q.sort).to_string()));
    if q.sort != SortKey::Random {
        params.push((
            "order",
            match q.order {
                SortOrder::Descending => "desc",
                SortOrder::Ascending => "asc",
            }
            .to_string(),
        ));
    }
    if q.sort == SortKey::Toplist {
        let range = q
            .time_range
            .or(caps.default_time_range)
            .unwrap_or(TimeRange::Month);
        if !caps.time_ranges.contains(&range) {
            return Err(unsupported("time range"));
        }
        params.push(("topRange", time_range_param(range).to_string()));
    }
    if q.sort == SortKey::Random
        && let Some(s) = seed.or(q.seed.as_deref())
    {
        if !is_valid_seed(s) {
            return Err(invalid("seed must be 6 alphanumeric characters"));
        }
        params.push(("seed", s.to_string()));
    }

    if let Some(r) = q.min_resolution
        && (r.width == 0 || r.height == 0)
    {
        return Err(invalid("zero resolution"));
    }
    // "Fits my screen" stays a local refinement, but the API can skip what it would discard:
    // images smaller than the fit's scale limit allows (`atleast`, component-wise max with the
    // user's own minimum) and, without an explicit orientation, the other orientation (`ratios`).
    // Measured live on 2026-12-12: 0 matches in 4 unfiltered pages, 8–20 per page narrowed
    // (docs/architecture/pagination.md#fit-my-screen).
    let fit_min = q.fit.as_ref().and_then(fit::min_source_size);
    let at_least = match (q.min_resolution, fit_min) {
        (Some(r), Some((w, h))) => Some((r.width.max(w), r.height.max(h))),
        (Some(r), None) => Some((r.width, r.height)),
        (None, fit) => fit,
    };
    if let Some((w, h)) = at_least {
        params.push(("atleast", format!("{w}x{h}")));
    }
    if !q.exact_resolutions.is_empty() {
        if q.exact_resolutions
            .iter()
            .any(|r| r.width == 0 || r.height == 0)
        {
            return Err(invalid("zero resolution"));
        }
        params.push((
            "resolutions",
            q.exact_resolutions
                .iter()
                .map(|r| format!("{}x{}", r.width, r.height))
                .collect::<Vec<_>>()
                .join(","),
        ));
    }
    // Orientation is native (verified live 2026-12-10: `ratios=portrait|landscape|1x1`). When
    // explicit ratios are given they win and the orientation is only applied locally.
    if !q.ratios.is_empty() {
        if q.ratios.iter().any(|r| r.width == 0 || r.height == 0) {
            return Err(invalid("zero ratio"));
        }
        params.push((
            "ratios",
            q.ratios
                .iter()
                .map(|r| format!("{}x{}", r.width, r.height))
                .collect::<Vec<_>>()
                .join(","),
        ));
    } else {
        match q.orientation {
            OrientationFilter::Any => {
                // A fit filter narrows the query to the screen's orientation only when no image
                // of the other orientation could pass its crop bound (fit::implied_orientation).
                match q.fit.as_ref().and_then(fit::implied_orientation) {
                    Some(true) => params.push(("ratios", "portrait".into())),
                    Some(false) => params.push(("ratios", "landscape".into())),
                    None => {}
                }
            }
            OrientationFilter::Portrait => params.push(("ratios", "portrait".into())),
            OrientationFilter::Landscape => params.push(("ratios", "landscape".into())),
            OrientationFilter::Square => params.push(("ratios", "1x1".into())),
        }
    }
    if let Some(c) = q.color {
        if !caps.color_palette.contains(&c) {
            return Err(invalid("colour is not in the provider palette"));
        }
        params.push(("colors", format!("{c:06x}")));
    }
    params.push(("page", page.max(1).to_string()));
    Ok(params)
}
