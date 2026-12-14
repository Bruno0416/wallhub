//! Wallhaven JSON DTOs and normalisation into the shared model. Never panics on input: every
//! malformed or incomplete document becomes `InvalidResponse`.

use serde::Deserialize;

use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{
    ContentRating, ErrorKind, SearchPage, Tag, WallpaperCategory, WallpaperDetail, WallpaperKey,
    WallpaperSummary,
};

pub const PROVIDER_ID: &str = "wallhaven";

fn bad(detail: impl Into<String>) -> CoreError {
    CoreError::new(ErrorKind::InvalidResponse, detail)
}

#[derive(Debug, Deserialize)]
struct SearchDto {
    data: Vec<ItemDto>,
    meta: MetaDto,
}

#[derive(Debug, Deserialize)]
struct MetaDto {
    current_page: u32,
    last_page: u32,
    total: Option<u64>,
    #[serde(default)]
    seed: Option<String>,
}

#[derive(Debug, Deserialize)]
struct DetailDto {
    data: ItemDto,
}

#[derive(Debug, Deserialize)]
struct ItemDto {
    id: String,
    url: String,
    #[serde(default)]
    source: Option<String>,
    purity: String,
    #[serde(default)]
    category: Option<String>,
    dimension_x: u32,
    dimension_y: u32,
    #[serde(default)]
    file_size: Option<u64>,
    #[serde(default)]
    file_type: Option<String>,
    #[serde(default)]
    created_at: Option<String>,
    #[serde(default)]
    colors: Vec<String>,
    path: String,
    thumbs: ThumbsDto,
    #[serde(default)]
    views: Option<u64>,
    #[serde(default)]
    favorites: Option<u64>,
    #[serde(default)]
    uploader: Option<UploaderDto>,
    #[serde(default)]
    tags: Vec<TagDto>,
}

#[derive(Debug, Deserialize)]
struct ThumbsDto {
    #[serde(default)]
    large: Option<String>,
    #[serde(default)]
    original: Option<String>,
    #[serde(default)]
    small: Option<String>,
}

#[derive(Debug, Deserialize)]
struct UploaderDto {
    username: String,
}

#[derive(Debug, Deserialize)]
struct TagDto {
    id: u64,
    name: String,
    #[serde(default)]
    category: Option<String>,
    purity: String,
}

fn rating(p: &str) -> CoreResult<ContentRating> {
    match p {
        "sfw" => Ok(ContentRating::Safe),
        "sketchy" => Ok(ContentRating::Sketchy),
        "nsfw" => Ok(ContentRating::Restricted),
        other => Err(bad(format!("unknown purity {other:?}"))),
    }
}

fn category(c: Option<&str>) -> Option<WallpaperCategory> {
    match c? {
        "general" => Some(WallpaperCategory::General),
        "anime" => Some(WallpaperCategory::Anime),
        "people" => Some(WallpaperCategory::People),
        _ => None,
    }
}

/// `#rrggbb` -> `0xRRGGBB`.
fn parse_color(s: &str) -> Option<u32> {
    let h = s.strip_prefix('#')?;
    if h.len() != 6 || !h.bytes().all(|b| b.is_ascii_hexdigit()) {
        return None;
    }
    u32::from_str_radix(h, 16).ok()
}

/// `YYYY-MM-DD HH:MM:SS` (UTC) -> epoch milliseconds.
pub fn parse_timestamp_ms(s: &str) -> Option<i64> {
    let b = s.as_bytes();
    if b.len() != 19
        || b[4] != b'-'
        || b[7] != b'-'
        || b[10] != b' '
        || b[13] != b':'
        || b[16] != b':'
    {
        return None;
    }
    let num = |r: std::ops::Range<usize>| -> Option<i64> {
        let part = s.get(r)?;
        if !part.bytes().all(|c| c.is_ascii_digit()) {
            return None;
        }
        part.parse().ok()
    };
    let (y, mo, d) = (num(0..4)?, num(5..7)?, num(8..10)?);
    let (h, mi, sec) = (num(11..13)?, num(14..16)?, num(17..19)?);
    if !(1..=12).contains(&mo) || !(1..=31).contains(&d) || h > 23 || mi > 59 || sec > 60 {
        return None;
    }
    // Days from civil (Howard Hinnant).
    let y2 = if mo <= 2 { y - 1 } else { y };
    let era = y2.div_euclid(400);
    let yoe = y2 - era * 400;
    let mp = (mo + 9) % 12;
    let doy = (153 * mp + 2) / 5 + d - 1;
    let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
    let days = era * 146_097 + doe - 719_468;
    Some(((days * 24 + h) * 60 + mi) * 60_000 + sec * 1000)
}

fn non_empty(s: Option<String>) -> Option<String> {
    s.map(|v| v.trim().to_string()).filter(|v| !v.is_empty())
}

impl ItemDto {
    fn into_summary(self) -> CoreResult<WallpaperSummary> {
        if self.id.is_empty() || self.dimension_x == 0 || self.dimension_y == 0 {
            return Err(bad("item without id or dimensions"));
        }
        let rating = rating(&self.purity)?;
        // The grid needs ratio-faithful thumbnails (ADR-0025): `large` and `small` are fixed
        // crops (300x200), `original` keeps the image aspect ratio. The preview is unchanged.
        let fallback = non_empty(self.thumbs.large.clone())
            .or_else(|| non_empty(self.thumbs.small.clone()))
            .or_else(|| non_empty(self.thumbs.original.clone()))
            .ok_or_else(|| bad("item without thumbnails"))?;
        let thumb = non_empty(self.thumbs.original.clone()).unwrap_or_else(|| fallback.clone());
        let preview = non_empty(self.thumbs.original)
            .or_else(|| non_empty(self.thumbs.large))
            .unwrap_or(fallback);
        if self.path.is_empty() {
            return Err(bad("item without original path"));
        }
        Ok(WallpaperSummary {
            key: WallpaperKey {
                provider_id: PROVIDER_ID.to_string(),
                external_id: self.id,
            },
            width: self.dimension_x,
            height: self.dimension_y,
            file_size: self.file_size,
            mime: non_empty(self.file_type),
            category: category(self.category.as_deref()),
            rating,
            thumb_url: thumb,
            preview_url: preview,
            original_url: self.path,
            page_url: self.url,
            source_url: non_empty(self.source),
            colors: self.colors.iter().filter_map(|c| parse_color(c)).collect(),
            favorites: self.favorites,
            views: self.views,
            created_at: self.created_at.as_deref().and_then(parse_timestamp_ms),
            // Wallhaven does not publish file checksums.
            md5: None,
            attribution: None,
            tones: Vec::new(),
            download_availability: None,
            tags: Vec::new(),
        })
    }
}

pub fn parse_search(body: &[u8]) -> CoreResult<SearchPage> {
    let dto: SearchDto =
        serde_json::from_slice(body).map_err(|e| bad(format!("search json: {e}")))?;
    let items = dto
        .data
        .into_iter()
        .map(ItemDto::into_summary)
        .collect::<CoreResult<Vec<_>>>()?;
    Ok(SearchPage {
        items,
        page: dto.meta.current_page.max(1),
        last_page: Some(dto.meta.last_page.max(1)),
        total: dto.meta.total,
        seed: dto.meta.seed.filter(|s| !s.is_empty()),
    })
}

pub fn parse_detail(body: &[u8]) -> CoreResult<WallpaperDetail> {
    let dto: DetailDto =
        serde_json::from_slice(body).map_err(|e| bad(format!("detail json: {e}")))?;
    let uploader = dto
        .data
        .uploader
        .as_ref()
        .map(|u| u.username.clone())
        .filter(|u| !u.is_empty());
    let tags = dto
        .data
        .tags
        .iter()
        .map(|t| {
            Ok(Tag {
                id: t.id.to_string(),
                name: t.name.clone(),
                category: t.category.clone().filter(|c| !c.is_empty()),
                rating: rating(&t.purity)?,
            })
        })
        .collect::<CoreResult<Vec<_>>>()?;
    Ok(WallpaperDetail {
        summary: dto.data.into_summary()?,
        tags,
        uploader,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn timestamp_parser() {
        assert_eq!(parse_timestamp_ms("1970-01-01 00:00:00"), Some(0));
        assert_eq!(
            parse_timestamp_ms("2000-03-01 00:00:01"),
            Some(951_868_801_000)
        );
        assert_eq!(
            parse_timestamp_ms("2024-02-29 12:00:00"),
            Some(1_709_208_000_000)
        );
        assert_eq!(parse_timestamp_ms("1969-12-31 23:59:59"), Some(-1000));
        for bad in [
            "",
            "2024-13-01 00:00:00",
            "2024-01-01T00:00:00",
            "2024-01-01 24:00:00",
            "abcd-01-01 00:00:00",
            "2024-01-01 00:00:0é",
        ] {
            assert_eq!(parse_timestamp_ms(bad), None, "{bad}");
        }
    }

    #[test]
    fn colour_parser() {
        assert_eq!(parse_color("#e7d8b1"), Some(0xe7d8b1));
        assert_eq!(parse_color("e7d8b1"), None);
        assert_eq!(parse_color("#e7d8"), None);
        assert_eq!(parse_color("#gggggg"), None);
    }
}
