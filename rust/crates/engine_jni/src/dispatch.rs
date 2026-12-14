//! Method dispatch: `(method, JSON payload)` -> engine call -> JSON value.
//!
//! Method names are the snake_case names of the former FRB API; payload keys are the Rust
//! parameter names. A missing key is read as `null`, so optional parameters may be omitted.
//! Pure Rust: runs on the host in tests, on the engine runtime in the app.

use std::sync::Arc;

use engine::Core;
use engine::domain::model::ProviderInfo;
use serde::Serialize;
use serde::de::DeserializeOwned;
use serde_json::Value;

use crate::envelope::BridgeError;

type Out = Result<Value, BridgeError>;

/// Every method accepted by [`dispatch`], in documentation order.
pub const METHODS: &[&str] = &[
    "set_credential",
    "validate_credential",
    "get_preferences",
    "set_preferences",
    "get_provider_settings",
    "set_provider_settings",
    "feed_open",
    "feed_next_page",
    "feed_close",
    "favorite_set",
    "favorite_keys",
    "favorites_list",
    "folders_list",
    "folder_create",
    "folder_rename",
    "folder_delete",
    "folder_items",
    "folder_add",
    "folder_remove",
    "folders_containing",
    "history_add",
    "history_list",
    "history_delete",
    "history_clear",
    "download_start",
    "download_cancel",
    "download_retry",
    "downloads_list",
    "download_find",
    "downloads_pending_commits",
    "download_commit_done",
    "download_commit_failed",
    "download_mark_missing",
    "download_remove_record",
    "list_providers",
    "wallpaper_detail",
    "image_file",
    "cache_stats",
    "cache_clear",
    "color_parse_hex",
    "color_format_hex",
    "color_nearest",
    "fit_evaluate",
    "tag_suggestions",
    "provider_quota",
    "provider_quota_refresh",
    "wallpaper_palette",
    "library_duplicates",
    "saved_searches_list",
    "saved_search_save",
    "saved_search_delete",
    "provider_session_get",
    "provider_session_set",
    "provider_names",
    "saved_palettes_list",
    "saved_palette_save",
    "saved_palette_delete",
    "hidden_tags_list",
    "hidden_tag_add",
    "hidden_tag_update",
    "hidden_tag_delete",
    "hidden_tags_clear",
    "oauth_start",
    "oauth_complete",
    "oauth_status",
    "oauth_cancel",
    "oauth_disconnect",
    "oauth_tokens",
    "oauth_restore",
    "oauth_pending",
    "oauth_restore_pending",
    "list_account_providers",
];

/// Reads parameter `key` of the payload. Absent keys read as `null` (valid for `Option`).
fn arg<T: DeserializeOwned>(payload: &Value, key: &str) -> Result<T, BridgeError> {
    let v = payload.get(key).unwrap_or(&Value::Null);
    T::deserialize(v).map_err(|_| BridgeError::invalid_input())
}

fn ok<T: Serialize>(value: T) -> Out {
    serde_json::to_value(value).map_err(|_| BridgeError::unexpected())
}

/// Runs one bridge method. Cancel-safe: dropping the future cancels the engine work.
pub async fn dispatch(core: &Arc<Core>, method: &str, payload: Value) -> Out {
    let c = core.as_ref();
    let p = &payload;
    if !(payload.is_object() || payload.is_null()) {
        return Err(BridgeError::invalid_input());
    }
    match method {
        // core.rs
        "set_credential" => {
            let provider_id: String = arg(p, "provider_id")?;
            c.set_credential(&provider_id, arg(p, "secret")?);
            ok(())
        }
        "validate_credential" => {
            let provider: String = arg(p, "provider_id")?;
            let secret: String = arg(p, "secret")?;
            ok(c.providers
                .get(&provider)?
                .validate_credential(&secret)
                .await?)
        }
        "get_preferences" => ok(c.library.preferences().await?),
        "set_preferences" => ok(c.library.set_preferences(arg(p, "preferences")?).await?),
        "get_provider_settings" => ok(c.library.provider_settings(arg(p, "provider_id")?).await?),
        "set_provider_settings" => ok(c.library.set_provider_settings(arg(p, "settings")?).await?),

        // feed.rs
        "feed_open" => {
            let provider_id: String = arg(p, "provider_id")?;
            let context: String = arg(p, "context")?;
            let query = arg(p, "query")?;
            // Reserved before the (out-of-order) storage read: a later open always wins.
            let ticket = c.feeds.reserve_open(&provider_id, &context);
            let exclusions = c.library.exclusions_for(provider_id.clone()).await?;
            ok(c.feeds
                .open_reserved(ticket, &provider_id, &context, query, exclusions)?)
        }
        "feed_next_page" => ok(c
            .feeds
            .next_page(arg(p, "feed_id")?, arg(p, "generation")?)
            .await?),
        "feed_close" => {
            c.feeds.close(arg(p, "feed_id")?);
            ok(())
        }

        // library.rs
        "favorite_set" => ok(c
            .library
            .set_favorite(arg(p, "summary")?, arg(p, "favorite")?)
            .await?),
        "favorite_keys" => ok(c.library.favorite_keys().await?),
        "favorites_list" => ok(c
            .library
            .favorites(arg(p, "sort")?, arg(p, "offset")?, arg(p, "limit")?)
            .await?),
        "folders_list" => ok(c.library.folders().await?),
        "folder_create" => ok(c.library.create_folder(arg(p, "name")?).await?),
        "folder_rename" => ok(c
            .library
            .rename_folder(arg(p, "folder_id")?, arg(p, "name")?)
            .await?),
        "folder_delete" => ok(c.library.delete_folder(arg(p, "folder_id")?).await?),
        "folder_items" => ok(c
            .library
            .folder_items(
                arg(p, "folder_id")?,
                arg(p, "sort")?,
                arg(p, "offset")?,
                arg(p, "limit")?,
            )
            .await?),
        "folder_add" => ok(c
            .library
            .add_to_folder(arg(p, "folder_id")?, arg(p, "summary")?)
            .await?),
        "folder_remove" => ok(c
            .library
            .remove_from_folder(arg(p, "folder_id")?, arg(p, "key")?)
            .await?),
        "folders_containing" => ok(c.library.folders_containing(arg(p, "key")?).await?),
        "history_add" => ok(c
            .library
            .add_history(arg(p, "provider_id")?, arg(p, "text")?)
            .await?),
        "history_list" => ok(c
            .library
            .history(arg(p, "provider_id")?, arg(p, "limit")?)
            .await?),
        "history_delete" => ok(c.library.delete_history(arg(p, "id")?).await?),
        "history_clear" => ok(c.library.clear_history().await?),

        // downloads.rs (the event stream is `nativeNextEvent`)
        "download_start" => ok(c.downloads.start(arg(p, "summary")?).await?),
        "download_cancel" => ok(c.downloads.cancel(arg(p, "download_id")?).await?),
        "download_retry" => ok(c.downloads.retry(arg(p, "download_id")?).await?),
        "downloads_list" => ok(c.downloads.list().await?),
        "download_find" => ok(c.downloads.find(arg(p, "key")?).await?),
        "downloads_pending_commits" => ok(c.downloads.pending_commits().await?),
        "download_commit_done" => ok(c
            .downloads
            .commit_done(arg(p, "download_id")?, arg(p, "content_uri")?)
            .await?),
        "download_commit_failed" => ok(c
            .downloads
            .commit_failed(arg(p, "download_id")?, arg(p, "kind")?)
            .await?),
        "download_mark_missing" => ok(c.downloads.mark_missing(arg(p, "download_id")?).await?),
        "download_remove_record" => ok(c.downloads.remove_record(arg(p, "download_id")?).await?),

        // providers.rs
        "list_providers" => ok(c
            .providers
            .descriptors()
            .into_iter()
            .map(|d| ProviderInfo {
                has_credential: c.credentials.has(&d.id)
                    || c.providers.get(&d.id).is_ok_and(|p| p.has_account()),
                descriptor: d,
            })
            .collect::<Vec<_>>()),
        "wallpaper_detail" => {
            let provider_id: String = arg(p, "provider_id")?;
            let external_id: String = arg(p, "external_id")?;
            if engine::data::providers::retired::retired(&provider_id).is_some() {
                // A retired provider has no API any more: the saved snapshot is the detail.
                let key = engine::domain::model::WallpaperKey {
                    provider_id,
                    external_id,
                };
                return ok(c.library.saved_detail(key).await?);
            }
            let token = engine::data::providers::CancelToken::new();
            ok(c.providers
                .get(&provider_id)?
                .detail(&external_id, &token)
                .await?)
        }
        "image_file" => {
            let provider_id: String = arg(p, "provider_id")?;
            let url: String = arg(p, "url")?;
            ok(c.images.fetch(&provider_id, &url, arg(p, "kind")?).await?)
        }
        "tag_suggestions" => {
            let provider_id: String = arg(p, "provider_id")?;
            let term: String = arg(p, "term")?;
            let catalog: Option<engine::domain::model::Catalog> = arg(p, "catalog")?;
            let token = engine::data::providers::CancelToken::new();
            ok(c.providers
                .get(&provider_id)?
                .tag_suggestions(&term, catalog, &token)
                .await?)
        }
        "provider_quota" => {
            let provider_id: String = arg(p, "provider_id")?;
            ok(c.providers.get(&provider_id)?.quota_status())
        }
        "provider_quota_refresh" => {
            let provider_id: String = arg(p, "provider_id")?;
            let token = engine::data::providers::CancelToken::new();
            ok(c.providers.get(&provider_id)?.refresh_quota(&token).await?)
        }
        "wallpaper_palette" => {
            let summary: engine::domain::model::WallpaperSummary = arg(p, "summary")?;
            let token = engine::data::providers::CancelToken::new();
            ok(c.palette.palette(&summary, &token).await?)
        }
        "library_duplicates" => ok(c.library.duplicates(arg(p, "summary")?).await?),
        "saved_searches_list" => ok(c.library.saved_searches(arg(p, "provider_id")?).await?),
        "saved_search_save" => {
            let provider_id: String = arg(p, "provider_id")?;
            c.providers.get(&provider_id)?;
            ok(c.library
                .save_search(provider_id, arg(p, "name")?, arg(p, "query")?)
                .await?)
        }
        "saved_search_delete" => ok(c.library.delete_saved_search(arg(p, "id")?).await?),
        "provider_session_get" => ok(c.library.provider_session(arg(p, "provider_id")?).await?),
        "provider_session_set" => {
            let session: engine::domain::model::ProviderSession = arg(p, "session")?;
            c.providers.get(&session.provider_id)?;
            ok(c.library.set_provider_session(session).await?)
        }
        "provider_names" => ok(c.providers.display_names()),
        "saved_palettes_list" => ok(c.library.saved_palettes().await?),
        "saved_palette_save" => ok(c
            .library
            .save_palette(arg(p, "id")?, arg(p, "name")?, arg(p, "colors")?)
            .await?),
        "saved_palette_delete" => ok(c.library.delete_palette(arg(p, "id")?).await?),
        "hidden_tags_list" => ok(c.library.hidden_tags().await?),
        "hidden_tag_add" => ok(c.library.add_hidden_tag(arg(p, "draft")?).await?),
        "hidden_tag_update" => ok(c
            .library
            .update_hidden_tag(arg(p, "id")?, arg(p, "draft")?)
            .await?),
        "hidden_tag_delete" => ok(c.library.delete_hidden_tag(arg(p, "id")?).await?),
        "hidden_tags_clear" => ok(c.library.clear_hidden_tags().await?),
        // Account connection (OAuth providers). Tokens cross only in `oauth_tokens` (to the
        // app's Keystore-backed storage) and `oauth_restore` (back at start-up); never logged.
        "oauth_start" => {
            let provider_id: String = arg(p, "provider_id")?;
            ok(c.providers.account(&provider_id)?.oauth_start()?)
        }
        "oauth_complete" => {
            let provider_id: String = arg(p, "provider_id")?;
            let callback_uri: String = arg(p, "callback_uri")?;
            let token = engine::data::providers::CancelToken::new();
            let provider = c.providers.account(&provider_id)?;
            let status = provider.oauth_complete(&callback_uri, &token).await?;
            c.feeds.invalidate_provider(&provider_id);
            ok(status)
        }
        "oauth_status" => {
            let provider_id: String = arg(p, "provider_id")?;
            ok(c.providers.account(&provider_id)?.oauth_status()?)
        }
        "oauth_cancel" => {
            let provider_id: String = arg(p, "provider_id")?;
            ok(c.providers.account(&provider_id)?.oauth_cancel()?)
        }
        "oauth_disconnect" => {
            let provider_id: String = arg(p, "provider_id")?;
            let token = engine::data::providers::CancelToken::new();
            let status = c
                .providers
                .account(&provider_id)?
                .oauth_disconnect(&token)
                .await?;
            c.feeds.invalidate_provider(&provider_id);
            ok(status)
        }
        "oauth_tokens" => {
            let provider_id: String = arg(p, "provider_id")?;
            ok(c.providers.account(&provider_id)?.oauth_tokens()?)
        }
        "oauth_restore" => {
            let provider_id: String = arg(p, "provider_id")?;
            let tokens: Option<engine::domain::model::OAuthTokens> = arg(p, "tokens")?;
            let status = c.providers.account(&provider_id)?.oauth_restore(tokens)?;
            c.feeds.invalidate_provider(&provider_id);
            ok(status)
        }
        // A pending browser flow crosses only to the app's Keystore-backed storage and back.
        "oauth_pending" => {
            let provider_id: String = arg(p, "provider_id")?;
            ok(c.providers.account(&provider_id)?.oauth_pending()?)
        }
        "oauth_restore_pending" => {
            let provider_id: String = arg(p, "provider_id")?;
            let flow: engine::domain::model::OAuthPendingFlow = arg(p, "flow")?;
            ok(c.providers
                .account(&provider_id)?
                .oauth_restore_pending(flow)?)
        }
        "list_account_providers" => ok(c
            .providers
            .account_descriptors()
            .into_iter()
            .map(
                |(descriptor, content_enabled)| engine::domain::model::AccountProviderInfo {
                    descriptor,
                    content_enabled,
                },
            )
            .collect::<Vec<_>>()),
        "cache_stats" => ok(c.images.stats().await?),
        "cache_clear" => ok(c.images.clear().await?),

        // tools.rs
        "color_parse_hex" => {
            let input: String = arg(p, "input")?;
            ok(engine::domain::colors::parse_hex(&input))
        }
        "color_format_hex" => ok(engine::domain::colors::format_hex(arg(p, "rgb")?)),
        "color_nearest" => {
            let palette: Vec<u32> = arg(p, "palette")?;
            ok(engine::domain::colors::nearest(&palette, arg(p, "rgb")?))
        }
        "fit_evaluate" => ok(engine::domain::fit::evaluate(
            arg(p, "image_width")?,
            arg(p, "image_height")?,
            arg(p, "screen")?,
        )),

        #[cfg(test)]
        "__test_panic" => panic!("deliberate test panic"),
        #[cfg(test)]
        "__test_sleep" => {
            tokio::time::sleep(std::time::Duration::from_secs(30)).await;
            ok(())
        }

        _ => Err(BridgeError::invalid_input()),
    }
}
