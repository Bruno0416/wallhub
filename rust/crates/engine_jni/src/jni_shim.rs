//! JNI entry points for `io.github.bruno0416.app.core.bridge.NativeEngine`.
//!
//! This is the only module allowed to contain unsafe code: the `jni_mangle` attribute exports the
//! functions with `#[unsafe(export_name = ...)]`. No other unsafe block exists in the crate, and
//! each entry point is a thin adapter: decode Java strings, call [`Bridge`], encode the result.
//! Panics are caught inside [`Bridge`] (`Unexpected`) and again by `with_env` as a last resort.

use std::sync::{Mutex, OnceLock};
use std::time::Duration;

use jni::errors::ThrowRuntimeExAndDefault;
use jni::objects::{JObject, JString};
use jni::{EnvUnowned, jni_mangle};
use serde_json::json;

use crate::bridge::{Bridge, init_from_json};
use crate::envelope::{BridgeError, envelope_string};

static BRIDGE: OnceLock<Bridge> = OnceLock::new();
static INIT_LOCK: Mutex<()> = Mutex::new(());

fn init_envelope(config_json: &str) -> String {
    let _guard = INIT_LOCK.lock().unwrap_or_else(|p| p.into_inner());
    if let Some(bridge) = BRIDGE.get() {
        return info_envelope(bridge);
    }
    match init_from_json(config_json) {
        Ok(bridge) => {
            let out = info_envelope(&bridge);
            let _ = BRIDGE.set(bridge); // cannot fail: guarded by INIT_LOCK and checked above
            out
        }
        Err(e) => envelope_string(Err(e)),
    }
}

fn info_envelope(bridge: &Bridge) -> String {
    envelope_string(Ok(json!(bridge.info())))
}

fn call_envelope(request_id: i64, method: &str, payload_json: &str) -> String {
    match BRIDGE.get() {
        Some(b) => b.call(request_id as u64, method, payload_json),
        None => envelope_string(Err(BridgeError::unexpected())),
    }
}

#[jni_mangle("io.github.bruno0416.app.core.bridge.NativeEngine")]
pub fn native_init<'local>(
    mut unowned: EnvUnowned<'local>,
    _this: JObject<'local>,
    config_json: JString<'local>,
) -> JString<'local> {
    unowned
        .with_env(|env| -> jni::errors::Result<JString<'local>> {
            let config = config_json.try_to_string(env)?;
            env.new_string(init_envelope(&config))
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

#[jni_mangle("io.github.bruno0416.app.core.bridge.NativeEngine")]
pub fn native_call<'local>(
    mut unowned: EnvUnowned<'local>,
    _this: JObject<'local>,
    request_id: i64,
    method: JString<'local>,
    payload_json: JString<'local>,
) -> JString<'local> {
    unowned
        .with_env(|env| -> jni::errors::Result<JString<'local>> {
            let method = method.try_to_string(env)?;
            let payload = payload_json.try_to_string(env)?;
            env.new_string(call_envelope(request_id, &method, &payload))
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

#[jni_mangle("io.github.bruno0416.app.core.bridge.NativeEngine")]
pub fn native_cancel<'local>(
    mut unowned: EnvUnowned<'local>,
    _this: JObject<'local>,
    request_id: i64,
) {
    unowned
        .with_env(|_env| -> jni::errors::Result<()> {
            if let Some(b) = BRIDGE.get() {
                b.cancel(request_id as u64);
            }
            Ok(())
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}

#[jni_mangle("io.github.bruno0416.app.core.bridge.NativeEngine")]
pub fn native_next_event<'local>(
    mut unowned: EnvUnowned<'local>,
    _this: JObject<'local>,
    timeout_ms: i64,
) -> JString<'local> {
    unowned
        .with_env(|env| -> jni::errors::Result<JString<'local>> {
            let timeout = Duration::from_millis(timeout_ms.max(0) as u64);
            match BRIDGE.get().and_then(|b| b.next_event(timeout)) {
                Some(json) => env.new_string(json),
                None => Ok(JString::null()),
            }
        })
        .resolve::<ThrowRuntimeExAndDefault>()
}
