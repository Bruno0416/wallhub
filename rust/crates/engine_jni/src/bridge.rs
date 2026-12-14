//! Process-level bridge: owns the core, the request registry and the event queue.
//!
//! `Bridge::call` blocks the calling thread (Kotlin `Dispatchers.IO`) and never blocks the engine
//! runtime: the work runs as a spawned task whose abort handle is registered under the request id.

use std::collections::HashMap;
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::path::PathBuf;
use std::sync::Arc;
use std::time::Duration;

use engine::domain::model::{CoreInfo, OAuthClientConfig};
use engine::{Core, CoreConfig};
use serde::Deserialize;
use serde_json::Value;

use crate::dispatch::dispatch;
use crate::envelope::{BridgeError, envelope_string};
use crate::events::{DEFAULT_CAPACITY, EventQueue};
use crate::registry::Registry;

/// Configuration sent by the app to `nativeInit`.
#[derive(Debug, Clone, Deserialize)]
pub struct InitConfig {
    pub data_dir: String,
    pub cache_dir: String,
    /// HTTP User-Agent, built by the app from its product configuration.
    pub user_agent: String,
    /// Fixture server base URLs by provider id. Ignored in release builds.
    #[serde(default)]
    pub debug_base_urls: HashMap<String, String>,
    /// DeviantArt registration and licence gate (`project.toml` `[deviantart]`).
    #[serde(default)]
    pub deviantart: OAuthClientConfig,
}

pub struct Bridge {
    core: Arc<Core>,
    registry: Registry,
    events: Arc<EventQueue>,
}

impl Bridge {
    /// Builds the core and installs the download event sink.
    pub fn init(config: InitConfig) -> Result<Self, BridgeError> {
        let overrides = if cfg!(debug_assertions) {
            config.debug_base_urls
        } else {
            HashMap::new()
        };
        let core = Core::init(CoreConfig {
            data_dir: PathBuf::from(config.data_dir),
            cache_dir: PathBuf::from(config.cache_dir),
            user_agent: config.user_agent,
            base_url_overrides: overrides,
            deviantart: config.deviantart,
        })?;
        Ok(Self::with_core(core))
    }

    pub fn with_core(core: Arc<Core>) -> Self {
        let events = Arc::new(EventQueue::new(DEFAULT_CAPACITY));
        let sink = events.clone();
        core.downloads
            .set_event_sink(Arc::new(move |e| sink.push_download(&e)));
        let accounts = events.clone();
        core.set_account_sink(Arc::new(move |e| accounts.push_account(&e)));
        Self {
            core,
            registry: Registry::default(),
            events,
        }
    }

    pub fn core(&self) -> &Arc<Core> {
        &self.core
    }

    pub fn info(&self) -> CoreInfo {
        self.core.info.clone()
    }

    pub fn registry(&self) -> &Registry {
        &self.registry
    }

    /// Runs `method` and returns the serialised envelope. Never panics, never logs payloads.
    pub fn call(&self, request_id: u64, method: &str, payload_json: &str) -> String {
        let result = catch_unwind(AssertUnwindSafe(|| {
            self.call_inner(request_id, method, payload_json)
        }))
        .unwrap_or_else(|_| Err(BridgeError::unexpected()));
        envelope_string(result)
    }

    fn call_inner(
        &self,
        request_id: u64,
        method: &str,
        payload_json: &str,
    ) -> Result<Value, BridgeError> {
        let payload: Value = if payload_json.trim().is_empty() {
            Value::Null
        } else {
            serde_json::from_str(payload_json).map_err(|_| BridgeError::invalid_input())?
        };
        let handle = self.core.handle();
        let (tx, rx) = std::sync::mpsc::channel();
        let core = self.core.clone();
        let method = method.to_owned();
        let task = handle.spawn(async move { dispatch(&core, &method, payload).await });
        self.registry.register(request_id, task.abort_handle());
        // The monitor converts every task outcome (value, abort, panic) into a message, so the
        // caller never needs a runtime context to wait.
        handle.spawn(async move {
            let outcome = match task.await {
                Ok(r) => r,
                Err(e) if e.is_cancelled() => Err(BridgeError::cancelled()),
                Err(_) => Err(BridgeError::unexpected()),
            };
            let _ = tx.send(outcome);
        });
        let outcome = rx.recv().unwrap_or_else(|_| Err(BridgeError::unexpected()));
        self.registry.finish(request_id);
        outcome
    }

    /// Aborts the request; its `call` returns a `Cancelled` envelope.
    pub fn cancel(&self, request_id: u64) {
        self.registry.cancel(request_id);
    }

    /// Blocks up to `timeout` for the next serialised event.
    pub fn next_event(&self, timeout: Duration) -> Option<String> {
        self.events.next(timeout)
    }
}

/// Parses the `nativeInit` config and builds the bridge, or the error envelope to return.
pub fn init_from_json(config_json: &str) -> Result<Bridge, BridgeError> {
    let config: InitConfig =
        serde_json::from_str(config_json).map_err(|_| BridgeError::invalid_input())?;
    catch_unwind(AssertUnwindSafe(|| Bridge::init(config)))
        .unwrap_or_else(|_| Err(BridgeError::unexpected()))
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::time::Instant;

    fn bridge() -> (Bridge, tempfile::TempDir) {
        let dir = tempfile::tempdir().unwrap();
        let b = Bridge::init(InitConfig {
            data_dir: dir.path().join("data").display().to_string(),
            cache_dir: dir.path().join("cache").display().to_string(),
            user_agent: "test/0".into(),
            debug_base_urls: HashMap::new(),
            deviantart: OAuthClientConfig::default(),
        })
        .unwrap();
        (b, dir)
    }

    #[test]
    fn a_panicking_method_becomes_unexpected_and_the_bridge_survives() {
        let (b, _d) = bridge();
        assert_eq!(
            b.call(1, "__test_panic", "{}"),
            r#"{"err":{"kind":"Unexpected","retry_after_ms":null}}"#
        );
        assert!(b.call(2, "get_preferences", "{}").starts_with(r#"{"ok":"#));
        assert_eq!(b.registry().in_flight(), 0);
    }

    #[test]
    fn cancel_before_and_during_a_call() {
        let (b, _d) = bridge();
        let b = Arc::new(b);
        let b2 = b.clone();
        let t = Instant::now();
        let call = std::thread::spawn(move || b2.call(7, "__test_sleep", "{}"));
        std::thread::sleep(Duration::from_millis(100));
        b.cancel(7);
        assert_eq!(
            call.join().unwrap(),
            r#"{"err":{"kind":"Cancelled","retry_after_ms":null}}"#
        );
        assert!(t.elapsed() < Duration::from_secs(5));
        // Cancel that arrives before the call registers.
        b.cancel(8);
        assert!(b.call(8, "__test_sleep", "{}").contains("Cancelled"));
    }

    #[test]
    fn malformed_payload_and_unknown_method_are_invalid_input() {
        let (b, _d) = bridge();
        let invalid = r#"{"err":{"kind":"InvalidInput","retry_after_ms":null}}"#;
        assert_eq!(b.call(1, "nope", "{}"), invalid);
        assert_eq!(b.call(2, "get_preferences", "{not json"), invalid);
        assert_eq!(b.call(3, "folder_create", "{}"), invalid);
        assert_eq!(b.call(4, "get_preferences", "[1]"), invalid);
    }

    #[test]
    fn init_is_rejected_for_bad_config() {
        assert!(init_from_json("{}").is_err());
    }
}
