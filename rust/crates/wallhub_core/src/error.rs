//! Core error type. Every module converts its failures into [`CoreError`], whose
//! [`ErrorKind`] is the stable contract with the UI. The `detail` text is for logs only: it must
//! already be redacted (no keys, no URLs with credentials, no user paths) and never reaches users.

use std::fmt;

pub use crate::model::ErrorKind;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct CoreError {
    pub kind: ErrorKind,
    /// Redacted, developer-facing context for logs.
    pub detail: String,
    /// Server-provided or computed wait before retrying (rate limiting), in milliseconds.
    pub retry_after_ms: Option<u64>,
}

impl CoreError {
    pub fn new(kind: ErrorKind, detail: impl Into<String>) -> Self {
        Self {
            kind,
            detail: detail.into(),
            retry_after_ms: None,
        }
    }

    pub fn with_retry_after(mut self, ms: Option<u64>) -> Self {
        self.retry_after_ms = ms;
        self
    }

    pub fn cancelled() -> Self {
        Self::new(ErrorKind::Cancelled, "cancelled")
    }

    pub fn database(detail: impl fmt::Display) -> Self {
        Self::new(ErrorKind::DatabaseFailure, detail.to_string())
    }

    pub fn storage(detail: impl fmt::Display) -> Self {
        Self::new(ErrorKind::StorageFailure, detail.to_string())
    }

    pub fn unexpected(detail: impl fmt::Display) -> Self {
        Self::new(ErrorKind::Unexpected, detail.to_string())
    }

    pub fn is_cancelled(&self) -> bool {
        self.kind == ErrorKind::Cancelled
    }
}

impl fmt::Display for CoreError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(f, "{:?}: {}", self.kind, self.detail)
    }
}

impl std::error::Error for CoreError {}

impl From<rusqlite::Error> for CoreError {
    fn from(e: rusqlite::Error) -> Self {
        CoreError::database(e)
    }
}

impl From<std::io::Error> for CoreError {
    fn from(e: std::io::Error) -> Self {
        // ENOSPC is surfaced as its own kind so the UI can explain it.
        if e.raw_os_error() == Some(28) || e.kind() == std::io::ErrorKind::StorageFull {
            return CoreError::new(ErrorKind::InsufficientSpace, "no space left on device");
        }
        CoreError::storage(e.kind())
    }
}

pub type CoreResult<T> = Result<T, CoreError>;

/// Wrapper that never prints its content. Use for API keys and other secrets.
#[derive(Clone, PartialEq, Eq)]
pub struct Redacted<T>(T);

impl<T> Redacted<T> {
    pub fn new(value: T) -> Self {
        Self(value)
    }

    /// Explicit access; call sites are the audit points for secret use.
    pub fn expose(&self) -> &T {
        &self.0
    }
}

impl<T> fmt::Debug for Redacted<T> {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str("[redacted]")
    }
}

impl<T> fmt::Display for Redacted<T> {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str("[redacted]")
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn redacted_never_prints_secret() {
        let r = Redacted::new("super-secret".to_string());
        assert_eq!(format!("{r:?} {r}"), "[redacted] [redacted]");
        assert_eq!(r.expose(), "super-secret");
    }

    #[test]
    fn enospc_maps_to_insufficient_space() {
        let e: CoreError = std::io::Error::from_raw_os_error(28).into();
        assert_eq!(e.kind, ErrorKind::InsufficientSpace);
    }
}
