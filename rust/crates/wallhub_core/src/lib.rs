//! WallHub core: domain model and services. No Flutter or FRB dependency; testable on the host.
#![forbid(unsafe_code)]

pub mod cache;
pub mod colors;
pub mod downloads;
pub mod error;
pub mod fit;
pub mod library;
pub mod model;
pub mod net;
pub mod pagination;
pub mod providers;
pub mod runtime;
pub mod storage;

pub use error::{CoreError, CoreResult};
pub use runtime::{Core, CoreConfig};
