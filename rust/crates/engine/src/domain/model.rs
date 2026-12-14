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
    /// Best rated first (Alpha Coders `highest_rated`).
    HighestRated,
    /// Most downloaded first. Declared by no active provider since v0.5.0 (ArtPexels retired);
    /// kept so stored searches and sessions keep deserialising.
    Downloads,
    /// Oldest first as its own sort. Declared by no active provider since v0.5.0 (NexWall
    /// retired); kept so stored searches and sessions keep deserialising.
    Oldest,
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

/// Provider catalogue split by target device. Alpha Coders `mobile_wallpaper` / `wallpaper`.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum Catalog {
    Mobile,
    Desktop,
}

/// Orientation applied to Explore and Search when the user has not chosen one (Settings).
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum DefaultOrientation {
    Portrait,
    Landscape,
    Square,
    Any,
    /// "Fit my screen" (local refinement against the device screen).
    FitScreen,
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
    /// With `allow_upscaling`, the largest accepted upscale above 1:1, in percent (50 accepts a
    /// scale up to 1.5×). `None` accepts any upscale. Ignored when `allow_upscaling` is false.
    #[serde(default)]
    pub max_upscale_percent: Option<u16>,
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
    /// Colour `0xRRGGBB`. With `Capabilities::color_filter == Native` it must be one of
    /// `Capabilities::color_palette`; with `LocalRefinement` any colour is accepted.
    pub color: Option<u32>,
    pub fit: Option<FitFilter>,
    /// Catalogue to browse; `None` means `Capabilities::default_catalog`.
    #[serde(default)]
    pub catalog: Option<Catalog>,
    /// Several colours searched together (2 to [`MAX_PALETTE_COLORS`], `0xRRGGBB`). When
    /// non-empty, `color` must be `None`. Honoured as `Capabilities::palette_search` says.
    #[serde(default)]
    pub palette: Vec<u32>,
    /// How `palette` is matched.
    #[serde(default)]
    pub palette_match: PaletteMatch,
}

/// Most colours in a palette search or a saved palette.
pub const MAX_PALETTE_COLORS: usize = 5;

/// How a multi-colour search ranks wallpapers.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Default, Serialize, Deserialize)]
pub enum PaletteMatch {
    /// Close to at least one of the colours ("any colour").
    #[default]
    Any,
    /// Close to every colour of the palette ("full palette").
    All,
}

/// Visual class derived from the pixels of a wallpaper (heuristic; never provider data). Only
/// saved items of the retired NASA SVS catalogue carry them (precomputed at catalogue build time);
/// kept so their library snapshots keep showing them. Definitions:
/// docs/architecture/color-engine.md.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, PartialOrd, Ord, Serialize, Deserialize)]
pub enum ToneClass {
    Amoled,
    Dark,
    Light,
    Vibrant,
    Pastel,
    Monochrome,
    Warm,
    Cool,
    HighContrast,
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
            catalog: None,
            palette: Vec::new(),
            palette_match: PaletteMatch::Any,
        }
    }
}

/// Grid-level metadata of a wallpaper, taken from listing responses (no per-item detail call).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct WallpaperSummary {
    pub key: WallpaperKey,
    /// Pixel size of the original. `0` x `0` when the provider did not publish it (saved items of
    /// the retired Wallpapers.com): unknown, never guessed; resolution and fit are then not shown.
    pub width: u32,
    pub height: u32,
    pub file_size: Option<u64>,
    /// MIME type of the original, e.g. `image/jpeg`.
    pub mime: Option<String>,
    pub category: Option<WallpaperCategory>,
    pub rating: ContentRating,
    /// Grid thumbnail URL (opaque, provider CDN). Preserves the image aspect ratio (ADR-0025).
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
    /// MD5 of the original file as declared by the provider (lowercase hex), when known.
    #[serde(default)]
    pub md5: Option<String>,
    /// Title, author, credit and licence of the work, for providers that published them per item
    /// (retired curated catalogues and providers). Kept in library snapshots and download records.
    #[serde(default)]
    pub attribution: Option<Attribution>,
    /// Visual classes of the image, when known (saved items of the retired NASA SVS catalogue).
    #[serde(default)]
    pub tones: Vec<ToneClass>,
    /// Whether this item's original may be saved, for providers whose `Capabilities::download`
    /// is `PerItem`. `None` elsewhere, and for snapshots that did not keep it: then nothing is
    /// decided locally and the provider's download endpoint decides before any transfer (the
    /// preview is never used as the original).
    #[serde(default)]
    pub download_availability: Option<DownloadAvailability>,
    /// Tags published with the listing item, when the provider includes them (Alpha Coders).
    /// Empty when the listing carries none (Wallhaven) and in library snapshots (not stored).
    /// Used to honour hidden tags locally without a detail request per item.
    #[serde(default)]
    pub tags: Vec<TagRef>,
}

/// A tag as published with a listing item: its provider id when known, and its name.
#[derive(Debug, Clone, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub struct TagRef {
    pub id: Option<String>,
    pub name: String,
}

/// Per-item download state of a `PerItem` provider. Only `Available` offers a save action; the
/// others explain why the source page is offered instead. The preview is never saved in place of
/// an original.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum DownloadAvailability {
    /// The artist allows downloads and the file can be fetched through the provider.
    Available,
    /// The artist did not enable downloads for this item.
    DisabledByArtist,
    /// Behind a paywall or subscription tier.
    Premium,
    /// The original is hosted outside the provider; it is never fetched.
    ExternalSource,
    /// Not a still image the app can save (text, video, archive, animation...).
    UnsupportedFile,
    /// Mature or otherwise restricted content.
    Restricted,
}

/// Licence family, derived from the licence string the source declares. `Unknown` is shown as
/// "licence unknown", never assumed free.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum LicenseKind {
    PublicDomain,
    CcBy,
    CcBySa,
    Gfdl,
    FreeArt,
    Unknown,
    /// Governed by the provider's own terms (e.g. "NexWall Commercial Developer License" of saved
    /// items of the retired NexWall); grants no reuse right to the user beyond viewing in the
    /// app. `LicenseInfo::name` keeps the text.
    ProviderTerms,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct LicenseInfo {
    pub kind: LicenseKind,
    /// Licence exactly as the source declares it (e.g. `CC BY-SA 3.0`); empty when undeclared.
    pub name: String,
    /// Licence text or deed, when known.
    pub url: Option<String>,
}

/// Per-item provenance. Absent values stay `None`: nothing is invented.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct Attribution {
    pub title: Option<String>,
    pub description: Option<String>,
    /// Author or artist named by the source.
    pub author: Option<String>,
    /// Full credit line as published (may name several people and institutions).
    pub credit: Option<String>,
    pub license: LicenseInfo,
    /// Changes made by the catalogue publisher, e.g. "Resized to 2048 px high by NASA SVS".
    pub modifications: Option<String>,
    /// Link the source requires next to the credit (saved items of the retired Wallpapers.com,
    /// `credit_url`), when distinct from the wallpaper page (`WallpaperSummary::page_url`).
    #[serde(default)]
    pub credit_url: Option<String>,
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
    /// Every request needs the user's personal key; without it the provider is not browsable.
    RequiredApiKey,
    /// Every request needs the user's own account, connected through OAuth 2.1 (Authorization
    /// Code + PKCE S256, public client). See ADR-0027.
    OAuthAccount,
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
    /// How the colour filter is honoured (`Native`: `color_palette` only).
    #[serde(default = "unsupported")]
    pub color_filter: FilterSupport,
    /// Catalogues the provider offers. Empty: no catalogue choice.
    #[serde(default)]
    pub catalogs: Vec<Catalog>,
    #[serde(default)]
    pub default_catalog: Option<Catalog>,
    /// `SortKey::Random` returns one unpaged batch (reshuffle instead of "load more").
    #[serde(default)]
    pub random_single_batch: bool,
    /// Tag autocomplete is available (`tag_suggestions`).
    #[serde(default)]
    pub tag_suggestions: bool,
    /// Deepest page the provider serves for the current plan; a cap, not the catalogue end.
    #[serde(default)]
    pub max_page: Option<u32>,
    /// How a multi-colour search (`SearchQuery::palette`) is honoured.
    #[serde(default = "unsupported")]
    pub palette_search: FilterSupport,
    /// Whether the provider's terms authorise saving originals permanently on the device.
    #[serde(default)]
    pub download: DownloadAuthorization,
    /// How hidden tags are honoured: `Native` (the provider excludes them in its own search),
    /// `LocalRefinement` (dropped from loaded results using the tags each listing item carries)
    /// or `Unsupported`.
    #[serde(default = "unsupported")]
    pub tag_exclusion: FilterSupport,
}

fn unsupported() -> FilterSupport {
    FilterSupport::Unsupported
}

/// What the provider's terms allow for the original file (docs/providers/license-audit.md).
/// Anything but `Authorized` hides the download action; the engine refuses the download with
/// `ErrorKind::DownloadNotAuthorized` and the app offers the source page instead.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum DownloadAuthorization {
    /// The terms allow saving the file for personal use.
    Authorized,
    /// Not established yet: the terms are unclear or limit downloads to the provider's own site;
    /// waiting on the provider's written permission. The default (fail closed): a descriptor that
    /// does not state its authorisation never offers downloads.
    #[default]
    PendingPermission,
    /// The terms grant a display right only.
    DisplayOnly,
    /// Decided per item by the artist and the provider: only items whose
    /// `WallpaperSummary::download_availability` is `Available` may be saved.
    PerItem,
}

/// Request budget declared by the provider (the engine also adapts to response headers).
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct QuotaPolicy {
    pub per_minute: u32,
    pub per_day: Option<u32>,
}

/// Last known request budget of a provider, from response headers or an explicit check.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct QuotaStatus {
    pub provider_id: ProviderId,
    pub minute_limit: Option<u32>,
    pub minute_remaining: Option<u32>,
    pub day_limit: Option<u32>,
    pub day_remaining: Option<u32>,
    pub max_page: Option<u32>,
    /// Plan name reported by the provider, e.g. `personal`.
    pub tier: Option<String>,
    /// When this was observed, epoch ms.
    pub observed_at: i64,
}

/// Tag autocomplete entry.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct TagSuggestion {
    pub id: String,
    pub name: String,
    /// Items in the catalogue relevant to the query, when the provider reports it.
    pub count: Option<u64>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ProviderDescriptor {
    pub id: ProviderId,
    pub display_name: String,
    pub website_url: String,
    pub auth: AuthMode,
    pub capabilities: Capabilities,
    #[serde(default)]
    pub quota: Option<QuotaPolicy>,
    /// Page where the user creates a personal key (for `RequiredApiKey`/`OptionalApiKey`).
    #[serde(default)]
    pub key_help_url: Option<String>,
    /// Attribution or licence note shown with the provider's content.
    #[serde(default)]
    pub content_notice: Option<String>,
}

/// Registration of the app with an OAuth provider (`project.toml`, through the app at init).
///
/// Two separate capabilities (ADR-0027, amended in session 10):
/// - content ([`is_enabled`](Self::is_enabled)): the provider is offered for browsing, search
///   and downloads. Needs the client id AND the licence gate.
/// - account ([`account_enabled`](Self::account_enabled)): only the account sign-in exists
///   (connect, status, disconnect). Content gate open, or `account_testing`, which the app sets
///   only in non-release builds so the OAuth flow can be verified without offering content.
#[derive(Debug, Clone, PartialEq, Eq, Default, Serialize, Deserialize)]
pub struct OAuthClientConfig {
    /// Public client id of the owner-registered application. Empty: not registered.
    pub client_id: String,
    /// Exact redirect URI whitelisted for the application.
    pub redirect_uri: String,
    /// Explicit owner switch set only once the provider's terms are confirmed for this use.
    pub licence_gate_open: bool,
    /// Account sign-in only, for private verification of OAuth. Never true in a release build.
    #[serde(default)]
    pub account_testing: bool,
}

impl OAuthClientConfig {
    /// Content capability: both a client id and the licence gate are required.
    pub fn is_enabled(&self) -> bool {
        !self.client_id.trim().is_empty() && self.licence_gate_open
    }

    /// Account capability: a client id and either the licence gate or account testing.
    pub fn account_enabled(&self) -> bool {
        !self.client_id.trim().is_empty() && (self.licence_gate_open || self.account_testing)
    }
}

/// A browser authorization in progress, handed to the app's Keystore-backed storage so it
/// survives process death while the browser is in front (ADR-0027). Single use, expires with
/// the flow. Never logged, never in SQLite; `Debug` is redacted.
#[derive(Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct OAuthPendingFlow {
    pub state: String,
    pub code_verifier: String,
    /// Epoch ms after which the flow is refused.
    pub expires_at_ms: i64,
}

impl std::fmt::Debug for OAuthPendingFlow {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.debug_struct("OAuthPendingFlow")
            .field("state", &"[redacted]")
            .field("code_verifier", &"[redacted]")
            .field("expires_at_ms", &self.expires_at_ms)
            .finish()
    }
}

/// A provider with an account sign-in (`list_account_providers`). `content_enabled` is false
/// while only the account exists (licence gate closed, account testing on): such a provider is
/// absent from `list_providers` and offers no browsing, search or downloads.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct AccountProviderInfo {
    pub descriptor: ProviderDescriptor,
    pub content_enabled: bool,
}

/// Engine event: the stored grant of an account provider changed (refresh, revocation by the
/// provider, connect, disconnect). The app re-stores the grant at once (`oauth_tokens`).
/// Serialised on the event queue as `{"account_changed": {...}}`.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct AccountChanged {
    pub provider_id: ProviderId,
    pub token_revision: u64,
}

/// Account connection state of an `OAuthAccount` provider.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum OAuthState {
    Disconnected,
    /// The browser was opened; waiting for the redirect (expires after a few minutes).
    Pending,
    Connected,
    /// The stored grant stopped working (revoked or expired refresh token): connect again.
    ReconnectRequired,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct OAuthStatus {
    pub provider_id: ProviderId,
    pub state: OAuthState,
    /// Account name, when the provider reported it.
    pub username: Option<String>,
    /// Bumped whenever the token pair changes; the app persists [`OAuthTokens`] when it differs
    /// from the revision it last stored.
    pub token_revision: u64,
}

/// Start of an authorization: the URL to open in a Custom Tab.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct OAuthStart {
    pub authorize_url: String,
    /// When the pending flow expires, epoch ms.
    pub expires_at_ms: i64,
}

/// Token pair handed to the app for Keystore-backed storage (ADR-0027) and back at start-up.
/// Never logged, never in SQLite; `Debug` is redacted.
#[derive(Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct OAuthTokens {
    pub access_token: String,
    pub refresh_token: Option<String>,
    /// Access-token expiry, epoch ms.
    pub expires_at_ms: i64,
    pub scope: String,
    pub username: Option<String>,
}

impl std::fmt::Debug for OAuthTokens {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.debug_struct("OAuthTokens")
            .field("access_token", &"[redacted]")
            .field(
                "refresh_token",
                &self.refresh_token.as_ref().map(|_| "[redacted]"),
            )
            .field("expires_at_ms", &self.expires_at_ms)
            .field("scope", &self.scope)
            .finish()
    }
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
    /// The provider's page cap stopped the feed; more items exist beyond it.
    #[serde(default)]
    pub page_cap_reached: bool,
    /// How the user's hidden tags were applied to this feed; `None` when none apply.
    #[serde(default)]
    pub exclusions: Option<ExclusionStatus>,
}

/// Hidden tags in effect for a feed (ADR-0029, docs/product/hidden-tags.md).
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ExclusionStatus {
    /// Hidden tags that apply to this provider (enabled, global or scoped to it).
    pub active: u32,
    /// How they are applied to this feed.
    pub mode: ExclusionMode,
    /// Hidden tags left out because this search asks for them explicitly (normalised names).
    pub lifted: Vec<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum ExclusionMode {
    /// The provider's search excludes them over its whole catalogue.
    Native,
    /// Dropped from loaded results using the tags each item carries; items without tags pass.
    LocalRefinement,
    /// Only some could be sent to the provider (its query length limit); the rest are not applied.
    Partial,
    /// Not applied: the provider cannot combine them with this search (e.g. an exact tag search
    /// on Wallhaven) and its listings carry no tags.
    NotApplicable,
}

/// A tag the user does not want in remote results (local preference, never synced).
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct HiddenTag {
    pub id: i64,
    /// Name as the user typed or picked it (inner whitespace collapsed).
    pub name: String,
    /// Lower-cased, whitespace-collapsed `name`; unique per scope.
    pub normalized: String,
    /// `None`: every provider. Otherwise only this provider.
    pub provider_id: Option<ProviderId>,
    /// The provider's tag id, when the tag was hidden from a wallpaper's tags.
    pub tag_id: Option<String>,
    pub enabled: bool,
    pub created_at: i64,
}

/// What the user enters to create or edit a hidden tag.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct HiddenTagDraft {
    pub name: String,
    pub provider_id: Option<ProviderId>,
    #[serde(default)]
    pub tag_id: Option<String>,
    #[serde(default = "enabled_true")]
    pub enabled: bool,
}

fn enabled_true() -> bool {
    true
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
    /// Material You (device colours) opt-in. Android 12+ only; the UI hides it elsewhere.
    #[serde(default)]
    pub dynamic_color: bool,
    /// Pure black main background while the effective theme is dark (AMOLED). Independent of
    /// [`Self::dynamic_color`]; no effect in light theme.
    #[serde(default)]
    pub amoled: bool,
    /// Orientation used by Explore and Search until the user changes it.
    #[serde(default = "default_orientation")]
    pub default_orientation: DefaultOrientation,
    /// The first-download explanation was shown and accepted.
    #[serde(default)]
    pub download_explained: bool,
    /// Provider explored last; `None` means the first registered provider.
    #[serde(default)]
    pub active_provider: Option<ProviderId>,
    /// Master switch of hidden tags: off keeps the list but applies none of it.
    #[serde(default = "enabled_true")]
    pub hidden_tags_enabled: bool,
}

fn default_orientation() -> DefaultOrientation {
    DefaultOrientation::Portrait
}

impl Default for Preferences {
    fn default() -> Self {
        Self {
            theme: ThemePreference::System,
            locale: None,
            density: GridDensity::Comfortable,
            search_history_enabled: true,
            duplicate_policy: DuplicatePolicy::Skip,
            dynamic_color: false,
            amoled: false,
            default_orientation: DefaultOrientation::Portrait,
            download_explained: false,
            active_provider: None,
            hidden_tags_enabled: true,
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
    /// A `Failed` or `Cancelled` row that `retry` would accept now: an active provider that
    /// authorises downloads, or a retired one whose verified file can still be published without
    /// contacting it. Decided by the engine; the app shows Retry when true, or when the record's
    /// provider may save again (`retry` then decides).
    #[serde(default)]
    pub retryable: bool,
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
    /// Full-resolution original for the detail viewer. Separate, larger cache bucket; never the
    /// user's downloads.
    Original,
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
    /// The provider's daily request budget is spent; retry after the provider's reset.
    QuotaExhausted,
    /// The provider's terms do not authorise saving the file permanently
    /// (`Capabilities::download` is not `Authorized`). The source page stays available.
    DownloadNotAuthorized,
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

// ---------------------------------------------------------------------------------------------
// v0.2.0: saved searches, per-provider sessions, duplicate hints
// ---------------------------------------------------------------------------------------------

/// A named search kept by the user. Always bound to its provider (no cross-provider replay).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SavedSearch {
    pub id: i64,
    pub provider_id: ProviderId,
    pub name: String,
    pub query: SearchQuery,
    pub created_at: i64,
}

/// Explore state of one provider, restored after a provider switch or process death.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ProviderSession {
    pub provider_id: ProviderId,
    pub query: SearchQuery,
    /// External id of the first visible item, when known.
    pub anchor_external_id: Option<String>,
    pub updated_at: i64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum DuplicateSource {
    Favorite,
    Folder,
    Download,
}

/// Another library entry whose file is byte-identical (same checksum). A hint only: records are
/// never merged.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct DuplicateHint {
    pub summary: WallpaperSummary,
    pub source: DuplicateSource,
}

// ---------------------------------------------------------------------------------------------
// v0.3.0: saved palettes
// ---------------------------------------------------------------------------------------------

/// A palette kept by the user (SQLite), reusable in compatible colour searches.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SavedPalette {
    pub id: i64,
    pub name: String,
    /// 1 to [`MAX_PALETTE_COLORS`] colours, `0xRRGGBB`.
    pub colors: Vec<u32>,
    pub created_at: i64,
    pub updated_at: i64,
}
