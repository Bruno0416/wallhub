//! Error type and JSON envelope of the bridge. No internal text ever crosses.

use engine::CoreError;
use engine::domain::model::ErrorKind;
use serde::Serialize;
use serde_json::{Value, json};

/// Error crossing the bridge: a stable kind plus an optional retry hint.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct BridgeError {
    pub kind: ErrorKind,
    pub retry_after_ms: Option<u64>,
}

impl BridgeError {
    pub fn new(kind: ErrorKind) -> Self {
        Self {
            kind,
            retry_after_ms: None,
        }
    }

    pub fn cancelled() -> Self {
        Self::new(ErrorKind::Cancelled)
    }

    pub fn unexpected() -> Self {
        Self::new(ErrorKind::Unexpected)
    }

    pub fn invalid_input() -> Self {
        Self::new(ErrorKind::InvalidInput)
    }
}

impl From<CoreError> for BridgeError {
    fn from(e: CoreError) -> Self {
        if !e.is_cancelled() {
            tracing::debug!(kind = ?e.kind, detail = %e.detail, "core error");
        }
        Self {
            kind: e.kind,
            retry_after_ms: e.retry_after_ms,
        }
    }
}

impl std::fmt::Display for BridgeError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        write!(f, "{:?}", self.kind)
    }
}

impl std::error::Error for BridgeError {}

/// Envelope value of a call outcome.
pub fn envelope(result: Result<Value, BridgeError>) -> Value {
    match result {
        Ok(v) => json!({ "ok": v }),
        Err(e) => json!({ "err": e }),
    }
}

/// Serialised envelope of a call outcome.
pub fn envelope_string(result: Result<Value, BridgeError>) -> String {
    envelope(result).to_string()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn error_envelope_shape_is_exact() {
        let s = envelope_string(Err(BridgeError::cancelled()));
        assert_eq!(s, r#"{"err":{"kind":"Cancelled","retry_after_ms":null}}"#);
        let s = envelope_string(Err(BridgeError {
            kind: ErrorKind::RateLimited,
            retry_after_ms: Some(5000),
        }));
        assert_eq!(s, r#"{"err":{"kind":"RateLimited","retry_after_ms":5000}}"#);
    }

    #[test]
    fn ok_envelope_wraps_the_value() {
        assert_eq!(envelope_string(Ok(json!([1, 2]))), r#"{"ok":[1,2]}"#);
        assert_eq!(envelope_string(Ok(Value::Null)), r#"{"ok":null}"#);
    }

    #[test]
    fn core_error_loses_its_detail() {
        let e = CoreError::new(ErrorKind::RateLimited, "secret detail").with_retry_after(Some(1));
        let b: BridgeError = e.into();
        assert_eq!(b.retry_after_ms, Some(1));
        assert!(!b.to_string().contains("secret"));
    }
}
