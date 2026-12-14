//! DeviantArt JSON (API v1, minor version 20240701) and its normalisation into domain types.
//! Field names follow the official OpenAPI schemas (docs/providers/deviantart.md). Unknown fields
//! are ignored; nothing here leaves the module except domain types.

use serde::Deserialize;
use url::Url;

use crate::domain::error::{CoreError, CoreResult};
use crate::domain::model::{
    Attribution, ContentRating, DownloadAvailability, ErrorKind, LicenseInfo, LicenseKind,
    SearchPage, Tag, TagSuggestion, WallpaperDetail, WallpaperKey, WallpaperSummary,
};

pub const PROVIDER_ID: &str = "deviantart";
/// Hosts that serve DeviantArt images (CDN). Tokens are never sent to them.
const IMAGE_HOST_SUFFIXES: &[&str] = &[".wixmp.com", ".deviantart.net"];
const MAX_DESCRIPTION_CHARS: usize = 2000;
/// File types saved as wallpapers (`/deviation/download` file name extension).
const SAVEABLE_EXTENSIONS: &[&str] = &["jpg", "jpeg", "png", "webp"];

#[derive(Debug, Clone, Default, Deserialize)]
pub struct Image {
    pub src: Option<String>,
    #[serde(default)]
    pub width: u32,
    #[serde(default)]
    pub height: u32,
}

#[derive(Debug, Clone, Default, Deserialize)]
pub struct Stats {
    pub favourites: Option<u64>,
}

#[derive(Debug, Clone, Default, Deserialize)]
pub struct PremiumFolder {
    pub has_access: Option<bool>,
}

#[derive(Debug, Clone, Default, Deserialize)]
pub struct Deviation {
    pub deviationid: String,
    pub url: Option<String>,
    pub title: Option<String>,
    #[serde(default)]
    pub is_deleted: bool,
    #[serde(default)]
    pub is_blocked: bool,
    /// The deviant who posted it. The schema wraps a user object; older payloads inline it.
    pub author: Option<serde_json::Value>,
    pub stats: Option<Stats>,
    /// Epoch seconds as a string.
    pub published_time: Option<String>,
    pub preview: Option<Image>,
    pub content: Option<Image>,
    #[serde(default)]
    pub thumbs: Vec<Image>,
    #[serde(default)]
    pub videos: Vec<serde_json::Value>,
    pub flash: Option<serde_json::Value>,
    pub text_content: Option<serde_json::Value>,
    pub premium_folder_data: Option<PremiumFolder>,
    pub tier_access: Option<String>,
    #[serde(default)]
    pub is_mature: bool,
    #[serde(default)]
    pub is_downloadable: bool,
    pub download_filesize: Option<u64>,
}

#[derive(Debug, Deserialize)]
pub struct BrowseResponse {
    #[serde(default)]
    pub has_more: bool,
    pub next_offset: Option<u32>,
    #[serde(default)]
    pub results: Vec<Deviation>,
}

#[derive(Debug, Deserialize)]
struct TagSearchResponse {
    #[serde(default)]
    results: Vec<TagName>,
}

#[derive(Debug, Deserialize)]
struct TagName {
    tag_name: String,
}

#[derive(Debug, Deserialize)]
struct MetadataResponse {
    #[serde(default)]
    metadata: Vec<Metadata>,
}

#[derive(Debug, Deserialize)]
struct Metadata {
    deviationid: String,
    description: Option<String>,
    license: Option<String>,
    #[serde(default)]
    tags: Vec<TagName>,
}

/// `GET /deviation/download/{id}`.
#[derive(Debug, Clone, Deserialize)]
pub struct DownloadResponse {
    pub src: String,
    pub filename: Option<String>,
    pub filesize: Option<u64>,
}

#[derive(Debug, Deserialize)]
pub struct ApiError {
    pub error: Option<String>,
    pub error_code: Option<i64>,
}

#[derive(Debug, Deserialize)]
struct WhoAmI {
    username: Option<String>,
}

fn invalid(detail: &str) -> CoreError {
    CoreError::new(ErrorKind::InvalidResponse, detail)
}

/// Deviation ids are UUIDs: hex digits and dashes.
pub fn is_valid_id(id: &str) -> bool {
    (1..=64).contains(&id.len()) && id.bytes().all(|b| b.is_ascii_hexdigit() || b == b'-')
}

/// True for an https URL on a DeviantArt image CDN host (no explicit port).
pub fn is_image_host_url(url: &str) -> bool {
    Url::parse(url).is_ok_and(|u| {
        u.scheme() == "https"
            && u.port().is_none()
            && u.host_str().is_some_and(|h| {
                let h = h.to_ascii_lowercase();
                IMAGE_HOST_SUFFIXES.iter().any(|s| h.ends_with(s))
            })
    })
}

fn https(url: Option<&str>) -> Option<String> {
    url.filter(|u| Url::parse(u).is_ok_and(|p| p.scheme() == "https"))
        .map(str::to_string)
}

fn username(author: Option<&serde_json::Value>) -> Option<String> {
    let a = author?;
    let name = a
        .get("username")
        .or_else(|| a.get("user").and_then(|u| u.get("username")))?
        .as_str()?
        .trim();
    (!name.is_empty() && name.len() <= 64).then(|| name.to_string())
}

/// Why this item may or may not be saved (only `Available` offers the save action).
pub fn availability(d: &Deviation) -> DownloadAvailability {
    let content_src = d.content.as_ref().and_then(|c| c.src.as_deref());
    if d.is_mature {
        DownloadAvailability::Restricted
    } else if d
        .premium_folder_data
        .as_ref()
        .is_some_and(|p| p.has_access != Some(true))
        || d.tier_access
            .as_deref()
            .is_some_and(|t| t.starts_with("locked"))
    {
        DownloadAvailability::Premium
    } else if content_src.is_none()
        || !d.videos.is_empty()
        || d.flash.is_some()
        || d.text_content.is_some()
    {
        DownloadAvailability::UnsupportedFile
    } else if !content_src.is_some_and(is_image_host_url) {
        DownloadAvailability::ExternalSource
    } else if !d.is_downloadable {
        DownloadAvailability::DisabledByArtist
    } else {
        DownloadAvailability::Available
    }
}

/// Grid item, or `None` for entries that cannot be shown (deleted, blocked, no image).
pub fn summary(d: &Deviation) -> Option<WallpaperSummary> {
    if d.is_deleted || d.is_blocked || !is_valid_id(&d.deviationid) {
        return None;
    }
    let content = d.content.as_ref().filter(|c| c.src.is_some());
    let preview = d.preview.as_ref().filter(|p| p.src.is_some());
    let thumb = d
        .thumbs
        .iter()
        .filter(|t| t.src.is_some())
        .max_by_key(|t| t.width)
        .or(preview)
        .or(content)?;
    let thumb_url = thumb.src.clone()?;
    let preview_url = preview.or(content).and_then(|p| p.src.clone())?;
    // Largest display rendition, for the viewer only. Saving never uses it: originals come only
    // from `/deviation/download` (see `DownloadAvailability`).
    let display_url = content
        .and_then(|c| c.src.clone())
        .unwrap_or(preview_url.clone());
    let (width, height) = content
        .or(preview)
        .map(|i| (i.width, i.height))
        .unwrap_or((0, 0));
    let author = username(d.author.as_ref());
    let page_url = https(d.url.as_deref())
        .unwrap_or_else(|| format!("https://www.deviantart.com/deviation/{}", d.deviationid));
    let availability = availability(d);
    Some(WallpaperSummary {
        key: WallpaperKey {
            provider_id: PROVIDER_ID.to_string(),
            external_id: d.deviationid.to_ascii_lowercase(),
        },
        width,
        height,
        file_size: (availability == DownloadAvailability::Available)
            .then_some(d.download_filesize)
            .flatten(),
        mime: None,
        category: None,
        rating: if d.is_mature {
            ContentRating::Restricted
        } else {
            ContentRating::Safe
        },
        thumb_url,
        preview_url,
        original_url: display_url,
        page_url,
        source_url: None,
        colors: Vec::new(),
        favorites: d.stats.as_ref().and_then(|s| s.favourites),
        views: None,
        created_at: d
            .published_time
            .as_deref()
            .and_then(|t| t.trim().parse::<i64>().ok())
            .map(|s| s.saturating_mul(1000)),
        md5: None,
        attribution: Some(Attribution {
            title: d
                .title
                .as_deref()
                .map(str::trim)
                .filter(|t| !t.is_empty())
                .map(str::to_string),
            description: None,
            // DeviantArt names one deviant per post; the payload has no separate artist field.
            author: author.clone(),
            credit: None,
            license: LicenseInfo {
                kind: LicenseKind::Unknown,
                name: String::new(),
                url: None,
            },
            modifications: None,
            credit_url: author.map(|a| format!("https://www.deviantart.com/{a}")),
        }),
        tones: Vec::new(),
        download_availability: Some(availability),
        tags: Vec::new(),
    })
}

/// One `browse/tags` page. Mature items are dropped (mature content is off). `last_page` is set
/// when the API reports no more results.
pub fn parse_browse(body: &[u8], page: u32) -> CoreResult<SearchPage> {
    let r: BrowseResponse = serde_json::from_slice(body).map_err(|_| invalid("browse response"))?;
    let items = r
        .results
        .iter()
        .filter(|d| !d.is_mature)
        .filter_map(summary)
        .collect();
    // The next offset must stay inside the API's offset window for more pages to exist.
    let more = r.has_more && r.next_offset.is_none_or(|n| n <= super::query::MAX_OFFSET);
    Ok(SearchPage {
        items,
        page,
        last_page: (!more).then_some(page),
        total: None,
        seed: None,
    })
}

pub fn parse_deviation(body: &[u8]) -> CoreResult<Deviation> {
    serde_json::from_slice(body).map_err(|_| invalid("deviation"))
}

/// Detail from `/deviation/{id}` plus, when available, `/deviation/metadata` (tags, plain-text
/// description, licence).
pub fn detail(d: &Deviation, metadata_body: Option<&[u8]>) -> CoreResult<WallpaperDetail> {
    let mut summary = summary(d).ok_or_else(|| CoreError::new(ErrorKind::NotFound, "deviation"))?;
    let uploader = summary.attribution.as_ref().and_then(|a| a.author.clone());
    let mut tags = Vec::new();
    if let Some(body) = metadata_body {
        let r: MetadataResponse =
            serde_json::from_slice(body).map_err(|_| invalid("metadata response"))?;
        if let Some(m) = r
            .metadata
            .into_iter()
            .find(|m| m.deviationid.eq_ignore_ascii_case(&d.deviationid))
        {
            tags = m
                .tags
                .into_iter()
                .filter(|t| !t.tag_name.trim().is_empty())
                .map(|t| Tag {
                    id: t.tag_name.clone(),
                    name: t.tag_name,
                    category: None,
                    rating: ContentRating::Safe,
                })
                .collect();
            if let Some(a) = summary.attribution.as_mut() {
                a.description = m
                    .description
                    .as_deref()
                    .map(plain_text)
                    .filter(|t| !t.is_empty());
                if let Some(l) = m
                    .license
                    .as_deref()
                    .map(str::trim)
                    .filter(|l| !l.is_empty())
                {
                    a.license = license(l);
                }
            }
        }
    }
    Ok(WallpaperDetail {
        summary,
        tags,
        uploader,
    })
}

/// Maps the licence text DeviantArt shows. Only the plain CC BY and CC BY-SA families have a
/// domain kind; every other text (NC, ND, "No License") is kept verbatim as `Unknown`.
fn license(text: &str) -> LicenseInfo {
    let t = text.to_ascii_lowercase();
    let cc = t.contains("creative commons") && t.contains("attribution");
    let restricted = t.contains("noncommercial")
        || t.contains("non-commercial")
        || t.contains("noderiv")
        || t.contains("no deriv");
    let kind = if cc && !restricted && t.contains("share") {
        LicenseKind::CcBySa
    } else if cc && !restricted {
        LicenseKind::CcBy
    } else {
        LicenseKind::Unknown
    };
    LicenseInfo {
        kind,
        name: text.chars().take(120).collect(),
        url: None,
    }
}

/// HTML description to bounded plain text (tags dropped, common entities decoded).
fn plain_text(html: &str) -> String {
    let mut out = String::new();
    let mut in_tag = false;
    for c in html.chars() {
        match c {
            '<' => {
                in_tag = true;
                out.push(' ');
            }
            '>' => in_tag = false,
            _ if !in_tag => out.push(c),
            _ => {}
        }
    }
    let decoded = out
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&amp;", "&");
    decoded
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
        .chars()
        .take(MAX_DESCRIPTION_CHARS)
        .collect()
}

pub fn parse_tag_search(body: &[u8]) -> CoreResult<Vec<String>> {
    let r: TagSearchResponse =
        serde_json::from_slice(body).map_err(|_| invalid("tag search response"))?;
    Ok(r.results.into_iter().map(|t| t.tag_name).collect())
}

pub fn suggestion(name: &str) -> TagSuggestion {
    TagSuggestion {
        id: name.to_string(),
        name: name.to_string(),
        count: None,
    }
}

pub fn parse_whoami(body: &[u8]) -> CoreResult<Option<String>> {
    let r: WhoAmI = serde_json::from_slice(body).map_err(|_| invalid("whoami response"))?;
    Ok(r.username
        .map(|u| u.trim().to_string())
        .filter(|u| !u.is_empty() && u.len() <= 64))
}

/// Download answer with a saveable file type. The caller checks the host of `src`.
pub fn parse_download(body: &[u8]) -> Result<DownloadResponse, DownloadAvailability> {
    let r: DownloadResponse =
        serde_json::from_slice(body).map_err(|_| DownloadAvailability::UnsupportedFile)?;
    let name = r
        .filename
        .clone()
        .or_else(|| {
            Url::parse(&r.src)
                .ok()?
                .path_segments()?
                .next_back()
                .map(str::to_string)
        })
        .unwrap_or_default();
    let ext = name
        .rsplit_once('.')
        .map(|(_, e)| e.to_ascii_lowercase())
        .unwrap_or_default();
    if !SAVEABLE_EXTENSIONS.contains(&ext.as_str()) {
        return Err(DownloadAvailability::UnsupportedFile);
    }
    Ok(r)
}

pub fn parse_error(body: &[u8]) -> Option<ApiError> {
    serde_json::from_slice(body).ok()
}
