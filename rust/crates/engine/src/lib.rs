//! Engine: domain model and services. No Flutter or FRB dependency; testable on the host.
//!
//! Layers: `domain` (data, rules, ports) <- `application` (services) <- `data` (providers,
//! SQLite) and `infrastructure` (HTTP, cache); `runtime` is the composition root.
#![forbid(unsafe_code)]

pub mod application;
pub mod data;
pub mod domain;
pub mod infrastructure;
pub mod runtime;

pub use domain::error::{CoreError, CoreResult};
pub use runtime::{Core, CoreConfig};
