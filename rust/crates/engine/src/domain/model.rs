//! Plain-data domain types shared by every module and exposed through the bridge (FRB mirrors).
//!
//! Every type here is plain data (no handles, no I/O). Absent values are `Option::None`; a value
//! a provider does not support is described by [`Capabilities`], never invented.

use serde::{Deserialize, Serialize};

/// Stable provider identifier (lowercase kebab, never changes), for example `wallhaven`.
pub type ProviderId = String;

/// Identity of a remote wallpaper: provider plus the provider's own id.
#[derive(Debug, Clone, PartialEq, Eq, Hash, PartialOrd, Ord, Serialize, Deserialize)]
pub struct WallpaperKey {
    pub provider_id: ProviderId,
    pub external_id: String,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum WallpaperCategory {
    General,
    Anime,
    People,
}

/// Content rating. `Restricted` is the provider's adult tier (Wallhaven "nsfw").
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, PartialOrd, Ord, Serialize, Deserialize)]
pub enum ContentRating {
    Safe,
    Sketchy,
    Restricted,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum SortKey {
    DateAdded,
    Relevance,
    Random,
    Views,
    Favorites,
    Toplist,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum SortOrder {
    Descending,
    Ascending,
}

/// Toplist time window. Only meaningful with [`SortKey::Toplist`].
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum TimeRange {
    Day,
    ThreeDays,
    Week,
    Month,
    ThreeMonths,
    SixMonths,
    Year,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum FileType {
    Png,
    Jpeg,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum OrientationFilter {
    Any,
    Portrait,
    Landscape,
    Square,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub struct Resolution {
    pub width: u32,
    pub height: u32,
}

/// Aspect ratio as integer terms, e.g. 16x9 or 9x20.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub struct AspectRatioSpec {
    pub width: u32,
    pub height: u32,
}

/// "Fit my screen" classes, ordered from strictest to loosest.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, PartialOrd, Ord, Serialize, Deserialize)]
pub enum FitClass {
    /// Crop <= 3 %.
    Perfect,
    /// Crop <= 10 %.
    Excellent,
    /// Crop <= 25 %.
    Compatible,
    /// Crop <= 40 %.
    Flexible,
    /// No restriction.
    Any,
}

/// Target screen in physical pixels (portrait or landscape as the device currently is).
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub struct ScreenSpec {
    pub width_px: u32,
    pub height_px: u32,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub struct FitFilter {
    pub screen: ScreenSpec,
    /// Loosest class still accepted.
    pub max_class: FitClass,
    /// When false, images that would need upscaling are discarded.
    pub allow_upscaling: bool,
}

/// Result of the fit-my-screen computation for one image against one screen.
#[derive(Debug, Clone, Copy, PartialEq, Serialize, Deserialize)]
pub struct FitResult {
    pub scale: f64,
    pub crop_fraction: f64,
    pub requires_upscaling: bool,
    pub class: FitClass,
}

/// A provider-independent search request. Fields the active provider does not support (see
/// [`Capabilities`]) must be left empty; the provider rejects unsupported non-empty fields with
/// `CoreError::UnsupportedCapability`.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SearchQuery {
    /// Free text (fuzzy tag/keyword search).
    pub text: String,
    pub required_tags: Vec<String>,
    pub excluded_tags: Vec<String>,
    pub uploader: Option<String>,
    /// Exact tag by provider tag id. Cannot be combined with other text terms.
    pub tag_id: Option<String>,
    /// Wallpapers similar to this provider wallpaper id.
    pub similar_to: Option<String>,
    pub file_type: Option<FileType>,
    /// Empty means the provider default.
    pub categories: Vec<WallpaperCategory>,
    /// Empty means `[Safe]`.
    pub ratings: Vec<ContentRating>,
    pub sort: SortKey,
    pub order: SortOrder,
    pub time_range: Option<TimeRange>,
    /// Random-sort seed; `None` lets the provider/feed choose one.
    pub seed: Option<String>,
    pub min_resolution: Option<Resolution>,
    pub exact_resolutions: Vec<Resolution>,
    pub ratios: Vec<AspectRatioSpec>,
    pub orientation: OrientationFilter,
    /// Provider palette colour `0xRRGGBB`; must be one of `Capabilities::color_palette`.
    pub color: Option<u32>,
    pub fit: Option<FitFilter>,
}

impl Default for SearchQuery {
    fn default() -> Self {
        Self {
            text: String::new(),
            required_tags: Vec::new(),
            excluded_tags: Vec::new(),
            uploader: None,
            tag_id: None,
            similar_to: None,
            file_type: None,
            categories: Vec::new(),
            ratings: Vec::new(),
            sort: SortKey::DateAdded,
            order: SortOrder::Descending,
            time_range: None,
            seed: None,
            min_resolution: None,
            exact_resolutions: Vec::new(),
            ratios: Vec::new(),
            orientation: OrientationFilter::Any,
            color: None,
            fit: None,
        }
    }
}

/// Grid-level metadata of a wallpaper, taken from listing responses (no per-item detail call).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct WallpaperSummary {
    pub key: WallpaperKey,
    pub width: u32,
    pub height: u32,
    pub file_size: Option<u64>,
    /// MIME type of the original, e.g. `image/jpeg`.
    pub mime: Option<String>,
    pub category: Option<WallpaperCategory>,
    pub rating: ContentRating,
    /// Small grid thumbnail URL (opaque, provider CDN).
    pub thumb_url: String,
    /// Larger preview URL used before the original loads.
    pub preview_url: String,
    /// Original file URL.
    pub original_url: String,
    /// Public page of the wallpaper on the provider site.
    pub page_url: String,
    /// Original source declared by the uploader, when present.
    pub source_url: Option<String>,
    /// Provider palette, `0xRRGGBB`.
    pub colors: Vec<u32>,
    pub favorites: Option<u64>,
    pub views: Option<u64>,
    /// Upload time, epoch milliseconds UTC.
    pub created_at: Option<i64>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Tag {
    pub id: String,
    pub name: String,
    pub category: Option<String>,
    pub rating: ContentRating,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct WallpaperDetail {
    pub summary: WallpaperSummary,
    pub tags: Vec<Tag>,
    /// Account that uploaded the file to the provider. Not the artist.
    pub uploader: Option<String>,
}

/// One page as returned by a provider.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SearchPage {
    pub items: Vec<WallpaperSummary>,
    pub page: u32,
    pub last_page: Option<u32>,
    pub total: Option<u64>,
    /// Seed echoed or chosen for random sorting.
    pub seed: Option<String>,
}

// ---------------------------------------------------------------------------------------------
// Provider descriptors and capabilities
// ---------------------------------------------------------------------------------------------

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum AuthMode {
    None,
    OptionalApiKey,
}

/// How a filter is honoured by a provider.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum FilterSupport {
    /// The remote API filters the whole catalogue.
    Native,
    /// Applied by the engine on loaded results only (bounded look-ahead). The UI must say so.
    LocalRefinement,
    Unsupported,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum PaginationKind {
    Page,
    Offset,
    Cursor,
    Single,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct RatingCapability {
    pub rating: ContentRating,
    pub requires_auth: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Capabilities {
    pub text_search: bool,
    pub tag_filters: bool,
    pub uploader_filter: bool,
    pub tag_id_filter: bool,
    pub similar: bool,
    pub file_types: Vec<FileType>,
    pub categories: Vec<WallpaperCategory>,
    pub default_categories: Vec<WallpaperCategory>,
    pub ratings: Vec<RatingCapability>,
    pub sorts: Vec<SortKey>,
    pub default_sort: SortKey,
    pub sort_order: bool,
    /// Time ranges accepted with `SortKey::Toplist`.
    pub time_ranges: Vec<TimeRange>,
    pub default_time_range: Option<TimeRange>,
    pub seeded_random: bool,
    pub min_resolution: bool,
    pub exact_resolutions: bool,
    pub ratios: bool,
    pub orientation: FilterSupport,
    /// Colours accepted by the colour filter, `0xRRGGBB`. Empty when unsupported.
    pub color_palette: Vec<u32>,
    pub fit_screen: FilterSupport,
    pub pagination: PaginationKind,
    pub page_size: u32,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ProviderDescriptor {
    pub id: ProviderId,
    pub display_name: String,
    pub website_url: String,
    pub auth: AuthMode,
    pub capabilities: Capabilities,
}

/// Descriptor plus runtime state for the UI (drawer, settings).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ProviderInfo {
    pub descriptor: ProviderDescriptor,
    pub has_credential: bool,
}

// ---------------------------------------------------------------------------------------------
// Feeds (pagination)
// ---------------------------------------------------------------------------------------------

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct FeedHandle {
    pub feed_id: u64,
    pub generation: u64,
}

/// Progress of local refinement (filters applied on loaded results) for the last request.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct RefinementStatus {
    /// Remote pages fetched to produce this result.
    pub pages_scanned: u32,
    /// Items dropped by local filters in those pages.
    pub items_discarded: u32,
    /// True when the automatic look-ahead budget ran out; the user may continue manually.
    pub budget_exhausted: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct FeedPage {
    pub generation: u64,
    /// New, deduplicated items in display order.
    pub items: Vec<WallpaperSummary>,
    /// Last remote page fetched.
    pub page: u32,
    pub last_page: Option<u32>,
    pub total: Option<u64>,
    pub end_reached: bool,
    pub refinement: Option<RefinementStatus>,
}

// ---------------------------------------------------------------------------------------------
// Library, history, preferences
// ---------------------------------------------------------------------------------------------

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LibraryItem {
    pub summary: WallpaperSummary,
    pub is_favorite: bool,
    /// When it was added to the list being shown (favourites or folder), epoch ms.
    pub added_at: i64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum LibrarySort {
    NewestFirst,
    OldestFirst,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Folder {
    pub id: i64,
    pub name: String,
    pub item_count: u32,
    /// Up to four thumbnail URLs of the most recently added members (real content only).
    pub cover_thumbs: Vec<CoverThumb>,
    pub created_at: i64,
    pub updated_at: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct CoverThumb {
    pub provider_id: ProviderId,
    pub url: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SearchHistoryEntry {
    pub id: i64,
    pub provider_id: ProviderId,
    pub text: String,
    pub used_at: i64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum ThemePreference {
    System,
    Light,
    Dark,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum GridDensity {
    Compact,
    Comfortable,
    Large,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum DuplicatePolicy {
    /// Reuse the existing completed download of the same wallpaper.
    Skip,
    /// Save another copy with a unique file name.
    KeepBoth,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Preferences {
    pub theme: ThemePreference,
    /// BCP 47 tag, `None` follows the system.
    pub locale: Option<String>,
    pub density: GridDensity,
    pub search_history_enabled: bool,
    pub duplicate_policy: DuplicatePolicy,
}

impl Default for Preferences {
    fn default() -> Self {
        Self {
            theme: ThemePreference::System,
            locale: None,
            density: GridDensity::Comfortable,
            search_history_enabled: true,
            duplicate_policy: DuplicatePolicy::Skip,
        }
    }
}

/// Non-secret per-provider settings.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ProviderSettings {
    pub provider_id: ProviderId,
    /// Ratings enabled by the user. Always contains `Safe`.
    pub enabled_ratings: Vec<ContentRating>,
}

// ---------------------------------------------------------------------------------------------
// Downloads
// ---------------------------------------------------------------------------------------------

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum DownloadState {
    Queued,
    Running,
    /// Bytes on disk, waiting for the Android storage adapter to publish the file.
    AwaitingCommit,
    Completed,
    Failed,
    Cancelled,
    /// Completed earlier but the published file no longer exists.
    Missing,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct DownloadRecord {
    pub id: i64,
    pub summary: WallpaperSummary,
    pub state: DownloadState,
    pub bytes_done: u64,
    pub bytes_total: Option<u64>,
    pub display_name: String,
    pub mime: Option<String>,
    /// `content://` URI of the published file (Android), when completed.
    pub content_uri: Option<String>,
    pub sha256: Option<String>,
    pub error: Option<ErrorKind>,
    pub created_at: i64,
    pub updated_at: i64,
}

/// File ready to be published by the platform storage adapter.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct CommitRequest {
    pub download_id: i64,
    /// Absolute path of the verified temporary file (app cache dir).
    pub temp_path: String,
    pub display_name: String,
    pub mime: String,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum DownloadEventKind {
    /// `bytes_done`/`bytes_total` changed.
    Progress,
    /// `record` holds the new state.
    Changed,
    /// `commit` holds the verified file the platform adapter must publish.
    ReadyToCommit,
}

/// Download event (plain struct so the bridge needs no code generation beyond FRB).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct DownloadEvent {
    pub kind: DownloadEventKind,
    pub download_id: i64,
    pub bytes_done: u64,
    pub bytes_total: Option<u64>,
    pub record: Option<DownloadRecord>,
    pub commit: Option<CommitRequest>,
}

// ---------------------------------------------------------------------------------------------
// Colours, cache, core info
// ---------------------------------------------------------------------------------------------

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum ColorMatchQuality {
    Exact,
    Close,
    Approximate,
    Distant,
}

#[derive(Debug, Clone, Copy, PartialEq, Serialize, Deserialize)]
pub struct ColorMatch {
    pub requested: u32,
    pub matched: u32,
    /// Euclidean distance in OKLab.
    pub distance: f64,
    pub quality: ColorMatchQuality,
}

/// Image variant fetched through the disk cache.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum ImageKind {
    Thumbnail,
    Preview,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct CacheStats {
    pub image_bytes: u64,
    pub image_files: u64,
    pub limit_bytes: u64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct CoreInfo {
    pub schema_version: u32,
    /// Downloads found `Running` from a previous process and marked interrupted.
    pub interrupted_downloads: u32,
}

/// Stable error kinds. The UI maps them to localised messages; no internal text crosses.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum ErrorKind {
    Offline,
    Timeout,
    ConnectionFailure,
    RateLimited,
    InvalidApiKey,
    AuthenticationRequired,
    ContentRestricted,
    NotFound,
    UnsupportedCapability,
    InvalidResponse,
    InvalidQuery,
    /// User input rejected (empty or too long name, malformed value).
    InvalidInput,
    /// A unique item with the same identity already exists (e.g. folder name).
    AlreadyExists,
    DatabaseFailure,
    StorageFailure,
    InsufficientSpace,
    DownloadInterrupted,
    IntegrityFailure,
    Cancelled,
    Unexpected,
}

impl ErrorKind {
    /// Whether retrying the same operation later can succeed.
    pub fn is_retryable(self) -> bool {
        matches!(
            self,
            ErrorKind::Offline
                | ErrorKind::Timeout
                | ErrorKind::ConnectionFailure
                | ErrorKind::RateLimited
                | ErrorKind::DownloadInterrupted
                | ErrorKind::InvalidResponse
                | ErrorKind::Unexpected
        )
    }
}
