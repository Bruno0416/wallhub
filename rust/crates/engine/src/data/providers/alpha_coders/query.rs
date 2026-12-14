//! Alpha Coders request builder. Every parameter is produced here and encoded by
//! `url::Url::query_pairs_mut`; the API key is never part of the pairs (the HTTP client attaches
//! it, see `mod.rs`).

use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{
    Capabilities, Catalog, ContentRating, ErrorKind, OrientationFilter, SearchQuery, SortKey,
};

/// Longest `search?term=` the API accepts.
pub const MAX_TERM_CHARS: usize = 128;
/// Longest tag autocomplete term this client sends.
pub const MAX_SUGGEST_CHARS: usize = 64;

/// Which endpoint serves a query.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Endpoint {
    /// `GET random`: one unpaged batch.
    Random,
    /// `GET tags/{id}`: content of a tag (id is digits only).
    Tag(String),
    /// `GET search?term=`.
    Search(String),
    /// `GET contents`.
    Contents,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct BuiltRequest {
    pub endpoint: Endpoint,
    /// Path relative to the API base (`contents`, `tags/42`, ...).
    pub path: String,
    pub params: Vec<(&'static str, String)>,
}

fn invalid(detail: &str) -> CoreError {
    CoreError::new(ErrorKind::InvalidQuery, detail)
}

fn unsupported(detail: &str) -> CoreError {
    CoreError::new(ErrorKind::UnsupportedCapability, detail)
}

/// `content_type` value of a catalogue.
pub fn content_type(catalog: Option<Catalog>) -> &'static str {
    match catalog.unwrap_or(Catalog::Mobile) {
        Catalog::Mobile => "mobile_wallpaper",
        Catalog::Desktop => "wallpaper",
    }
}

/// Decimal text without trailing zeros (`1.7600` -> `1.76`, `10.0000` -> `10`).
fn float(v: f64) -> String {
    let s = format!("{v:.4}");
    s.trim_end_matches('0').trim_end_matches('.').to_string()
}

/// Rejects every non-empty field the provider cannot honour (never silently ignored).
fn reject_unsupported(q: &SearchQuery, caps: &Capabilities) -> CoreResult<()> {
    if !q.required_tags.is_empty() || !q.excluded_tags.is_empty() {
        return Err(unsupported("tag filters"));
    }
    if q.uploader.is_some() {
        return Err(unsupported("uploader filter"));
    }
    if q.similar_to.is_some() {
        return Err(unsupported("similar wallpapers"));
    }
    if q.file_type.is_some() {
        return Err(unsupported("file type"));
    }
    if !q.categories.is_empty() {
        return Err(unsupported("categories"));
    }
    if q.ratings.iter().any(|r| *r != ContentRating::Safe) {
        return Err(unsupported("rating"));
    }
    if !q.exact_resolutions.is_empty() {
        return Err(unsupported("exact resolutions"));
    }
    if q.time_range.is_some() {
        return Err(unsupported("time range"));
    }
    if let Some(c) = q.catalog
        && !caps.catalogs.contains(&c)
    {
        return Err(unsupported("catalog"));
    }
    if !caps.sorts.contains(&q.sort) {
        return Err(unsupported("sort"));
    }
    Ok(())
}

/// `min_ratio` / `max_ratio`: the envelope of the requested ratios +-1 %, else the orientation.
fn ratio_params(q: &SearchQuery) -> CoreResult<Option<(String, String)>> {
    if !q.ratios.is_empty() {
        if q.ratios.iter().any(|r| r.width == 0 || r.height == 0) {
            return Err(invalid("zero ratio"));
        }
        let values = q
            .ratios
            .iter()
            .map(|r| f64::from(r.width) / f64::from(r.height));
        let lo = values.clone().fold(f64::MAX, f64::min) * 0.99;
        let hi = values.fold(f64::MIN, f64::max) * 1.01;
        return Ok(Some((float(lo), float(hi))));
    }
    Ok(match q.orientation {
        OrientationFilter::Any => None,
        OrientationFilter::Portrait => Some(("0.1".into(), "0.99".into())),
        OrientationFilter::Landscape => Some(("1.01".into(), "10".into())),
        OrientationFilter::Square => Some(("0.99".into(), "1.01".into())),
    })
}

fn clean_text(raw: &str, max: usize, what: &str) -> CoreResult<String> {
    let t = raw.trim();
    if t.chars().count() > max {
        return Err(invalid(&format!("{what} is too long")));
    }
    if t.chars().any(char::is_control) {
        return Err(invalid(&format!("control character in {what}")));
    }
    Ok(t.to_string())
}

/// Validates a tag autocomplete term (1..=64 characters after trimming).
pub fn suggestion_term(raw: &str) -> CoreResult<String> {
    let t = clean_text(raw, MAX_SUGGEST_CHARS, "term")?;
    if t.is_empty() {
        return Err(invalid("empty term"));
    }
    Ok(t)
}

/// True for a non-empty run of ASCII digits (ids interpolated into a path).
pub fn is_numeric_id(s: &str) -> bool {
    !s.is_empty() && s.len() <= 20 && s.bytes().all(|b| b.is_ascii_digit())
}

/// Builds the endpoint and ordered parameters of one search page.
///
/// Endpoint choice: `Random` sort -> `random`; `tag_id` -> `tags/{id}`; non-empty text ->
/// `search`; otherwise `contents`. `random` takes no page and no sort (the API returns up to 30
/// shuffled items); text and tag cannot be combined with it, nor with each other.
pub fn build_request(q: &SearchQuery, caps: &Capabilities, page: u32) -> CoreResult<BuiltRequest> {
    reject_unsupported(q, caps)?;
    let text = clean_text(&q.text, MAX_TERM_CHARS, "text")?;
    let tag_id = q.tag_id.as_deref().map(str::trim);
    if let Some(id) = tag_id
        && !is_numeric_id(id)
    {
        return Err(invalid("tag_id must be numeric"));
    }
    if tag_id.is_some() && !text.is_empty() {
        return Err(invalid("tag_id cannot be combined with text"));
    }
    let random = q.sort == SortKey::Random;
    if random && (tag_id.is_some() || !text.is_empty()) {
        return Err(invalid("random cannot be combined with text or a tag"));
    }

    let (endpoint, path) = if random {
        (Endpoint::Random, "random".to_string())
    } else if let Some(id) = tag_id {
        (Endpoint::Tag(id.to_string()), format!("tags/{id}"))
    } else if !text.is_empty() {
        (Endpoint::Search(text.clone()), "search".to_string())
    } else {
        (Endpoint::Contents, "contents".to_string())
    };

    let mut params: Vec<(&'static str, String)> =
        vec![("content_type", content_type(q.catalog).to_string())];
    if !random {
        let sort = match q.sort {
            SortKey::DateAdded => "newest",
            SortKey::HighestRated => "highest_rated",
            _ => return Err(unsupported("sort")),
        };
        params.push(("sort", sort.to_string()));
        params.push(("page", page.max(1).to_string()));
    }
    if let Some(r) = q.min_resolution {
        if r.width == 0 || r.height == 0 {
            return Err(invalid("zero resolution"));
        }
        params.push(("width", r.width.to_string()));
        params.push(("height", r.height.to_string()));
        params.push(("operator", "min".to_string()));
    }
    if let Some((lo, hi)) = ratio_params(q)? {
        params.push(("min_ratio", lo));
        params.push(("max_ratio", hi));
    }
    if let Endpoint::Search(term) = &endpoint {
        params.push(("term", term.clone()));
    }
    Ok(BuiltRequest {
        endpoint,
        path,
        params,
    })
}
