//! Error crossing the bridge: a stable kind plus an optional retry hint. No internal text.

use engine::CoreError;
pub use engine::domain::model::ErrorKind;

#[derive(Debug, Clone)]
pub struct BridgeError {
    pub kind: ErrorKind,
    pub retry_after_ms: Option<u64>,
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

pub type BridgeResult<T> = Result<T, BridgeError>;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn maps_kind_and_retry_without_detail() {
        let e =
            CoreError::new(ErrorKind::RateLimited, "secret detail").with_retry_after(Some(5000));
        let b: BridgeError = e.into();
        assert_eq!(b.kind, ErrorKind::RateLimited);
        assert_eq!(b.retry_after_ms, Some(5000));
        assert!(!b.to_string().contains("secret"));
    }
}
