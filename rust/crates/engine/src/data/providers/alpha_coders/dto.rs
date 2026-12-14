//! Alpha Coders JSON DTOs and normalisation into the shared model. Parsing is tolerant (serde
//! defaults, R-09): a malformed or unusable item is dropped from a listing, never fails it.

use serde::Deserialize;
use serde_json::Value;

use super::super::wallhaven::parse_timestamp_ms;
use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{
    Catalog, ContentRating, ErrorKind, QuotaStatus, SearchPage, Tag, TagRef, TagSuggestion,
    WallpaperDetail, WallpaperKey, WallpaperSummary,
};

pub const PROVIDER_ID: &str = "alpha-coders";

fn bad(detail: impl Into<String>) -> CoreError {
    CoreError::new(ErrorKind::InvalidResponse, detail)
}

/// `{"success": bool, "error"?: str, "window"?: str}` present on every response.
#[derive(Debug, Deserialize)]
pub struct Envelope {
    #[serde(default)]
    pub success: bool,
    #[serde(default)]
    pub error: Option<String>,
    #[serde(default)]
    pub window: Option<String>,
}

pub fn parse_envelope(body: &[u8]) -> CoreResult<Envelope> {
    serde_json::from_slice(body).map_err(|e| bad(format!("envelope json: {e}")))
}

/// Numeric id that the API may send as a number or a string.
#[derive(Debug, Deserialize)]
#[serde(untagged)]
enum IdValue {
    Num(u64),
    Text(String),
}

impl IdValue {
    fn into_string(self) -> Option<String> {
        let s = match self {
            IdValue::Num(n) => n.to_string(),
            IdValue::Text(t) => t.trim().to_string(),
        };
        (!s.is_empty()).then_some(s)
    }
}

#[derive(Debug, Deserialize)]
struct ItemDto {
    #[serde(default)]
    content_id: Option<IdValue>,
    #[serde(default)]
    content_type: Option<String>,
    #[serde(default)]
    created: Option<String>,
    #[serde(default)]
    favorite_count: Option<u64>,
    #[serde(default)]
    view_count: Option<u64>,
    #[serde(default)]
    file_size: Option<u64>,
    #[serde(default)]
    file_type: Option<String>,
    #[serde(default)]
    width: u32,
    #[serde(default)]
    height: u32,
    #[serde(default)]
    md5_checksum: Option<String>,
    #[serde(default)]
    src: Option<String>,
    #[serde(default)]
    thumb: Option<String>,
    #[serde(default)]
    thumb_350: Option<String>,
    #[serde(default)]
    thumb_800: Option<String>,
    #[serde(default)]
    thumb_1920: Option<String>,
    #[serde(default)]
    url_page: Option<String>,
    #[serde(default)]
    submitted_by: Option<SubmitterDto>,
    #[serde(default)]
    tags: Vec<TagDto>,
}

#[derive(Debug, Deserialize)]
struct SubmitterDto {
    #[serde(default)]
    name: Option<String>,
}

#[derive(Debug, Deserialize)]
struct TagDto {
    #[serde(default)]
    id: Option<IdValue>,
    #[serde(default)]
    name: Option<String>,
}

fn non_empty(s: Option<String>) -> Option<String> {
    s.map(|v| v.trim().to_string()).filter(|v| !v.is_empty())
}

/// Image formats the app shows. The API also serves video items (`mp4`) inside wallpaper
/// listings (seen in the 2026-12-11 captures); those are not wallpapers for this app.
fn mime_of(file_type: &str) -> Option<&'static str> {
    match file_type.to_ascii_lowercase().as_str() {
        "jpg" | "jpeg" => Some("image/jpeg"),
        "png" => Some("image/png"),
        "webp" => Some("image/webp"),
        _ => None,
    }
}

fn md5_of(raw: Option<String>) -> Option<String> {
    let s = raw?.trim().to_ascii_lowercase();
    (s.len() == 32 && s.bytes().all(|b| b.is_ascii_hexdigit())).then_some(s)
}

impl ItemDto {
    /// `None` when the item is not a usable still wallpaper.
    fn into_summary(mut self) -> Option<WallpaperSummary> {
        let tags = self.take_tags();
        if !matches!(
            self.content_type.as_deref(),
            Some("wallpaper" | "mobile_wallpaper")
        ) {
            return None;
        }
        let external_id = self.content_id?.into_string()?;
        if self.width == 0 || self.height == 0 {
            return None;
        }
        // A declared type that is not a still image (video) is dropped; unknown is tolerated.
        let file_type = non_empty(self.file_type);
        let mime = match &file_type {
            Some(t) => Some(mime_of(t)?.to_string()),
            None => None,
        };
        let original = non_empty(self.src)?;
        let thumb_350 = non_empty(self.thumb_350);
        let thumb_800 = non_empty(self.thumb_800);
        let thumb = non_empty(self.thumb).or_else(|| thumb_350.clone())?;
        let preview = non_empty(self.thumb_1920)
            .or(thumb_800)
            .unwrap_or_else(|| thumb.clone());
        Some(WallpaperSummary {
            key: WallpaperKey {
                provider_id: PROVIDER_ID.to_string(),
                external_id,
            },
            width: self.width,
            height: self.height,
            file_size: self.file_size,
            mime,
            category: None,
            rating: ContentRating::Safe,
            thumb_url: thumb,
            preview_url: preview,
            original_url: original,
            page_url: non_empty(self.url_page).unwrap_or_default(),
            source_url: None,
            colors: Vec::new(),
            favorites: self.favorite_count,
            views: self.view_count,
            created_at: self.created.as_deref().and_then(parse_timestamp_ms),
            md5: md5_of(self.md5_checksum),
            attribution: None,
            tones: Vec::new(),
            download_availability: None,
            tags,
        })
    }

    /// Tags of the item (listings and detail carry them), dropping entries without a name.
    fn take_tags(&mut self) -> Vec<TagRef> {
        std::mem::take(&mut self.tags)
            .into_iter()
            .filter_map(|t| {
                Some(TagRef {
                    id: t.id.and_then(IdValue::into_string),
                    name: non_empty(t.name)?,
                })
            })
            .collect()
    }
}

#[derive(Debug, Deserialize)]
struct ListDto {
    #[serde(default)]
    contents: Option<Vec<Value>>,
}

/// Full page size of every Alpha Coders listing.
pub const PAGE_SIZE: usize = 30;

/// Parses a listing. The API reports no total and no last page; its documentation (consulted
/// 2026-12-12) says a list ends when `contents` is empty or has fewer than 30 items. That count is
/// the raw provider count, before this client drops items it cannot show (videos), so a page
/// emptied locally never ends the feed by itself.
pub fn parse_search(body: &[u8], page: u32) -> CoreResult<SearchPage> {
    let dto: ListDto =
        serde_json::from_slice(body).map_err(|e| bad(format!("listing json: {e}")))?;
    let raw = dto
        .contents
        .ok_or_else(|| bad("listing without contents"))?;
    let raw_len = raw.len();
    let mut dropped = 0usize;
    let items: Vec<WallpaperSummary> = raw
        .into_iter()
        .filter_map(|v| {
            let item = serde_json::from_value::<ItemDto>(v)
                .ok()
                .and_then(ItemDto::into_summary);
            if item.is_none() {
                dropped += 1;
            }
            item
        })
        .collect();
    if dropped > 0 {
        tracing::debug!(dropped, "alpha-coders items dropped (not still wallpapers)");
    }
    Ok(SearchPage {
        items,
        page: page.max(1),
        last_page: (raw_len < PAGE_SIZE).then_some(page.max(1)),
        total: None,
        seed: None,
    })
}

#[derive(Debug, Deserialize)]
struct DetailDto {
    content: ItemDto,
}

pub fn parse_detail(body: &[u8]) -> CoreResult<WallpaperDetail> {
    let dto: DetailDto =
        serde_json::from_slice(body).map_err(|e| bad(format!("detail json: {e}")))?;
    let uploader = dto
        .content
        .submitted_by
        .as_ref()
        .and_then(|s| s.name.clone())
        .map(|n| n.trim().to_string())
        .filter(|n| !n.is_empty());
    let summary = dto
        .content
        .into_summary()
        .ok_or_else(|| bad("detail is not a still wallpaper"))?;
    let tags = summary
        .tags
        .iter()
        .filter_map(|t| {
            Some(Tag {
                id: t.id.clone()?,
                name: t.name.clone(),
                category: None,
                rating: ContentRating::Safe,
            })
        })
        .collect();
    Ok(WallpaperDetail {
        summary,
        tags,
        uploader,
    })
}

#[derive(Debug, Deserialize)]
struct TagsDto {
    #[serde(default)]
    tags: Option<Vec<TagCountDto>>,
}

#[derive(Debug, Deserialize)]
struct TagCountDto {
    #[serde(default)]
    id: Option<IdValue>,
    #[serde(default)]
    name: Option<String>,
    #[serde(default)]
    wallpaper_count: Option<u64>,
    #[serde(default)]
    mobile_wallpaper_count: Option<u64>,
}

/// Parses `tags?term=`; tags with no content in `catalog` are dropped.
pub fn parse_tag_suggestions(body: &[u8], catalog: Catalog) -> CoreResult<Vec<TagSuggestion>> {
    let dto: TagsDto = serde_json::from_slice(body).map_err(|e| bad(format!("tags json: {e}")))?;
    let tags = dto.tags.ok_or_else(|| bad("tags response without tags"))?;
    Ok(tags
        .into_iter()
        .filter_map(|t| {
            let count = match catalog {
                Catalog::Mobile => t.mobile_wallpaper_count,
                Catalog::Desktop => t.wallpaper_count,
            };
            if count == Some(0) {
                return None;
            }
            Some(TagSuggestion {
                id: t.id.and_then(IdValue::into_string)?,
                name: non_empty(t.name)?,
                count,
            })
        })
        .collect())
}

#[derive(Debug, Deserialize)]
struct QueryCountDto {
    #[serde(default)]
    day_limit: Option<i64>,
    #[serde(default)]
    day_remaining: Option<i64>,
    #[serde(default)]
    max_page: Option<i64>,
    #[serde(default)]
    minute_limit: Option<i64>,
    #[serde(default)]
    minute_remaining: Option<i64>,
    #[serde(default)]
    tier: Option<String>,
}

fn nat(v: Option<i64>) -> Option<u32> {
    v.map(|n| n.clamp(0, i64::from(u32::MAX)) as u32)
}

/// Parses `query-count` into a quota snapshot.
pub fn parse_query_count(body: &[u8], observed_at: i64) -> CoreResult<QuotaStatus> {
    let dto: QueryCountDto =
        serde_json::from_slice(body).map_err(|e| bad(format!("query-count json: {e}")))?;
    Ok(QuotaStatus {
        provider_id: PROVIDER_ID.to_string(),
        minute_limit: nat(dto.minute_limit),
        minute_remaining: nat(dto.minute_remaining),
        day_limit: nat(dto.day_limit),
        day_remaining: nat(dto.day_remaining),
        max_page: nat(dto.max_page),
        tier: non_empty(dto.tier),
        observed_at,
    })
}
