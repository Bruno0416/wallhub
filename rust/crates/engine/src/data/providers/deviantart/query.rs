//! DeviantArt request building: one tag per query (`GET /browse/tags?tag=`), offset paging, the
//! curated wallpaper tags used when nothing is typed, and the fields this provider rejects.

use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{Capabilities, Catalog, ContentRating, ErrorKind, SearchQuery};

/// Items per request (the API allows 1 to 50).
pub const PAGE_SIZE: u32 = 24;
/// Largest `offset` the API accepts.
pub const MAX_OFFSET: u32 = 50_000;
/// Last page whose offset stays within [`MAX_OFFSET`].
pub const MAX_PAGE: u32 = MAX_OFFSET / PAGE_SIZE + 1;
/// Longest tag sent (DeviantArt tags are short single words).
pub const MAX_TAG_CHARS: usize = 50;

/// Wallpaper-related tags offered when nothing is typed (suggestions), in display order. Each is
/// an ordinary tag of `browse/tags`; none implies a native wallpaper filter.
pub const FEATURED_TAGS: &[&str] = &[
    "wallpaper",
    "mobilewallpaper",
    "phonewallpaper",
    "amoled",
    "abstract",
    "digitalart",
    "minimalist",
    "fantasy",
    "landscape",
    "pixelart",
];

/// Tag browsed when the query has no text: the catalogue's wallpaper tag.
pub fn default_tag(catalog: Option<Catalog>) -> &'static str {
    match catalog.unwrap_or(Catalog::Mobile) {
        Catalog::Mobile => "mobilewallpaper",
        Catalog::Desktop => "wallpaper",
    }
}

fn unsupported(detail: &str) -> CoreError {
    CoreError::new(ErrorKind::UnsupportedCapability, detail)
}

/// Normalises typed text into one tag: lowercase, `#` and whitespace dropped, `[a-z0-9_]` only.
/// `InvalidQuery` when nothing usable is left or it is too long.
pub fn normalize_tag(raw: &str) -> CoreResult<String> {
    let tag: String = raw
        .trim()
        .trim_start_matches('#')
        .chars()
        .filter(|c| !c.is_whitespace())
        .flat_map(char::to_lowercase)
        .filter(|c| c.is_ascii_alphanumeric() || *c == '_')
        .collect();
    if tag.is_empty() {
        return Err(CoreError::new(ErrorKind::InvalidQuery, "empty tag"));
    }
    if tag.chars().count() > MAX_TAG_CHARS {
        return Err(CoreError::new(ErrorKind::InvalidQuery, "tag is too long"));
    }
    Ok(tag)
}

/// The tag a query browses. Fields the provider cannot honour are refused, never ignored.
/// Orientation and fit are local refinements applied by the feed, so they pass through.
pub fn tag_for(q: &SearchQuery, caps: &Capabilities) -> CoreResult<String> {
    if !q.required_tags.is_empty() || !q.excluded_tags.is_empty() {
        return Err(unsupported("tag filters"));
    }
    if q.uploader.is_some() || q.tag_id.is_some() || q.similar_to.is_some() {
        return Err(unsupported("uploader, tag id or similar"));
    }
    if q.file_type.is_some() || !q.categories.is_empty() || q.time_range.is_some() {
        return Err(unsupported("file type, categories or time range"));
    }
    if q.ratings.iter().any(|r| *r != ContentRating::Safe) {
        return Err(unsupported("mature content"));
    }
    if q.min_resolution.is_some() || !q.exact_resolutions.is_empty() || !q.ratios.is_empty() {
        return Err(unsupported("resolution or ratio"));
    }
    if q.color.is_some() || !q.palette.is_empty() {
        return Err(unsupported("colour"));
    }
    if let Some(c) = q.catalog
        && !caps.catalogs.contains(&c)
    {
        return Err(unsupported("catalog"));
    }
    if !caps.sorts.contains(&q.sort) {
        return Err(unsupported("sort"));
    }
    if q.text.trim().is_empty() {
        return Ok(default_tag(q.catalog).to_string());
    }
    normalize_tag(&q.text)
}

/// `offset` of a 1-based page, or `None` beyond the API's offset limit.
pub fn offset_of(page: u32) -> Option<u32> {
    let offset = page.max(1).checked_sub(1)?.checked_mul(PAGE_SIZE)?;
    (offset <= MAX_OFFSET).then_some(offset)
}

/// Curated tags starting with `prefix` (already normalised), in display order.
pub fn featured_matching(prefix: &str) -> Vec<&'static str> {
    FEATURED_TAGS
        .iter()
        .copied()
        .filter(|t| t.starts_with(prefix))
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn tags_are_normalised_to_one_word() {
        assert_eq!(normalize_tag("  #Dark Fantasy ").unwrap(), "darkfantasy");
        assert_eq!(normalize_tag("pixel_art").unwrap(), "pixel_art");
        assert_eq!(normalize_tag("Ñandú-art!").unwrap(), "andart");
        assert_eq!(
            normalize_tag("###").unwrap_err().kind,
            ErrorKind::InvalidQuery
        );
        assert!(normalize_tag(&"a".repeat(51)).is_err());
    }

    #[test]
    fn pages_map_to_offsets_within_the_api_limit() {
        assert_eq!(offset_of(1), Some(0));
        assert_eq!(offset_of(0), Some(0));
        assert_eq!(offset_of(3), Some(48));
        assert_eq!(offset_of(MAX_PAGE), Some((MAX_PAGE - 1) * PAGE_SIZE));
        const { assert!((MAX_PAGE - 1) * PAGE_SIZE <= MAX_OFFSET) };
        assert_eq!(offset_of(MAX_PAGE + 1), None);
    }

    #[test]
    fn featured_tags_filter_by_prefix() {
        assert_eq!(featured_matching("mi"), vec!["minimalist"]);
        assert_eq!(featured_matching("").len(), FEATURED_TAGS.len());
        assert!(featured_matching("zzz").is_empty());
    }
}
