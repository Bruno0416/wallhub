//! Paginated feeds. State (items, cursor, seed, dedup, generation) lives in Rust.

use engine::domain::model::{FeedHandle, FeedPage, SearchQuery};

use super::core::{core, with_core};
use super::error::BridgeResult;

/// Opens or replaces the feed of `(provider_id, context)`; `context` separates independent
/// screens of one provider (e.g. `explore`, `colours`).
pub fn feed_open(
    provider_id: String,
    context: String,
    query: SearchQuery,
) -> BridgeResult<FeedHandle> {
    Ok(core()?.feeds.open(&provider_id, &context, query)?)
}

/// Next page of a feed. Fails with `Cancelled` when `generation` is no longer current.
pub async fn feed_next_page(feed_id: u64, generation: u64) -> BridgeResult<FeedPage> {
    with_core(|c| async move { c.feeds.next_page(feed_id, generation).await }).await
}

pub fn feed_close(feed_id: u64) -> BridgeResult<()> {
    core()?.feeds.close(feed_id);
    Ok(())
}
