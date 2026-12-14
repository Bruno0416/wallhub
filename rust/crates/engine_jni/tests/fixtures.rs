//! Golden fixtures: one JSON sample of every type that crosses the bridge.
//!
//! `UPDATE_FIXTURES=1 cargo test -p engine_jni --test fixtures` rewrites
//! `tests/fixtures/*.json`; without it the test fails on any drift (missing, changed or stale
//! file). The Kotlin `ContractFixturesTest` decodes and re-encodes every file, so a Rust field
//! change that is not mirrored in `core/model` fails there.

mod support;

use std::collections::BTreeMap;
use std::path::PathBuf;

use engine::domain::model::*;
use engine_jni::envelope::{BridgeError, envelope};
use serde::Serialize;
use serde_json::{Value, json};
use support::Harness;

fn dir() -> PathBuf {
    PathBuf::from(env!("CARGO_MANIFEST_DIR")).join("tests/fixtures")
}

fn to_value<T: Serialize>(v: &T) -> Value {
    serde_json::to_value(v).unwrap()
}

fn key(id: &str) -> WallpaperKey {
    WallpaperKey {
        provider_id: "wallhaven".into(),
        external_id: id.into(),
    }
}

fn summary() -> WallpaperSummary {
    WallpaperSummary {
        key: key("21jqpy"),
        width: 3840,
        height: 2160,
        file_size: Some(3_821_247),
        mime: Some("image/jpeg".into()),
        category: Some(WallpaperCategory::Anime),
        rating: ContentRating::Sketchy,
        thumb_url: "https://th.wallhaven.cc/orig/21/21jqpy.jpg".into(),
        preview_url: "https://th.wallhaven.cc/orig/21/21jqpy.jpg".into(),
        original_url: "https://w.wallhaven.cc/full/21/wallhaven-21jqpy.jpg".into(),
        page_url: "https://wallhaven.cc/w/21jqpy".into(),
        source_url: Some("https://example.org/art".into()),
        colors: vec![0x0066cc, 0xffffff],
        favorites: Some(6),
        views: Some(267),
        created_at: Some(1_796_899_683_000),
        md5: None,
        attribution: None,
        tones: Vec::new(),
        download_availability: None,
        tags: Vec::new(),
    }
}

fn attribution() -> Attribution {
    Attribution {
        title: Some("Areca trees with vanilla climbers".into()),
        description: None,
        author: Some("T.R. Shankar Raman".into()),
        credit: None,
        credit_url: None,
        license: LicenseInfo {
            kind: LicenseKind::CcBySa,
            name: "CC BY-SA 4.0".into(),
            url: Some("https://creativecommons.org/licenses/by-sa/4.0/".into()),
        },
        modifications: Some("Resized by CalyxOS for its wallpaper gallery".into()),
    }
}

fn attributed_summary() -> WallpaperSummary {
    WallpaperSummary {
        key: WallpaperKey {
            provider_id: "calyxos".into(),
            external_id: "areca-trees-with-vanilla-climbers-t-r-shankar-raman".into(),
        },
        width: 1152,
        height: 2048,
        file_size: Some(412_300),
        mime: Some("image/jpeg".into()),
        category: None,
        rating: ContentRating::Safe,
        thumb_url: "https://calyxos.gitlab.io/wallpapers/thumbs/areca.jpg".into(),
        preview_url: "https://calyxos.gitlab.io/wallpapers/wallpapers/areca.jpg".into(),
        original_url: "https://calyxos.gitlab.io/wallpapers/wallpapers/areca.jpg".into(),
        page_url: "https://commons.wikimedia.org/wiki/File:Areca_and_Vanilla_DSC_1306.jpg".into(),
        source_url: Some(
            "https://upload.wikimedia.org/wikipedia/commons/c/ce/Areca_and_Vanilla_DSC_1306.jpg"
                .into(),
        ),
        colors: vec![0x2f4a1c, 0x8aa65b],
        favorites: None,
        views: None,
        created_at: None,
        md5: None,
        attribution: Some(attribution()),
        tones: vec![ToneClass::Dark, ToneClass::Warm],
        download_availability: None,
        tags: Vec::new(),
    }
}

fn minimal_summary() -> WallpaperSummary {
    WallpaperSummary {
        key: key("abc123"),
        width: 1080,
        height: 1920,
        file_size: None,
        mime: None,
        category: None,
        rating: ContentRating::Safe,
        thumb_url: "https://t/abc123".into(),
        preview_url: "https://p/abc123".into(),
        original_url: "https://o/abc123".into(),
        page_url: "https://w/abc123".into(),
        source_url: None,
        colors: vec![],
        favorites: None,
        views: None,
        created_at: None,
        md5: None,
        attribution: None,
        tones: Vec::new(),
        download_availability: None,
        tags: Vec::new(),
    }
}

fn query() -> SearchQuery {
    SearchQuery {
        text: "forest".into(),
        required_tags: vec!["mist".into()],
        excluded_tags: vec!["people".into()],
        uploader: Some("jrmnt".into()),
        tag_id: Some("42".into()),
        similar_to: Some("21jqpy".into()),
        file_type: Some(FileType::Png),
        categories: vec![WallpaperCategory::General, WallpaperCategory::Anime],
        ratings: vec![ContentRating::Safe, ContentRating::Sketchy],
        sort: SortKey::Toplist,
        order: SortOrder::Ascending,
        time_range: Some(TimeRange::ThreeMonths),
        seed: Some("a1b2c3".into()),
        min_resolution: Some(Resolution {
            width: 1920,
            height: 1080,
        }),
        exact_resolutions: vec![Resolution {
            width: 1080,
            height: 2400,
        }],
        ratios: vec![AspectRatioSpec {
            width: 9,
            height: 20,
        }],
        orientation: OrientationFilter::Portrait,
        color: Some(0x336699),
        fit: Some(FitFilter {
            screen: ScreenSpec {
                width_px: 1080,
                height_px: 2400,
            },
            max_class: FitClass::Flexible,
            allow_upscaling: true,
            max_upscale_percent: Some(50),
        }),
        catalog: Some(Catalog::Mobile),
        palette: vec![0x336699, 0xFFCC00],
        palette_match: PaletteMatch::All,
    }
}

fn record(state: DownloadState, error: Option<ErrorKind>) -> DownloadRecord {
    DownloadRecord {
        id: 7,
        summary: summary(),
        state,
        bytes_done: 1024,
        bytes_total: Some(2048),
        display_name: "wallhaven-21jqpy.jpg".into(),
        mime: Some("image/jpeg".into()),
        content_uri: Some("content://media/external/images/media/1".into()),
        sha256: Some("ab".repeat(32)),
        error,
        created_at: 1_796_954_695_975,
        updated_at: 1_796_954_696_975,
        retryable: false,
    }
}

fn commit() -> CommitRequest {
    CommitRequest {
        download_id: 7,
        temp_path: "/data/user/0/app/cache/downloads/7.part".into(),
        display_name: "wallhaven-21jqpy.jpg".into(),
        mime: "image/jpeg".into(),
    }
}

fn enum_list<T: Serialize>(all: &[T]) -> Value {
    json!(all)
}

fn samples() -> BTreeMap<String, Value> {
    let h = Harness::new();
    let providers = h.ok("list_providers", json!({}));
    let mut m: BTreeMap<String, Value> = BTreeMap::new();
    let mut put = |name: &str, v: Value| {
        assert!(m.insert(name.to_string(), v).is_none(), "duplicate {name}");
    };

    // Request payload types and results.
    put("WallpaperKey", to_value(&key("21jqpy")));
    put("WallpaperSummary", to_value(&summary()));
    put("WallpaperSummary.minimal", to_value(&minimal_summary()));
    put(
        "WallpaperSummary.tagged",
        to_value(&WallpaperSummary {
            tags: vec![
                TagRef {
                    id: Some("246230".into()),
                    name: "Naruto".into(),
                },
                TagRef {
                    id: None,
                    name: "Long Hair".into(),
                },
            ],
            ..summary()
        }),
    );
    put(
        "HiddenTag",
        to_value(&HiddenTag {
            id: 4,
            name: "Long Hair".into(),
            normalized: "long hair".into(),
            provider_id: Some("alpha-coders".into()),
            tag_id: Some("108020".into()),
            enabled: true,
            created_at: 1_796_899_683_000,
        }),
    );
    put(
        "HiddenTag.global",
        to_value(&HiddenTag {
            id: 5,
            name: "model".into(),
            normalized: "model".into(),
            provider_id: None,
            tag_id: None,
            enabled: false,
            created_at: 1_796_899_683_001,
        }),
    );
    put(
        "HiddenTagDraft",
        to_value(&HiddenTagDraft {
            name: "Photo Shoot".into(),
            provider_id: None,
            tag_id: None,
            enabled: true,
        }),
    );
    for mode in [
        ExclusionMode::Native,
        ExclusionMode::Partial,
        ExclusionMode::NotApplicable,
    ] {
        put(
            &format!("ExclusionStatus.{mode:?}"),
            to_value(&ExclusionStatus {
                active: 1,
                mode,
                lifted: vec![],
            }),
        );
    }
    put("SearchQuery", to_value(&query()));
    put("SearchQuery.default", to_value(&SearchQuery::default()));
    put(
        "ScreenSpec",
        to_value(&ScreenSpec {
            width_px: 1080,
            height_px: 2400,
        }),
    );
    put(
        "Preferences",
        to_value(&Preferences {
            theme: ThemePreference::Dark,
            locale: Some("es-AR".into()),
            density: GridDensity::Large,
            search_history_enabled: false,
            duplicate_policy: DuplicatePolicy::KeepBoth,
            dynamic_color: true,
            amoled: true,
            default_orientation: DefaultOrientation::FitScreen,
            download_explained: true,
            active_provider: Some("alpha-coders".into()),
            hidden_tags_enabled: true,
        }),
    );
    put("Preferences.default", to_value(&Preferences::default()));
    put(
        "ProviderSettings",
        to_value(&ProviderSettings {
            provider_id: "wallhaven".into(),
            enabled_ratings: vec![ContentRating::Safe, ContentRating::Restricted],
        }),
    );
    put("ProviderInfo", providers[0].clone());
    put("ProviderDescriptor", providers[0]["descriptor"].clone());
    put(
        "Capabilities",
        providers[0]["descriptor"]["capabilities"].clone(),
    );
    assert_eq!(
        providers.as_array().map(Vec::len),
        Some(2),
        "only Wallhaven and Alpha Coders are active"
    );
    put("ProviderInfo.alpha", providers[1].clone());
    put(
        "Capabilities.alpha",
        providers[1]["descriptor"]["capabilities"].clone(),
    );
    put(
        "Attribution.credit",
        to_value(&Attribution {
            title: Some("Mountain lake at dawn".into()),
            description: None,
            author: None,
            credit: Some("Wallpapers.com".into()),
            credit_url: Some("https://wallpapers.com/".into()),
            license: LicenseInfo {
                kind: LicenseKind::ProviderTerms,
                name: "License shown on the wallpaper page".into(),
                url: None,
            },
            modifications: None,
        }),
    );
    put("Attribution", to_value(&attribution()));
    put("LicenseInfo", to_value(&attribution().license));
    put(
        "WallpaperSummary.attribution",
        to_value(&attributed_summary()),
    );
    put(
        "LicenseKind.all",
        enum_list(&[
            LicenseKind::PublicDomain,
            LicenseKind::CcBy,
            LicenseKind::CcBySa,
            LicenseKind::Gfdl,
            LicenseKind::FreeArt,
            LicenseKind::Unknown,
            LicenseKind::ProviderTerms,
        ]),
    );
    put(
        "ToneClass.all",
        enum_list(&[
            ToneClass::Amoled,
            ToneClass::Dark,
            ToneClass::Light,
            ToneClass::Vibrant,
            ToneClass::Pastel,
            ToneClass::Monochrome,
            ToneClass::Warm,
            ToneClass::Cool,
            ToneClass::HighContrast,
        ]),
    );
    put(
        "PaletteMatch.all",
        enum_list(&[PaletteMatch::Any, PaletteMatch::All]),
    );
    put(
        "SavedPalette",
        to_value(&SavedPalette {
            id: 4,
            name: "Sunset".into(),
            colors: vec![0xff6600, 0x660066, 0x111133],
            created_at: 1_796_947_200_000,
            updated_at: 1_796_947_260_000,
        }),
    );
    put(
        "FeedHandle",
        to_value(&FeedHandle {
            feed_id: 3,
            generation: 5,
        }),
    );
    put(
        "FeedPage",
        to_value(&FeedPage {
            generation: 5,
            items: vec![summary(), minimal_summary()],
            page: 2,
            last_page: Some(921),
            total: Some(22_099),
            end_reached: false,
            refinement: Some(RefinementStatus {
                pages_scanned: 3,
                items_discarded: 40,
                budget_exhausted: true,
            }),
            page_cap_reached: false,
            exclusions: Some(ExclusionStatus {
                active: 3,
                mode: ExclusionMode::LocalRefinement,
                lifted: vec!["portrait".into()],
            }),
        }),
    );
    put(
        "FeedPage.minimal",
        to_value(&FeedPage {
            generation: 1,
            items: vec![],
            page: 1,
            last_page: None,
            total: None,
            end_reached: true,
            refinement: None,
            page_cap_reached: true,
            exclusions: None,
        }),
    );
    put(
        "WallpaperDetail",
        to_value(&WallpaperDetail {
            summary: summary(),
            tags: vec![
                Tag {
                    id: "1".into(),
                    name: "forest".into(),
                    category: Some("Nature".into()),
                    rating: ContentRating::Safe,
                },
                Tag {
                    id: "2".into(),
                    name: "mist".into(),
                    category: None,
                    rating: ContentRating::Sketchy,
                },
            ],
            uploader: Some("jrmnt".into()),
        }),
    );
    put(
        "Folder",
        to_value(&Folder {
            id: 4,
            name: "Dark".into(),
            item_count: 12,
            cover_thumbs: vec![CoverThumb {
                provider_id: "wallhaven".into(),
                url: "https://th.wallhaven.cc/orig/21/21jqpy.jpg".into(),
            }],
            created_at: 1_796_954_695_975,
            updated_at: 1_796_954_696_975,
        }),
    );
    put(
        "LibraryItem",
        to_value(&LibraryItem {
            summary: summary(),
            is_favorite: true,
            added_at: 1_796_954_695_975,
        }),
    );
    put(
        "SearchHistoryEntry",
        to_value(&SearchHistoryEntry {
            id: 9,
            provider_id: "wallhaven".into(),
            text: "forest".into(),
            used_at: 1_796_954_695_975,
        }),
    );
    put(
        "DownloadRecord",
        to_value(&record(DownloadState::Completed, None)),
    );
    put(
        "DownloadRecord.failed",
        to_value(&DownloadRecord {
            content_uri: None,
            sha256: None,
            bytes_total: None,
            mime: None,
            retryable: true,
            ..record(DownloadState::Failed, Some(ErrorKind::IntegrityFailure))
        }),
    );
    put("CommitRequest", to_value(&commit()));
    put(
        "DownloadEvent.progress",
        to_value(&DownloadEvent {
            kind: DownloadEventKind::Progress,
            download_id: 7,
            bytes_done: 1024,
            bytes_total: Some(2048),
            record: None,
            commit: None,
        }),
    );
    put(
        "DownloadEvent.changed",
        to_value(&DownloadEvent {
            kind: DownloadEventKind::Changed,
            download_id: 7,
            bytes_done: 2048,
            bytes_total: None,
            record: Some(record(DownloadState::Running, None)),
            commit: None,
        }),
    );
    put(
        "DownloadEvent.ready",
        to_value(&DownloadEvent {
            kind: DownloadEventKind::ReadyToCommit,
            download_id: 7,
            bytes_done: 2048,
            bytes_total: Some(2048),
            record: None,
            commit: Some(commit()),
        }),
    );
    put(
        "CacheStats",
        to_value(&CacheStats {
            image_bytes: 1_048_576,
            image_files: 120,
            limit_bytes: 268_435_456,
        }),
    );
    put(
        "ColorMatch",
        to_value(&ColorMatch {
            requested: 0xfe0101,
            matched: 0xff0000,
            distance: 0.25,
            quality: ColorMatchQuality::Close,
        }),
    );
    put(
        "FitResult",
        to_value(&FitResult {
            scale: 1.5,
            crop_fraction: 0.125,
            requires_upscaling: true,
            class: FitClass::Excellent,
        }),
    );
    put(
        "CoreInfo",
        to_value(&CoreInfo {
            schema_version: 1,
            interrupted_downloads: 2,
        }),
    );

    put(
        "QuotaStatus",
        to_value(&QuotaStatus {
            provider_id: "alpha-coders".into(),
            minute_limit: Some(30),
            minute_remaining: Some(28),
            day_limit: Some(500),
            day_remaining: Some(431),
            max_page: Some(200),
            tier: Some("personal".into()),
            observed_at: 1_796_954_695_975,
        }),
    );
    put(
        "TagSuggestion",
        to_value(&TagSuggestion {
            id: "246230".into(),
            name: "Naruto".into(),
            count: Some(370),
        }),
    );
    put(
        "SavedSearch",
        to_value(&SavedSearch {
            id: 3,
            provider_id: "wallhaven".into(),
            name: "Misty forests".into(),
            query: query(),
            created_at: 1_796_954_695_975,
        }),
    );
    put(
        "ProviderSession",
        to_value(&ProviderSession {
            provider_id: "wallhaven".into(),
            query: SearchQuery::default(),
            anchor_external_id: Some("21jqpy".into()),
            updated_at: 1_796_954_695_975,
        }),
    );
    put(
        "DuplicateHint",
        to_value(&DuplicateHint {
            summary: summary(),
            source: DuplicateSource::Download,
        }),
    );

    // Bridge wrappers.
    put(
        "InitConfig",
        json!({
            "data_dir": "/data/user/0/app/files",
            "cache_dir": "/data/user/0/app/cache",
            "user_agent": "app/1.0.0 (Android)",
            "debug_base_urls": { "wallhaven": "http://10.0.2.2:8787" },
            "deviantart": {
                "client_id": "",
                "redirect_uri": "io.github.bruno0416.wallhub:/oauth/deviantart",
                "account_testing": false,
                "licence_gate_open": false
            }
        }),
    );
    put(
        "Envelope.ok",
        envelope(Ok(
            json!({ "schema_version": 1, "interrupted_downloads": 0 }),
        )),
    );
    put("Envelope.err", envelope(Err(BridgeError::cancelled())));
    put(
        "Envelope.retry",
        envelope(Err(BridgeError {
            kind: ErrorKind::RateLimited,
            retry_after_ms: Some(5000),
        })),
    );

    // Every variant of the enums that cross the bridge (`<Enum>.all`: a list).
    use ErrorKind::*;
    put(
        "ErrorKind.all",
        enum_list(&[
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
            InvalidInput,
            AlreadyExists,
            DatabaseFailure,
            StorageFailure,
            InsufficientSpace,
            DownloadInterrupted,
            IntegrityFailure,
            Cancelled,
            Unexpected,
            QuotaExhausted,
            DownloadNotAuthorized,
        ]),
    );
    put(
        "DownloadState.all",
        enum_list(&[
            DownloadState::Queued,
            DownloadState::Running,
            DownloadState::AwaitingCommit,
            DownloadState::Completed,
            DownloadState::Failed,
            DownloadState::Cancelled,
            DownloadState::Missing,
        ]),
    );
    put(
        "SortKey.all",
        enum_list(&[
            SortKey::DateAdded,
            SortKey::Relevance,
            SortKey::Random,
            SortKey::Views,
            SortKey::Favorites,
            SortKey::Toplist,
            SortKey::HighestRated,
            SortKey::Downloads,
            SortKey::Oldest,
        ]),
    );
    put(
        "TimeRange.all",
        enum_list(&[
            TimeRange::Day,
            TimeRange::ThreeDays,
            TimeRange::Week,
            TimeRange::Month,
            TimeRange::ThreeMonths,
            TimeRange::SixMonths,
            TimeRange::Year,
        ]),
    );
    put(
        "FitClass.all",
        enum_list(&[
            FitClass::Perfect,
            FitClass::Excellent,
            FitClass::Compatible,
            FitClass::Flexible,
            FitClass::Any,
        ]),
    );
    put(
        "ColorMatchQuality.all",
        enum_list(&[
            ColorMatchQuality::Exact,
            ColorMatchQuality::Close,
            ColorMatchQuality::Approximate,
            ColorMatchQuality::Distant,
        ]),
    );
    put(
        "ThemePreference.all",
        enum_list(&[
            ThemePreference::System,
            ThemePreference::Light,
            ThemePreference::Dark,
        ]),
    );
    put(
        "GridDensity.all",
        enum_list(&[
            GridDensity::Compact,
            GridDensity::Comfortable,
            GridDensity::Large,
        ]),
    );
    put(
        "DuplicatePolicy.all",
        enum_list(&[DuplicatePolicy::Skip, DuplicatePolicy::KeepBoth]),
    );
    put(
        "LibrarySort.all",
        enum_list(&[LibrarySort::NewestFirst, LibrarySort::OldestFirst]),
    );
    put(
        "ImageKind.all",
        enum_list(&[
            ImageKind::Thumbnail,
            ImageKind::Preview,
            ImageKind::Original,
        ]),
    );
    put(
        "FilterSupport.all",
        enum_list(&[
            FilterSupport::Native,
            FilterSupport::LocalRefinement,
            FilterSupport::Unsupported,
        ]),
    );
    put(
        "PaginationKind.all",
        enum_list(&[
            PaginationKind::Page,
            PaginationKind::Offset,
            PaginationKind::Cursor,
            PaginationKind::Single,
        ]),
    );
    put(
        "DownloadAuthorization.all",
        enum_list(&[
            DownloadAuthorization::Authorized,
            DownloadAuthorization::PendingPermission,
            DownloadAuthorization::DisplayOnly,
            DownloadAuthorization::PerItem,
        ]),
    );
    put(
        "AuthMode.all",
        enum_list(&[
            AuthMode::None,
            AuthMode::OptionalApiKey,
            AuthMode::RequiredApiKey,
            AuthMode::OAuthAccount,
        ]),
    );
    put(
        "DownloadAvailability.all",
        enum_list(&[
            DownloadAvailability::Available,
            DownloadAvailability::DisabledByArtist,
            DownloadAvailability::Premium,
            DownloadAvailability::ExternalSource,
            DownloadAvailability::UnsupportedFile,
            DownloadAvailability::Restricted,
        ]),
    );
    put(
        "OAuthState.all",
        enum_list(&[
            OAuthState::Disconnected,
            OAuthState::Pending,
            OAuthState::Connected,
            OAuthState::ReconnectRequired,
        ]),
    );
    put(
        "OAuthStatus",
        to_value(&OAuthStatus {
            provider_id: "deviantart".into(),
            state: OAuthState::Connected,
            username: Some("someone".into()),
            token_revision: 3,
        }),
    );
    put(
        "OAuthStatus.disconnected",
        to_value(&OAuthStatus {
            provider_id: "deviantart".into(),
            state: OAuthState::Disconnected,
            username: None,
            token_revision: 0,
        }),
    );
    put(
        "OAuthStart",
        to_value(&OAuthStart {
            authorize_url:
                "https://www.deviantart.com/oauth2/authorize?response_type=code&client_id=0".into(),
            expires_at_ms: 1_796_947_800_000,
        }),
    );
    put(
        "OAuthTokens",
        to_value(&OAuthTokens {
            access_token: "test-access-000".into(),
            refresh_token: Some("test-refresh-000".into()),
            expires_at_ms: 1_796_951_400_000,
            scope: "basic browse".into(),
            username: Some("someone".into()),
        }),
    );
    put(
        "OAuthTokens.minimal",
        to_value(&OAuthTokens {
            access_token: "test-access-000".into(),
            refresh_token: None,
            expires_at_ms: 1_796_951_400_000,
            scope: "browse".into(),
            username: None,
        }),
    );
    put(
        "OAuthClientConfig",
        to_value(&OAuthClientConfig {
            client_id: String::new(),
            redirect_uri: "io.github.bruno0416.wallhub:/oauth/deviantart".into(),
            licence_gate_open: false,
            account_testing: true,
        }),
    );
    put(
        "OAuthPendingFlow",
        to_value(&OAuthPendingFlow {
            state: "test-state-000".into(),
            code_verifier: "test-verifier-0000000000000000000000000000000".into(),
            expires_at_ms: 1_796_947_800_000,
        }),
    );
    put(
        "EngineEvent.account_changed",
        json!({ "account_changed": to_value(&AccountChanged {
            provider_id: "deviantart".into(),
            token_revision: 3,
        }) }),
    );
    {
        // Licence gate closed, account testing on: the sign-in alone, content not offered.
        let testing = Harness::with_deviantart(support::deviantart_account_testing());
        let accounts = testing.ok("list_account_providers", json!({}));
        put("AccountProviderInfo", accounts[0].clone());
    }
    {
        // Gate opened with a fixture client id: the third provider and a per-item summary.
        let gated = Harness::with_deviantart(support::deviantart_enabled());
        let all = gated.ok("list_providers", json!({}));
        put("ProviderInfo.deviantart", all[2].clone());
        put(
            "Capabilities.deviantart",
            all[2]["descriptor"]["capabilities"].clone(),
        );
    }
    put(
        "WallpaperSummary.deviantart",
        to_value(&WallpaperSummary {
            key: WallpaperKey {
                provider_id: "deviantart".into(),
                external_id: "8f1c2c3e-1111-4a5b-9c0d-0123456789ab".into(),
            },
            width: 1080,
            height: 2400,
            file_size: Some(2_481_152),
            mime: None,
            category: None,
            rating: ContentRating::Safe,
            thumb_url: "https://images-wixmp-ed30a86b8c4ca887773594c2.wixmp.com/t/300w.jpg".into(),
            preview_url: "https://images-wixmp-ed30a86b8c4ca887773594c2.wixmp.com/p/preview.jpg"
                .into(),
            original_url: "https://images-wixmp-ed30a86b8c4ca887773594c2.wixmp.com/f/full.jpg"
                .into(),
            page_url: "https://www.deviantart.com/someone/art/Night-Sky-123".into(),
            source_url: None,
            colors: Vec::new(),
            favorites: Some(42),
            views: None,
            created_at: Some(1_796_899_683_000),
            md5: None,
            attribution: Some(Attribution {
                title: Some("Night Sky".into()),
                description: None,
                author: Some("someone".into()),
                credit: None,
                credit_url: Some("https://www.deviantart.com/someone".into()),
                license: LicenseInfo {
                    kind: LicenseKind::Unknown,
                    name: String::new(),
                    url: None,
                },
                modifications: None,
            }),
            tones: Vec::new(),
            download_availability: Some(DownloadAvailability::DisabledByArtist),
            tags: Vec::new(),
        }),
    );
    put(
        "Catalog.all",
        enum_list(&[Catalog::Mobile, Catalog::Desktop]),
    );
    put(
        "DefaultOrientation.all",
        enum_list(&[
            DefaultOrientation::Portrait,
            DefaultOrientation::Landscape,
            DefaultOrientation::Square,
            DefaultOrientation::Any,
            DefaultOrientation::FitScreen,
        ]),
    );
    put(
        "DuplicateSource.all",
        enum_list(&[
            DuplicateSource::Favorite,
            DuplicateSource::Folder,
            DuplicateSource::Download,
        ]),
    );
    put(
        "OrientationFilter.all",
        enum_list(&[
            OrientationFilter::Any,
            OrientationFilter::Portrait,
            OrientationFilter::Landscape,
            OrientationFilter::Square,
        ]),
    );
    put("FileType.all", enum_list(&[FileType::Png, FileType::Jpeg]));
    put(
        "SortOrder.all",
        enum_list(&[SortOrder::Descending, SortOrder::Ascending]),
    );
    put(
        "WallpaperCategory.all",
        enum_list(&[
            WallpaperCategory::General,
            WallpaperCategory::Anime,
            WallpaperCategory::People,
        ]),
    );
    put(
        "ContentRating.all",
        enum_list(&[
            ContentRating::Safe,
            ContentRating::Sketchy,
            ContentRating::Restricted,
        ]),
    );
    put(
        "DownloadEventKind.all",
        enum_list(&[
            DownloadEventKind::Progress,
            DownloadEventKind::Changed,
            DownloadEventKind::ReadyToCommit,
        ]),
    );
    m
}

fn render(v: &Value) -> String {
    let mut s = serde_json::to_string_pretty(v).unwrap();
    s.push('\n');
    s
}

#[test]
fn golden_fixtures_match_the_rust_wire_format() {
    let samples = samples();
    let dir = dir();
    if std::env::var_os("UPDATE_FIXTURES").is_some() {
        std::fs::create_dir_all(&dir).unwrap();
        for entry in std::fs::read_dir(&dir).unwrap() {
            let path = entry.unwrap().path();
            if path.extension().is_some_and(|e| e == "json") {
                std::fs::remove_file(path).unwrap();
            }
        }
        for (name, v) in &samples {
            std::fs::write(dir.join(format!("{name}.json")), render(v)).unwrap();
        }
        return;
    }
    let mut problems = Vec::new();
    for (name, v) in &samples {
        match std::fs::read_to_string(dir.join(format!("{name}.json"))) {
            Ok(on_disk) if on_disk == render(v) => {}
            Ok(_) => problems.push(format!("changed: {name}.json")),
            Err(_) => problems.push(format!("missing: {name}.json")),
        }
    }
    for entry in std::fs::read_dir(&dir).unwrap() {
        let path = entry.unwrap().path();
        let stem = path.file_stem().unwrap().to_string_lossy().to_string();
        if path.extension().is_some_and(|e| e == "json") && !samples.contains_key(&stem) {
            problems.push(format!("stale: {stem}.json"));
        }
    }
    assert!(
        problems.is_empty(),
        "fixture drift (rerun with UPDATE_FIXTURES=1 and mirror the change in Kotlin core/model): {problems:#?}"
    );
}
