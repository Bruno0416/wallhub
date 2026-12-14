//! Kotlin-facing bridge over `engine`.
//!
//! Contract (ADR-0024): four JNI entry points exchange JSON strings. Every call returns an
//! envelope, `{"ok": <value>}` or `{"err": {"kind": <ErrorKind>, "retry_after_ms": <u64|null>}}`.
//!
//! Layers: [`dispatch`] (method name + JSON payload -> engine call, pure Rust), [`bridge`]
//! (request registry, cancellation, event queue, init), `jni_shim` (the only unsafe code).
#![deny(unsafe_code)]

pub mod bridge;
pub mod dispatch;
pub mod envelope;
pub mod events;
pub mod registry;

#[allow(unsafe_code)] // JNI export symbols; see the module docs.
mod jni_shim;
