//! Round trips through the JSON bridge against the real engine and a local fixture server.

mod support;

use std::sync::Arc;
use std::time::{Duration, Instant};

use engine_jni::dispatch::METHODS;
use serde_json::{Value, json};
use support::{Harness, default_query};

fn first_page(h: &Harness) -> Value {
    let handle = h.ok(
        "feed_open",
        json!({"provider_id": "wallhaven", "context": "explore", "query": default_query()}),
    );
    h.ok(
        "feed_next_page",
        json!({"feed_id": handle["feed_id"], "generation": handle["generation"]}),
    )
}

#[test]
fn preferences_round_trip_including_dynamic_color() {
    let h = Harness::new();
    let mut p = h.ok("get_preferences", json!({}));
    assert_eq!(p["dynamic_color"], json!(false));
    assert_eq!(p["theme"], "System");
    p["dynamic_color"] = json!(true);
    p["theme"] = json!("Dark");
    p["locale"] = json!("es-AR");
    assert_eq!(
        h.ok("set_preferences", json!({"preferences": p})),
        Value::Null
    );
    assert_eq!(h.ok("get_preferences", Value::Null), p);
}

#[test]
fn preferences_without_dynamic_color_are_accepted() {
    let h = Harness::new();
    let mut p = h.ok("get_preferences", json!({}));
    p.as_object_mut().unwrap().remove("dynamic_color");
    h.ok("set_preferences", json!({"preferences": p}));
    assert_eq!(h.ok("get_preferences", json!({}))["dynamic_color"], false);
}

#[test]
fn provider_settings_always_contain_safe() {
    let h = Harness::new();
    let s = h.ok("get_provider_settings", json!({"provider_id": "wallhaven"}));
    assert_eq!(s["enabled_ratings"], json!(["Safe"]));
    h.ok(
        "set_provider_settings",
        json!({"settings": {"provider_id": "wallhaven", "enabled_ratings": ["Sketchy"]}}),
    );
    let s = h.ok("get_provider_settings", json!({"provider_id": "wallhaven"}));
    assert_eq!(s["enabled_ratings"], json!(["Safe", "Sketchy"]));
}

#[test]
fn feed_provider_and_detail_flow() {
    let h = Harness::new();
    let providers = h.ok("list_providers", json!({}));
    assert_eq!(providers[0]["descriptor"]["id"], "wallhaven");
    assert_eq!(providers[0]["has_credential"], false);
    h.ok(
        "set_credential",
        json!({"provider_id": "wallhaven", "secret": "k"}),
    );
    assert_eq!(h.ok("list_providers", json!({}))[0]["has_credential"], true);
    h.ok(
        "set_credential",
        json!({"provider_id": "wallhaven", "secret": null}),
    );
    assert_eq!(
        h.ok("list_providers", json!({}))[0]["has_credential"],
        false
    );

    let page = first_page(&h);
    assert_eq!(page["items"].as_array().unwrap().len(), 24);
    assert!(
        page["items"][0]["thumb_url"]
            .as_str()
            .unwrap()
            .contains("/orig/"),
        "ratio-preserving thumbnail"
    );
    assert_eq!(page["end_reached"], false);

    let detail = h.ok(
        "wallpaper_detail",
        json!({"provider_id": "wallhaven", "external_id": "21jqpy"}),
    );
    assert_eq!(detail["summary"]["key"]["external_id"], "21jqpy");
    assert!(detail["tags"].is_array());
    assert_eq!(
        h.err_kind(
            "wallpaper_detail",
            json!({"provider_id": "nope", "external_id": "x"})
        ),
        "NotFound"
    );
}

#[test]
fn favorites_folders_and_history() {
    let h = Harness::new();
    let page = first_page(&h);
    let (a, b) = (page["items"][0].clone(), page["items"][1].clone());

    assert_eq!(
        h.ok("favorite_set", json!({"summary": a, "favorite": true})),
        true
    );
    h.ok("favorite_set", json!({"summary": b, "favorite": true}));
    assert_eq!(
        h.ok("favorite_keys", json!({})).as_array().unwrap().len(),
        2
    );
    let list = h.ok(
        "favorites_list",
        json!({"sort": "NewestFirst", "offset": 0, "limit": 10}),
    );
    assert_eq!(list.as_array().unwrap().len(), 2);
    assert_eq!(list[0]["is_favorite"], true);
    h.ok("favorite_set", json!({"summary": b, "favorite": false}));
    assert_eq!(
        h.ok("favorite_keys", json!({})).as_array().unwrap().len(),
        1
    );

    let f = h.ok("folder_create", json!({"name": "  Dark  "}));
    let id = f["id"].clone();
    assert_eq!(f["name"], "Dark");
    assert_eq!(
        h.err_kind("folder_create", json!({"name": "Dark"})),
        "AlreadyExists"
    );
    assert_eq!(
        h.err_kind("folder_create", json!({"name": ""})),
        "InvalidInput"
    );
    let r = h.ok("folder_rename", json!({"folder_id": id, "name": "Moody"}));
    assert_eq!(r["name"], "Moody");
    h.ok("folder_add", json!({"folder_id": id, "summary": a}));
    let items = h.ok(
        "folder_items",
        json!({"folder_id": id, "sort": "OldestFirst", "offset": 0, "limit": 5}),
    );
    assert_eq!(items.as_array().unwrap().len(), 1);
    assert_eq!(
        h.ok("folders_containing", json!({"key": a["key"]})),
        json!([id])
    );
    assert_eq!(h.ok("folders_list", json!({}))[0]["item_count"], 1);
    h.ok("folder_remove", json!({"folder_id": id, "key": a["key"]}));
    assert_eq!(
        h.ok("folders_containing", json!({"key": a["key"]})),
        json!([])
    );
    h.ok("folder_delete", json!({"folder_id": id}));
    assert_eq!(h.ok("folders_list", json!({})), json!([]));

    h.ok(
        "history_add",
        json!({"provider_id": "wallhaven", "text": "forest"}),
    );
    h.ok(
        "history_add",
        json!({"provider_id": "wallhaven", "text": "city"}),
    );
    let hist = h.ok(
        "history_list",
        json!({"provider_id": "wallhaven", "limit": 10}),
    );
    assert_eq!(hist.as_array().unwrap().len(), 2);
    h.ok("history_delete", json!({"id": hist[0]["id"]}));
    assert_eq!(
        h.ok(
            "history_list",
            json!({"provider_id": "wallhaven", "limit": 10})
        )
        .as_array()
        .unwrap()
        .len(),
        1
    );
    h.ok("history_clear", json!({}));
    assert_eq!(
        h.ok(
            "history_list",
            json!({"provider_id": "wallhaven", "limit": 10})
        ),
        json!([])
    );
}

#[test]
fn colour_and_fit_tools() {
    let h = Harness::new();
    assert_eq!(
        h.ok("color_parse_hex", json!({"input": "#ff8800"})),
        0xff8800
    );
    assert_eq!(
        h.ok("color_parse_hex", json!({"input": "zzz"})),
        Value::Null
    );
    assert_eq!(
        h.ok("color_format_hex", json!({"rgb": 0xff8800})),
        "#FF8800"
    );
    let m = h.ok(
        "color_nearest",
        json!({"palette": [0x000000, 0xff0000], "rgb": 0xfe0101}),
    );
    assert_eq!(m["matched"], 0xff0000);
    assert_eq!(m["requested"], 0xfe0101);
    assert_eq!(
        h.ok("color_nearest", json!({"palette": [], "rgb": 1})),
        Value::Null
    );
    let fit = h.ok(
        "fit_evaluate",
        json!({"image_width": 3840, "image_height": 2160,
               "screen": {"width_px": 1080, "height_px": 2400}}),
    );
    assert_eq!(fit["requires_upscaling"], true); // 2160 px tall onto a 2400 px screen
    assert!(fit["crop_fraction"].as_f64().unwrap() > 0.0);
    assert_eq!(
        h.ok(
            "fit_evaluate",
            json!({"image_width": 0, "image_height": 2160,
                   "screen": {"width_px": 1080, "height_px": 2400}})
        ),
        Value::Null
    );
}

#[test]
fn cache_methods_work_on_an_empty_cache() {
    let h = Harness::new();
    let s = h.ok("cache_stats", json!({}));
    assert_eq!(s["image_files"], 0);
    h.ok("cache_clear", json!({}));
    assert_eq!(h.ok("downloads_list", json!({})), json!([]));
    assert_eq!(h.ok("downloads_pending_commits", json!({})), json!([]));
}

#[test]
fn unknown_method_and_bad_payloads_are_invalid_input() {
    let h = Harness::new();
    assert_eq!(h.err_kind("does_not_exist", json!({})), "InvalidInput");
    assert_eq!(
        h.err_kind("folder_rename", json!({"folder_id": "x"})),
        "InvalidInput"
    );
    assert_eq!(h.err_kind("feed_open", json!({})), "InvalidInput");
}

#[test]
fn every_listed_method_answers_with_an_envelope() {
    // Smoke test: with an empty payload each method either succeeds or rejects its parameters,
    // and the bridge always answers with an envelope (no panic, no hang).
    let h = Harness::new();
    for m in METHODS {
        let e = h.envelope(m, json!({}));
        assert!(e.get("ok").is_some() || e.get("err").is_some(), "{m}: {e}");
    }
    assert_eq!(METHODS.len(), 72);
}

#[test]
fn cancelling_a_long_call_returns_cancelled_promptly() {
    let h = Harness::new();
    let mut q = default_query();
    q["text"] = json!("slow");
    let handle = h.ok(
        "feed_open",
        json!({"provider_id": "wallhaven", "context": "slow", "query": q}),
    );
    let bridge = Arc::clone(&h.bridge);
    let payload = json!({"feed_id": handle["feed_id"], "generation": handle["generation"]});
    let started = Instant::now();
    let call = std::thread::spawn(move || bridge.call(900, "feed_next_page", &payload.to_string()));
    std::thread::sleep(Duration::from_millis(300));
    assert_eq!(h.bridge.registry().in_flight(), 1);
    h.bridge.cancel(900);
    let raw = call.join().unwrap();
    assert_eq!(raw, r#"{"err":{"kind":"Cancelled","retry_after_ms":null}}"#);
    assert!(started.elapsed() < Duration::from_secs(10));
    assert_eq!(h.bridge.registry().in_flight(), 0);
    // The engine is still usable afterwards.
    assert_eq!(h.ok("favorite_keys", json!({})), json!([]));
}

#[test]
fn a_stale_generation_is_cancelled_by_the_engine() {
    let h = Harness::new();
    let first = h.ok(
        "feed_open",
        json!({"provider_id": "wallhaven", "context": "explore", "query": default_query()}),
    );
    h.ok(
        "feed_open",
        json!({"provider_id": "wallhaven", "context": "explore", "query": default_query()}),
    );
    assert_eq!(
        h.err_kind(
            "feed_next_page",
            json!({"feed_id": first["feed_id"], "generation": first["generation"]})
        ),
        "Cancelled"
    );
}

#[test]
fn event_queue_times_out_when_nothing_happens() {
    let h = Harness::new();
    let t = Instant::now();
    assert_eq!(h.bridge.next_event(Duration::from_millis(60)), None);
    assert!(t.elapsed() >= Duration::from_millis(50));
}

#[test]
fn a_download_streams_events_through_the_queue() {
    let h = Harness::new();
    let mut summary = first_page(&h)["items"][0].clone();
    summary["original_url"] = json!(format!("{}/img/full/a", h.origin));
    summary["mime"] = json!("image/png");
    summary["file_size"] = json!(support::PNG.len());
    let record = h.ok("download_start", json!({"summary": summary}));
    let id = record["id"].as_i64().unwrap();

    let deadline = Instant::now() + Duration::from_secs(15);
    let mut commit = None;
    while commit.is_none() && Instant::now() < deadline {
        if let Some(raw) = h.bridge.next_event(Duration::from_millis(200)) {
            let event: Value = serde_json::from_str(&raw).unwrap();
            assert_eq!(event["download_id"], id);
            if event["kind"] == "ReadyToCommit" {
                commit = Some(event["commit"].clone());
            }
        }
    }
    let commit = commit.expect("ReadyToCommit event within the deadline");
    assert_eq!(commit["download_id"], id);
    assert!(std::path::Path::new(commit["temp_path"].as_str().unwrap()).exists());
    assert_eq!(
        h.ok("downloads_pending_commits", json!({}))[0]["download_id"],
        id
    );
    let done = h.ok(
        "download_commit_done",
        json!({"download_id": id, "content_uri": "content://media/1"}),
    );
    assert_eq!(done["state"], "Completed");
    let found = h.ok("download_find", json!({"key": summary["key"]}));
    assert_eq!(found["content_uri"], "content://media/1");
    h.ok("download_remove_record", json!({"download_id": id}));
    assert_eq!(
        h.ok("download_find", json!({"key": summary["key"]})),
        Value::Null
    );
}

// v0.2.0 methods -------------------------------------------------------------------------------

#[test]
fn both_providers_are_listed_and_alpha_coders_requires_a_key() {
    let h = Harness::new();
    let providers = h.ok("list_providers", json!({}));
    let ids: Vec<&str> = providers
        .as_array()
        .unwrap()
        .iter()
        .map(|p| p["descriptor"]["id"].as_str().unwrap())
        .collect();
    assert_eq!(ids, ["wallhaven", "alpha-coders"]);
    let alpha = &providers[1];
    assert_eq!(alpha["descriptor"]["auth"], "RequiredApiKey");
    assert_eq!(alpha["has_credential"], false);
    assert_eq!(
        alpha["descriptor"]["capabilities"]["default_catalog"],
        "Mobile"
    );
    assert_eq!(
        alpha["descriptor"]["capabilities"]["color_filter"],
        "LocalRefinement"
    );
}

#[test]
fn alpha_coders_without_a_key_fails_fast_with_authentication_required() {
    let h = Harness::new();
    let handle = h.ok(
        "feed_open",
        json!({"provider_id": "alpha-coders", "context": "explore", "query": default_query()}),
    );
    let started = Instant::now();
    let kind = h.err_kind(
        "feed_next_page",
        json!({"feed_id": handle["feed_id"], "generation": handle["generation"]}),
    );
    assert_eq!(kind, "AuthenticationRequired");
    // No network round trip (and no retries) without a key.
    assert!(started.elapsed() < Duration::from_secs(2));
    assert_eq!(
        h.ok("provider_quota", json!({"provider_id": "alpha-coders"})),
        Value::Null
    );
}

#[test]
fn tag_suggestions_are_unsupported_on_wallhaven() {
    let h = Harness::new();
    let kind = h.err_kind(
        "tag_suggestions",
        json!({"provider_id": "wallhaven", "term": "forest", "catalog": null}),
    );
    assert_eq!(kind, "UnsupportedCapability");
    assert_eq!(
        h.ok("provider_quota", json!({"provider_id": "wallhaven"})),
        Value::Null
    );
}

#[test]
fn saved_searches_and_sessions_round_trip_per_provider() {
    let h = Harness::new();
    let saved = h.ok(
        "saved_search_save",
        json!({"provider_id": "wallhaven", "name": " Misty ", "query": default_query()}),
    );
    assert_eq!(saved["name"], "Misty");
    let list = h.ok("saved_searches_list", json!({"provider_id": "wallhaven"}));
    assert_eq!(list.as_array().unwrap().len(), 1);
    assert_eq!(
        h.ok(
            "saved_searches_list",
            json!({"provider_id": "alpha-coders"})
        ),
        json!([])
    );
    h.ok("saved_search_delete", json!({"id": saved["id"]}));
    assert_eq!(
        h.ok("saved_searches_list", json!({"provider_id": "wallhaven"})),
        json!([])
    );
    assert_eq!(
        h.err_kind(
            "saved_search_save",
            json!({"provider_id": "nope", "name": "x", "query": default_query()}),
        ),
        "NotFound"
    );

    assert_eq!(
        h.ok(
            "provider_session_get",
            json!({"provider_id": "alpha-coders"})
        ),
        Value::Null
    );
    let session = json!({
        "provider_id": "alpha-coders", "query": default_query(),
        "anchor_external_id": "3589607", "updated_at": 0
    });
    h.ok("provider_session_set", json!({"session": session}));
    let back = h.ok(
        "provider_session_get",
        json!({"provider_id": "alpha-coders"}),
    );
    assert_eq!(back["anchor_external_id"], "3589607");
    assert_eq!(back["query"]["sort"], "DateAdded");
}

#[test]
fn palette_and_duplicates_of_a_provider_palette_item() {
    let h = Harness::new();
    let page = first_page(&h);
    let item = page["items"][0].clone();
    let palette = h.ok("wallpaper_palette", json!({"summary": item}));
    if item["colors"].as_array().is_some_and(|c| !c.is_empty()) {
        assert_eq!(palette, item["colors"]);
    }
    assert_eq!(
        h.ok("library_duplicates", json!({"summary": item})),
        json!([])
    );
}

#[test]
fn provider_names_include_retired_providers() {
    let h = Harness::new();
    let names = h.ok("provider_names", json!({}));
    assert_eq!(names["wallhaven"], "Wallhaven");
    assert_eq!(names["alpha-coders"], "Alpha Coders");
    for (id, name) in [
        ("calyxos", "CalyxOS Wallpapers"),
        ("nasa-svs", "NASA SVS"),
        ("wallpapers-com", "Wallpapers.com"),
        ("artpexels", "ArtPexels"),
        ("nexwall", "NexWall"),
    ] {
        assert_eq!(names[id], name);
        // Retired providers are never listed nor explorable.
        let providers = h.ok("list_providers", json!({}));
        assert!(
            !providers
                .as_array()
                .unwrap()
                .iter()
                .any(|p| p["descriptor"]["id"] == id)
        );
        assert_eq!(
            h.err_kind(
                "feed_open",
                json!({"provider_id": id, "context": "x", "query": default_query()})
            ),
            "NotFound"
        );
    }
}

#[test]
fn retired_provider_detail_comes_from_the_library_only() {
    let h = Harness::new();
    assert_eq!(
        h.err_kind(
            "wallpaper_detail",
            json!({"provider_id": "calyxos", "external_id": "never-saved"})
        ),
        "NotFound"
    );
}

#[test]
fn colour_queries_are_validated_when_the_feed_opens() {
    let h = Harness::new();
    let mut q = default_query();
    q["palette"] = json!([0xff0000]);
    assert_eq!(
        h.err_kind(
            "feed_open",
            json!({"provider_id": "wallhaven", "context": "x", "query": q})
        ),
        "InvalidQuery"
    );
}

#[test]
fn saved_palettes_crud_and_validation() {
    let h = Harness::new();
    assert_eq!(h.ok("saved_palettes_list", json!({})), json!([]));
    let a = h.ok(
        "saved_palette_save",
        json!({"name": " Sunset ", "colors": [0xff6600, 0x660066]}),
    );
    assert_eq!(a["name"], "Sunset");
    assert_eq!(a["colors"], json!([0xff6600, 0x660066]));
    let b = h.ok(
        "saved_palette_save",
        json!({"id": null, "name": "Sea", "colors": [0x0066cc]}),
    );
    let list = h.ok("saved_palettes_list", json!({}));
    assert_eq!(list.as_array().unwrap().len(), 2);
    assert_eq!(list[0]["id"], b["id"]);
    for bad in [
        json!({"name": "", "colors": [1]}),
        json!({"name": "x".repeat(81), "colors": [1]}),
        json!({"name": "Empty", "colors": []}),
        json!({"name": "Six", "colors": [1, 2, 3, 4, 5, 6]}),
        json!({"name": "Range", "colors": [0x1000000]}),
    ] {
        assert_eq!(h.err_kind("saved_palette_save", bad), "InvalidInput");
    }
    assert!(
        h.envelope(
            "saved_palette_save",
            json!({"name": "y".repeat(80), "colors": [1, 2, 3, 4, 5]})
        )
        .get("ok")
        .is_some()
    );
    assert_eq!(
        h.err_kind(
            "saved_palette_save",
            json!({"name": "SUNSET", "colors": [1]})
        ),
        "AlreadyExists"
    );
    let renamed = h.ok(
        "saved_palette_save",
        json!({"id": a["id"], "name": "Dusk", "colors": [0x111111, 0x222222, 0x333333]}),
    );
    assert_eq!(renamed["name"], "Dusk");
    assert_eq!(renamed["created_at"], a["created_at"]);
    assert_eq!(
        h.err_kind(
            "saved_palette_save",
            json!({"id": 999, "name": "Ghost", "colors": [1]})
        ),
        "NotFound"
    );
    h.ok("saved_palette_delete", json!({"id": a["id"]}));
    assert_eq!(
        h.err_kind("saved_palette_delete", json!({"id": a["id"]})),
        "NotFound"
    );
}

#[test]
fn saved_items_of_v0_5_0_retired_providers_open_from_the_library() {
    let h = Harness::new();
    let page = first_page(&h);
    for id in ["nasa-svs", "wallpapers-com", "artpexels", "nexwall"] {
        let mut item = page["items"][0].clone();
        item["key"]["provider_id"] = json!(id);
        item["key"]["external_id"] = json!("777");
        let key = json!({"provider_id": id, "external_id": "777"});
        // Not saved: nothing to show, and no request to the former API.
        assert_eq!(h.err_kind("wallpaper_detail", key.clone()), "NotFound");
        h.ok("favorite_set", json!({"summary": item, "favorite": true}));
        // The saved snapshot is the detail.
        let detail = h.ok("wallpaper_detail", key);
        assert_eq!(detail["summary"]["key"]["provider_id"], id);
        assert_eq!(detail["tags"], json!([]));
    }
}

#[test]
fn retired_nexwall_images_are_never_fetched() {
    let h = Harness::new();
    let kind = h.err_kind(
        "image_file",
        json!({
            "provider_id": "nexwall",
            "url": "https://img.kodnextech.com/thumbnails/nx-9.jpg",
            "kind": "Thumbnail"
        }),
    );
    assert_eq!(kind, "ContentRestricted");
}

#[test]
fn removed_catalogue_methods_are_unknown() {
    let h = Harness::new();
    for m in ["provider_collections", "catalog_status", "catalog_refresh"] {
        assert_eq!(
            h.err_kind(m, json!({"provider_id": "wallhaven"})),
            "InvalidInput",
            "{m}"
        );
    }
}

#[test]
fn deviantart_is_absent_while_its_gate_is_closed() {
    let h = Harness::new();
    let ids: Vec<Value> = h
        .ok("list_providers", json!({}))
        .as_array()
        .unwrap()
        .iter()
        .map(|p| p["descriptor"]["id"].clone())
        .collect();
    assert_eq!(ids, vec![json!("wallhaven"), json!("alpha-coders")]);
    for m in ["oauth_start", "oauth_status", "oauth_tokens"] {
        assert_eq!(
            h.err_kind(m, json!({"provider_id": "deviantart"})),
            "NotFound",
            "{m}"
        );
    }
    // A client id alone does not open the gate.
    let mut half = support::deviantart_enabled();
    half.licence_gate_open = false;
    let h = Harness::with_deviantart(half);
    assert_eq!(
        h.ok("list_providers", json!({})).as_array().unwrap().len(),
        2
    );
}

#[test]
fn oauth_methods_round_trip_when_the_gate_is_open() {
    let h = Harness::with_deviantart(support::deviantart_enabled());
    let providers = h.ok("list_providers", json!({}));
    let da = &providers.as_array().unwrap()[2];
    assert_eq!(da["descriptor"]["id"], "deviantart");
    assert_eq!(da["descriptor"]["auth"], "OAuthAccount");
    assert_eq!(da["descriptor"]["capabilities"]["download"], "PerItem");
    assert_eq!(da["has_credential"], false);
    // Other providers' methods are unsupported, not crashes.
    assert_eq!(
        h.err_kind("oauth_start", json!({"provider_id": "wallhaven"})),
        "UnsupportedCapability"
    );

    let p = json!({"provider_id": "deviantart"});
    let start = h.ok("oauth_start", p.clone());
    let url = start["authorize_url"].as_str().unwrap();
    assert!(url.starts_with(&format!("{}/oauth2/authorize?", h.origin)));
    assert!(url.contains("code_challenge_method=S256"));
    assert_eq!(h.ok("oauth_status", p.clone())["state"], "Pending");
    assert_eq!(h.ok("oauth_cancel", p.clone())["state"], "Disconnected");

    // A callback that is not our redirect URI is refused without network.
    assert_eq!(
        h.err_kind(
            "oauth_complete",
            json!({"provider_id": "deviantart", "callback_uri": "https://evil.example/cb?code=x"})
        ),
        "InvalidInput"
    );

    let tokens = json!({
        "access_token": "test-access-000", "refresh_token": "test-refresh-000",
        "expires_at_ms": 4_102_444_800_000_i64, "scope": "basic browse", "username": "someone"
    });
    let status = h.ok(
        "oauth_restore",
        json!({"provider_id": "deviantart", "tokens": tokens}),
    );
    assert_eq!(status["state"], "Connected");
    assert_eq!(status["username"], "someone");
    assert_eq!(h.ok("oauth_tokens", p.clone()), tokens);
    assert_eq!(
        h.ok("list_providers", json!({})).as_array().unwrap()[2]["has_credential"],
        true
    );

    let status = h.ok("oauth_disconnect", p.clone());
    assert_eq!(status["state"], "Disconnected");
    assert_eq!(h.ok("oauth_tokens", p.clone()), Value::Null);
    assert!(status["token_revision"].as_u64().unwrap() >= 2);
}

#[test]
fn account_testing_offers_the_sign_in_and_hides_the_content() {
    let h = Harness::with_deviantart(support::deviantart_account_testing());
    let ids: Vec<String> = h
        .ok("list_providers", json!({}))
        .as_array()
        .unwrap()
        .iter()
        .map(|p| p["descriptor"]["id"].as_str().unwrap().to_string())
        .collect();
    assert!(
        !ids.contains(&"deviantart".to_string()),
        "content not listed: {ids:?}"
    );
    let accounts = h.ok("list_account_providers", json!({}));
    assert_eq!(accounts[0]["descriptor"]["id"], "deviantart");
    assert_eq!(accounts[0]["content_enabled"], false);
    // Every content path refuses the provider.
    for (method, payload) in [
        (
            "feed_open",
            json!({"provider_id": "deviantart", "context": "explore", "query": default_query()}),
        ),
        (
            "wallpaper_detail",
            json!({"provider_id": "deviantart", "external_id": "x"}),
        ),
        (
            "tag_suggestions",
            json!({"provider_id": "deviantart", "term": "sky"}),
        ),
    ] {
        assert_eq!(h.err_kind(method, payload), "NotFound", "{method}");
    }
    // The account path works, and a pending flow can be exported for secure storage.
    assert_eq!(
        h.ok("oauth_status", json!({"provider_id": "deviantart"}))["state"],
        "Disconnected"
    );
    assert_eq!(
        h.ok("oauth_pending", json!({"provider_id": "deviantart"})),
        Value::Null
    );
    let start = h.ok("oauth_start", json!({"provider_id": "deviantart"}));
    assert!(
        start["authorize_url"]
            .as_str()
            .unwrap()
            .contains("code_challenge_method=S256")
    );
    let flow = h.ok("oauth_pending", json!({"provider_id": "deviantart"}));
    assert!(flow["code_verifier"].as_str().unwrap().len() >= 43);

    // A fresh process restores it.
    let next = Harness::with_deviantart(support::deviantart_account_testing());
    assert_eq!(
        next.ok(
            "oauth_restore_pending",
            json!({"provider_id": "deviantart", "flow": flow})
        ),
        true
    );
    assert_eq!(
        next.ok("oauth_status", json!({"provider_id": "deviantart"}))["state"],
        "Pending"
    );
    // Cancelling ends it and announces nothing secret on the event queue.
    next.ok("oauth_cancel", json!({"provider_id": "deviantart"}));
    assert_eq!(
        next.ok(
            "oauth_restore_pending",
            json!({"provider_id": "deviantart", "flow": flow})
        ),
        false,
        "a cancelled flow is not restored again"
    );
}

#[test]
fn a_grant_change_reaches_the_event_queue() {
    let h = Harness::with_deviantart(support::deviantart_account_testing());
    h.ok("oauth_disconnect", json!({"provider_id": "deviantart"}));
    let raw = h
        .bridge
        .next_event(std::time::Duration::from_secs(2))
        .expect("account event queued");
    let v: Value = serde_json::from_str(&raw).unwrap();
    assert_eq!(v["account_changed"]["provider_id"], "deviantart");
    assert!(v["account_changed"]["token_revision"].as_u64().unwrap() >= 1);
}

#[test]
fn closed_gates_offer_no_account_either() {
    let h = Harness::new();
    assert_eq!(h.ok("list_account_providers", json!({})), json!([]));
    assert_eq!(
        h.err_kind("oauth_status", json!({"provider_id": "deviantart"})),
        "NotFound"
    );
}

#[test]
fn hidden_tags_round_trip_and_reach_the_feed() {
    let h = Harness::new();
    assert_eq!(h.ok("hidden_tags_list", json!({})), json!([]));
    let added = h.ok(
        "hidden_tag_add",
        json!({"draft": {"name": "  Long  Hair ", "provider_id": null}}),
    );
    assert_eq!(added["name"], "Long Hair");
    assert_eq!(added["normalized"], "long hair");
    assert_eq!(added["enabled"], true);
    assert_eq!(
        h.err_kind(
            "hidden_tag_add",
            json!({"draft": {"name": "long hair", "provider_id": null}})
        ),
        "AlreadyExists"
    );
    let id = added["id"].clone();
    let edited = h.ok(
        "hidden_tag_update",
        json!({"id": id, "draft": {"name": "model", "provider_id": "wallhaven", "enabled": true}}),
    );
    assert_eq!(edited["provider_id"], "wallhaven");
    // The Wallhaven feed reports the hidden tag as excluded by the provider.
    let page = first_page(&h);
    assert_eq!(page["exclusions"]["mode"], "Native");
    assert_eq!(page["exclusions"]["active"], 1);
    let removed = h.ok("hidden_tag_delete", json!({"id": id}));
    assert_eq!(removed["normalized"], "model");
    assert!(first_page(&h)["exclusions"].is_null());
    h.ok(
        "hidden_tag_add",
        json!({"draft": {"name": "a", "provider_id": null}}),
    );
    assert_eq!(h.ok("hidden_tags_clear", json!({})), 1);
}
