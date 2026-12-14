//! Provider-independent checks of the colour part of a [`SearchQuery`] against the active
//! provider's [`Capabilities`]. Applied when a feed opens, for every provider.

use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{
    Capabilities, ErrorKind, FilterSupport, MAX_PALETTE_COLORS, SearchQuery,
};

/// Fewest colours of a palette search (one colour is `SearchQuery::color`).
pub const MIN_PALETTE_COLORS: usize = 2;

/// Validates `palette` and `color`.
///
/// Errors: `InvalidQuery` when `palette` has fewer than 2 or more than 5 colours or is combined
/// with `color`; `UnsupportedCapability` when the provider does not declare palette search.
pub fn validate_color_query(caps: &Capabilities, q: &SearchQuery) -> CoreResult<()> {
    if !q.palette.is_empty() {
        if q.color.is_some() {
            return Err(CoreError::new(
                ErrorKind::InvalidQuery,
                "palette and color cannot be combined",
            ));
        }
        if !(MIN_PALETTE_COLORS..=MAX_PALETTE_COLORS).contains(&q.palette.len()) {
            return Err(CoreError::new(
                ErrorKind::InvalidQuery,
                "palette must have 2 to 5 colours",
            ));
        }
        if q.palette.iter().any(|&c| c > 0xFF_FFFF) {
            return Err(CoreError::new(
                ErrorKind::InvalidQuery,
                "palette colour out of range",
            ));
        }
        if caps.palette_search == FilterSupport::Unsupported {
            return Err(CoreError::new(
                ErrorKind::UnsupportedCapability,
                "palette search",
            ));
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn caps(palette: FilterSupport) -> Capabilities {
        let mut c: Capabilities = serde_json::from_value(serde_json::json!({
            "text_search": true, "tag_filters": false, "uploader_filter": false,
            "tag_id_filter": false, "similar": false, "file_types": [], "categories": [],
            "default_categories": [], "ratings": [], "sorts": ["Relevance"],
            "default_sort": "Relevance", "sort_order": false, "time_ranges": [],
            "default_time_range": null, "seeded_random": false, "min_resolution": false,
            "exact_resolutions": false, "ratios": false, "orientation": "Unsupported",
            "color_palette": [], "fit_screen": "Unsupported", "pagination": "Page",
            "page_size": 30
        }))
        .unwrap();
        c.palette_search = palette;
        c
    }

    fn q(palette: Vec<u32>, color: Option<u32>) -> SearchQuery {
        SearchQuery {
            palette,
            color,
            ..SearchQuery::default()
        }
    }

    #[test]
    fn palette_size_and_exclusivity() {
        let c = caps(FilterSupport::LocalRefinement);
        assert!(validate_color_query(&c, &q(vec![], None)).is_ok());
        assert!(validate_color_query(&c, &q(vec![1, 2], None)).is_ok());
        assert!(validate_color_query(&c, &q(vec![1, 2, 3, 4, 5], None)).is_ok());
        for bad in [vec![1], vec![1, 2, 3, 4, 5, 6], vec![1, 0x1_000_000]] {
            let e = validate_color_query(&c, &q(bad, None)).unwrap_err();
            assert_eq!(e.kind, ErrorKind::InvalidQuery);
        }
        let e = validate_color_query(&c, &q(vec![1, 2], Some(3))).unwrap_err();
        assert_eq!(e.kind, ErrorKind::InvalidQuery);
    }

    #[test]
    fn undeclared_palette_search_is_unsupported() {
        let c = caps(FilterSupport::Unsupported);
        let e = validate_color_query(&c, &q(vec![1, 2], None)).unwrap_err();
        assert_eq!(e.kind, ErrorKind::UnsupportedCapability);
        assert!(validate_color_query(&c, &q(vec![], Some(1))).is_ok());
    }

    #[test]
    fn stored_queries_with_retired_fields_still_deserialise() {
        // Searches saved before v0.5.0 may carry `tones` and `collection` (retired catalogues).
        let json = serde_json::json!({
            "text": "", "required_tags": [], "excluded_tags": [], "uploader": null,
            "tag_id": null, "similar_to": null, "file_type": null, "categories": [],
            "ratings": [], "sort": "DateAdded", "order": "Descending", "time_range": null,
            "seed": null, "min_resolution": null, "exact_resolutions": [], "ratios": [],
            "orientation": "Any", "color": null, "fit": null,
            "tones": ["Dark"], "collection": "black-holes"
        });
        let q: SearchQuery = serde_json::from_value(json).unwrap();
        assert_eq!(q, SearchQuery::default());
    }
}
