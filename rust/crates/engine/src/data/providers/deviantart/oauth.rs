//! OAuth 2.1 Authorization Code + PKCE (S256) for a public client: authorize URL, callback
//! validation, token exchange, refresh, expiry and revocation (docs/providers/deviantart.md,
//! ADR-0027).
//!
//! Secrets (verifier, state, tokens, code) are held as `Redacted` values in memory only. They
//! travel only in POST bodies to the token and revocation endpoints and, for the access token, in
//! the `Authorization` header of API requests built by the provider. They never appear in URLs
//! (except `state`, which the browser must carry), logs, errors or SQLite.

use std::collections::HashMap;
use std::sync::{Arc, Mutex, MutexGuard, OnceLock};

use serde::Deserialize;
use tokio_util::sync::CancellationToken;
use url::Url;

use super::pkce;
use crate::domain::error::{CoreError, CoreResult, Redacted};
use crate::domain::model::{
    AccountChanged, ErrorKind, OAuthPendingFlow, OAuthStart, OAuthState, OAuthStatus, OAuthTokens,
};
use crate::infrastructure::net::{ApiResponse, HttpClient};

/// Milliseconds since the Unix epoch; injectable so expiry is testable without waiting.
pub type Clock = Arc<dyn Fn() -> i64 + Send + Sync>;

pub fn system_clock() -> Clock {
    Arc::new(|| {
        std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_millis() as i64)
            .unwrap_or(0)
    })
}

/// Receives [`AccountChanged`] events (the bridge puts them on the event queue).
pub type AccountSink = Arc<dyn Fn(AccountChanged) + Send + Sync>;

/// Shared slot for the [`AccountSink`], installed once by the host after the providers exist.
/// Events raised before installation are dropped (nothing can be stored before the app runs).
#[derive(Clone, Default)]
pub struct AccountNotifier(Arc<OnceLock<AccountSink>>);

impl AccountNotifier {
    /// Installs the sink; false when one was already installed.
    pub fn install(&self, sink: AccountSink) -> bool {
        self.0.set(sink).is_ok()
    }

    fn notify(&self, event: AccountChanged) {
        if let Some(sink) = self.0.get() {
            sink(event);
        }
    }
}

/// A browser flow not finished within this time is dropped (user closed the tab).
pub const PENDING_TTL_MS: i64 = 10 * 60 * 1000;
/// An access token is refreshed this long before its declared expiry.
pub const EXPIRY_SKEW_MS: i64 = 60 * 1000;
/// Bounds applied to `expires_in` (seconds) so a bad value cannot disable refreshing.
const MIN_EXPIRES_IN: i64 = 60;
const MAX_EXPIRES_IN: i64 = 24 * 3600;
const DEFAULT_EXPIRES_IN: i64 = 3600;
const MAX_TOKEN_LEN: usize = 4096;

/// Where the flow talks to. Production: `https://www.deviantart.com/oauth2/{authorize,token,revoke}`.
#[derive(Debug, Clone)]
pub struct OAuthEndpoints {
    pub authorize: Url,
    pub token: Url,
    pub revoke: Url,
}

/// Public-client registration and the scope requested.
#[derive(Debug, Clone)]
pub struct OAuthClient {
    pub client_id: String,
    /// Exact redirect URI (whitelisted by the owner); sent verbatim and compared exactly.
    pub redirect_uri: String,
    pub scope: &'static str,
}

struct Pending {
    state: Redacted<String>,
    verifier: Redacted<String>,
    expires_at_ms: i64,
}

#[derive(Clone)]
struct TokenSet {
    access: Redacted<String>,
    refresh: Option<Redacted<String>>,
    expires_at_ms: i64,
    scope: String,
}

#[derive(Default)]
struct AuthState {
    pending: Option<Pending>,
    tokens: Option<TokenSet>,
    username: Option<String>,
    reconnect_required: bool,
    revision: u64,
    /// `state` of the last flow that ended (completed, refused or cancelled): a stored copy of
    /// it must never be restored and replayed.
    ended_state: Option<Redacted<String>>,
    /// Changes whenever the grant is dropped or replaced from outside a token request
    /// (disconnect, restore, unusable grant). A token response that arrives after such a change
    /// belongs to a grant the user no longer has and is discarded, never stored.
    epoch: u64,
}

/// In-memory OAuth session of one provider: at most one pending browser flow and one token pair.
pub struct AuthSession {
    provider_id: &'static str,
    http: HttpClient,
    client: OAuthClient,
    redirect: Url,
    endpoints: OAuthEndpoints,
    clock: Clock,
    state: Mutex<AuthState>,
    /// Serialises refreshes so concurrent requests share one token call.
    refresh_gate: tokio::sync::Mutex<()>,
    notifier: AccountNotifier,
}

#[derive(Deserialize)]
struct TokenResponse {
    access_token: Option<String>,
    token_type: Option<String>,
    expires_in: Option<i64>,
    refresh_token: Option<String>,
    scope: Option<String>,
}

#[derive(Deserialize)]
struct OAuthErrorBody {
    error: Option<String>,
}

impl AuthSession {
    /// `client.redirect_uri` must be an absolute URI without query or fragment.
    pub fn new(
        provider_id: &'static str,
        http: HttpClient,
        client: OAuthClient,
        endpoints: OAuthEndpoints,
        clock: Clock,
    ) -> CoreResult<Self> {
        let redirect = Url::parse(client.redirect_uri.trim())
            .map_err(|_| CoreError::new(ErrorKind::InvalidInput, "malformed redirect uri"))?;
        if redirect.query().is_some() || redirect.fragment().is_some() {
            return Err(CoreError::new(
                ErrorKind::InvalidInput,
                "redirect uri must not carry a query or fragment",
            ));
        }
        if client.client_id.trim().is_empty() {
            return Err(CoreError::new(ErrorKind::InvalidInput, "empty client id"));
        }
        Ok(Self {
            provider_id,
            http,
            client,
            redirect,
            endpoints,
            clock,
            state: Mutex::new(AuthState::default()),
            refresh_gate: tokio::sync::Mutex::new(()),
            notifier: AccountNotifier::default(),
        })
    }

    /// Routes grant changes to `notifier` (see [`AccountChanged`]).
    pub fn set_notifier(&mut self, notifier: AccountNotifier) {
        self.notifier = notifier;
    }

    /// Tells the app the grant changed so it stores it at once. Call without holding the lock.
    fn changed(&self) {
        let token_revision = self.lock().revision;
        self.notifier.notify(AccountChanged {
            provider_id: self.provider_id.to_string(),
            token_revision,
        });
    }

    fn lock(&self) -> MutexGuard<'_, AuthState> {
        self.state.lock().unwrap_or_else(|p| p.into_inner())
    }

    fn now(&self) -> i64 {
        (self.clock)()
    }

    /// Starts a flow, replacing any pending one (single pending flow per provider).
    pub fn start(&self) -> CoreResult<OAuthStart> {
        let verifier = pkce::new_verifier()?;
        let state = pkce::new_state()?;
        let mut url = self.endpoints.authorize.clone();
        url.query_pairs_mut()
            .append_pair("response_type", "code")
            .append_pair("client_id", self.client.client_id.trim())
            .append_pair("redirect_uri", self.redirect.as_str())
            .append_pair("scope", self.client.scope)
            .append_pair("state", state.expose())
            .append_pair("code_challenge", &pkce::challenge_s256(verifier.expose()))
            .append_pair("code_challenge_method", "S256");
        let expires_at_ms = self.now() + PENDING_TTL_MS;
        self.lock().pending = Some(Pending {
            state,
            verifier,
            expires_at_ms,
        });
        tracing::info!(provider = self.provider_id, "oauth flow started");
        Ok(OAuthStart {
            authorize_url: url.to_string(),
            expires_at_ms,
        })
    }

    /// Drops the pending flow (user closed the browser).
    pub fn cancel_pending(&self) {
        let mut st = self.lock();
        if let Some(p) = st.pending.take() {
            st.ended_state = Some(p.state);
        }
    }

    /// Validates the redirect and exchanges the code. On success the session is connected.
    ///
    /// Errors: `InvalidInput` for a URI that is not our redirect or carries a wrong `state`
    /// (the pending flow is kept, so a forged callback cannot end the real one);
    /// `AuthenticationRequired` when no flow is pending (expired) or the provider refused;
    /// `Cancelled` when the user denied access; `InvalidResponse` when the code is missing.
    pub async fn complete(&self, callback: &str, cancel: &CancellationToken) -> CoreResult<()> {
        let params = self.callback_params(callback)?;
        let pending = {
            let mut st = self.lock();
            let now = self.now();
            if st.pending.as_ref().is_some_and(|p| p.expires_at_ms <= now) {
                st.pending = None;
            }
            let Some(p) = st.pending.as_ref() else {
                return Err(CoreError::new(
                    ErrorKind::AuthenticationRequired,
                    "no pending authorization",
                ));
            };
            let state_ok = params
                .get("state")
                .is_some_and(|s| pkce::constant_time_eq(s, p.state.expose()));
            if let Some(error) = params.get("error") {
                // The provider ended the flow. Its error response carries our state (RFC 6749
                // §4.1.2.1): a forged error without it, or with a wrong one, keeps the flow alive.
                if !state_ok {
                    return Err(CoreError::new(ErrorKind::InvalidInput, "state mismatch"));
                }
                st.ended_state = st.pending.take().map(|p| p.state);
                let code = sanitize(error);
                tracing::info!(provider = self.provider_id, error = %code, "oauth flow refused");
                return Err(if code == "access_denied" {
                    CoreError::new(ErrorKind::Cancelled, "user denied access")
                } else {
                    CoreError::new(
                        ErrorKind::AuthenticationRequired,
                        format!("authorization error {code}"),
                    )
                });
            }
            if !state_ok {
                return Err(CoreError::new(ErrorKind::InvalidInput, "state mismatch"));
            }
            // A code is single-use: the flow ends here whatever the exchange returns.
            let pending = st.pending.take().ok_or_else(|| {
                CoreError::unexpected("pending authorization vanished under the lock")
            })?;
            st.ended_state = Some(pending.state.clone());
            (pending, st.epoch)
        };
        let (pending, epoch) = pending;
        let code = match params.get("code").map(|c| c.trim()) {
            Some(c) if !c.is_empty() && c.len() <= MAX_TOKEN_LEN => Redacted::new(c.to_string()),
            _ => {
                return Err(CoreError::new(
                    ErrorKind::InvalidResponse,
                    "authorization code missing",
                ));
            }
        };
        let form = [
            (
                "grant_type",
                &Redacted::new("authorization_code".to_string()),
            ),
            (
                "client_id",
                &Redacted::new(self.client.client_id.trim().to_string()),
            ),
            ("redirect_uri", &Redacted::new(self.redirect.to_string())),
            ("code", &code),
            ("code_verifier", &pending.verifier),
        ];
        let resp = self
            .http
            .post_form(&self.endpoints.token, &form, cancel)
            .await?;
        let tokens = self.parse_token_response(&resp, None)?;
        // Disconnected (or restored) while the code was exchanged: do not resurrect a grant.
        let late = {
            let mut st = self.lock();
            if st.epoch != epoch {
                Some(tokens)
            } else {
                st.tokens = Some(tokens);
                st.username = None;
                st.reconnect_required = false;
                st.revision += 1;
                None
            }
        };
        if let Some(tokens) = late {
            self.revoke_discarded(tokens, cancel).await;
            return Err(not_connected());
        }
        self.changed();
        tracing::info!(provider = self.provider_id, "oauth account connected");
        Ok(())
    }

    /// Query parameters of `callback` after checking it is exactly our redirect URI. Repeated
    /// `state`, `code` or `error` parameters are refused.
    fn callback_params(&self, callback: &str) -> CoreResult<HashMap<String, String>> {
        let url = Url::parse(callback.trim())
            .map_err(|_| CoreError::new(ErrorKind::InvalidInput, "malformed callback"))?;
        let mut base = url.clone();
        base.set_query(None);
        base.set_fragment(None);
        if !same_redirect(base.as_str(), self.redirect.as_str()) {
            return Err(CoreError::new(
                ErrorKind::InvalidInput,
                "callback does not match the redirect uri",
            ));
        }
        let mut params = HashMap::new();
        for (k, v) in url.query_pairs() {
            let k = k.into_owned();
            if matches!(k.as_str(), "state" | "code" | "error" | "iss")
                && params.insert(k, v.into_owned()).is_some()
            {
                return Err(CoreError::new(
                    ErrorKind::InvalidInput,
                    "repeated callback parameter",
                ));
            }
        }
        // RFC 9207: when the server names itself, it must be the server we sent the user to
        // (mix-up defence). DeviantArt sends `iss` on its redirects.
        if let Some(iss) = params.get("iss") {
            let expected = self.endpoints.authorize.origin().ascii_serialization();
            if iss.trim_end_matches('/') != expected {
                return Err(CoreError::new(ErrorKind::InvalidInput, "issuer mismatch"));
            }
        }
        Ok(params)
    }

    /// Maps a token endpoint answer. `previous_refresh` is kept when a refresh response omits a
    /// new refresh token.
    fn parse_token_response(
        &self,
        resp: &ApiResponse,
        previous_refresh: Option<Redacted<String>>,
    ) -> CoreResult<TokenSet> {
        if resp.status == 429 {
            let retry = resp
                .header("retry-after")
                .and_then(|v| v.trim().parse::<u64>().ok())
                .map(|s| s.saturating_mul(1000).min(15 * 60 * 1000));
            return Err(CoreError::new(ErrorKind::RateLimited, "token endpoint 429")
                .with_retry_after(retry));
        }
        if resp.status >= 500 {
            return Err(CoreError::new(
                ErrorKind::ConnectionFailure,
                format!("token endpoint http {}", resp.status),
            ));
        }
        if !(200..300).contains(&resp.status) {
            let code = serde_json::from_slice::<OAuthErrorBody>(&resp.body)
                .ok()
                .and_then(|b| b.error)
                .map(|e| sanitize(&e))
                .unwrap_or_default();
            return Err(CoreError::new(
                ErrorKind::AuthenticationRequired,
                format!("token endpoint http {} {code}", resp.status),
            ));
        }
        let body: TokenResponse = serde_json::from_slice(&resp.body)
            .map_err(|_| CoreError::new(ErrorKind::InvalidResponse, "token response"))?;
        let access = body
            .access_token
            .filter(|t| valid_token(t))
            .ok_or_else(|| CoreError::new(ErrorKind::InvalidResponse, "access token missing"))?;
        if !body
            .token_type
            .as_deref()
            .is_some_and(|t| t.eq_ignore_ascii_case("bearer"))
        {
            return Err(CoreError::new(
                ErrorKind::InvalidResponse,
                "token type is not bearer",
            ));
        }
        let expires_in = body
            .expires_in
            .unwrap_or(DEFAULT_EXPIRES_IN)
            .clamp(MIN_EXPIRES_IN, MAX_EXPIRES_IN);
        let refresh = body
            .refresh_token
            .filter(|t| valid_token(t))
            .map(Redacted::new)
            .or(previous_refresh);
        Ok(TokenSet {
            access: Redacted::new(access),
            refresh,
            expires_at_ms: self.now() + expires_in * 1000,
            scope: body.scope.unwrap_or_else(|| self.client.scope.to_string()),
        })
    }

    /// A usable access token, refreshed when it is about to expire. `AuthenticationRequired`
    /// when not connected or when the grant is no longer valid.
    pub async fn access_token(&self, cancel: &CancellationToken) -> CoreResult<Redacted<String>> {
        let current = self.lock().tokens.clone().ok_or_else(not_connected)?;
        if current.expires_at_ms - EXPIRY_SKEW_MS > self.now() {
            return Ok(current.access);
        }
        self.refresh(&current.access, false, cancel).await
    }

    /// The API rejected `rejected`: refresh once (unless another task already did).
    pub async fn token_rejected(
        &self,
        rejected: &Redacted<String>,
        cancel: &CancellationToken,
    ) -> CoreResult<Redacted<String>> {
        self.refresh(rejected, true, cancel).await
    }

    /// The grant was rejected even after a refresh: forget it, the user must connect again.
    pub fn grant_unusable(&self) {
        let dropped = {
            let mut st = self.lock();
            let dropped = st.tokens.take().is_some();
            if dropped {
                st.reconnect_required = true;
                st.revision += 1;
                st.epoch += 1;
            }
            dropped
        };
        if dropped {
            self.changed();
        }
    }

    async fn refresh(
        &self,
        stale: &Redacted<String>,
        force: bool,
        cancel: &CancellationToken,
    ) -> CoreResult<Redacted<String>> {
        let _gate = tokio::select! {
            _ = cancel.cancelled() => return Err(CoreError::cancelled()),
            g = self.refresh_gate.lock() => g,
        };
        let (current, epoch) = {
            let st = self.lock();
            (st.tokens.clone().ok_or_else(not_connected)?, st.epoch)
        };
        let replaced = current.access.expose() != stale.expose();
        let fresh = current.expires_at_ms - EXPIRY_SKEW_MS > self.now();
        if replaced && fresh {
            return Ok(current.access); // another request refreshed while we waited
        }
        if !force && fresh {
            return Ok(current.access);
        }
        let Some(refresh) = current.refresh.clone() else {
            self.grant_unusable();
            return Err(not_connected());
        };
        let form = [
            ("grant_type", &Redacted::new("refresh_token".to_string())),
            (
                "client_id",
                &Redacted::new(self.client.client_id.trim().to_string()),
            ),
            ("refresh_token", &refresh),
        ];
        let resp = self
            .http
            .post_form(&self.endpoints.token, &form, cancel)
            .await?;
        match self.parse_token_response(&resp, Some(refresh)) {
            Ok(tokens) => {
                let access = tokens.access.clone();
                // Disconnected while refreshing: the new pair must not bring the grant back.
                let late = {
                    let mut st = self.lock();
                    if st.epoch != epoch || st.tokens.is_none() {
                        Some(tokens)
                    } else {
                        st.tokens = Some(tokens);
                        st.revision += 1;
                        None
                    }
                };
                if let Some(tokens) = late {
                    self.revoke_discarded(tokens, cancel).await;
                    return Err(not_connected());
                }
                // Stored by the app now, not at the next background transition: a refresh
                // token is often single use, so the old stored pair may already be dead.
                self.changed();
                tracing::debug!(provider = self.provider_id, "oauth token refreshed");
                Ok(access)
            }
            Err(e) if e.kind == ErrorKind::AuthenticationRequired => {
                tracing::info!(provider = self.provider_id, "oauth refresh refused");
                if self.lock().epoch == epoch {
                    self.grant_unusable();
                }
                Err(e)
            }
            Err(e) => Err(e),
        }
    }

    /// Revokes the grant at the provider (best effort) and forgets it locally in every case.
    pub async fn disconnect(&self, cancel: &CancellationToken) {
        let tokens = {
            let mut st = self.lock();
            st.pending = None;
            st.reconnect_required = false;
            st.username = None;
            st.revision += 1;
            st.epoch += 1;
            st.tokens.take()
        };
        self.changed();
        let Some(tokens) = tokens else { return };
        let token = tokens.refresh.unwrap_or(tokens.access);
        match self
            .http
            .post_form(&self.endpoints.revoke, &[("token", &token)], cancel)
            .await
        {
            Ok(r) if (200..300).contains(&r.status) => {
                tracing::info!(provider = self.provider_id, "oauth grant revoked");
            }
            Ok(r) => tracing::warn!(
                provider = self.provider_id,
                status = r.status,
                "oauth revoke refused; local tokens dropped"
            ),
            Err(e) => tracing::warn!(
                provider = self.provider_id,
                kind = ?e.kind,
                "oauth revoke failed; local tokens dropped"
            ),
        }
    }

    pub fn set_username(&self, username: Option<String>) {
        let changed = {
            let mut st = self.lock();
            let changed = st.tokens.is_some() && st.username != username;
            if changed {
                st.username = username;
                st.revision += 1;
            }
            changed
        };
        if changed {
            self.changed();
        }
    }

    pub fn status(&self) -> OAuthStatus {
        let now = self.now();
        let mut st = self.lock();
        if st.pending.as_ref().is_some_and(|p| p.expires_at_ms <= now) {
            st.pending = None;
        }
        let state = if st.pending.is_some() {
            OAuthState::Pending
        } else if st.tokens.is_some() {
            OAuthState::Connected
        } else if st.reconnect_required {
            OAuthState::ReconnectRequired
        } else {
            OAuthState::Disconnected
        };
        OAuthStatus {
            provider_id: self.provider_id.to_string(),
            state,
            username: st.tokens.as_ref().and(st.username.clone()),
            token_revision: st.revision,
        }
    }

    pub fn is_connected(&self) -> bool {
        self.lock().tokens.is_some()
    }

    /// The pending browser flow, for the app's secure storage (survives process death).
    /// `None` when no unexpired flow is pending.
    pub fn export_pending(&self) -> Option<OAuthPendingFlow> {
        let now = self.now();
        let st = self.lock();
        st.pending
            .as_ref()
            .filter(|p| p.expires_at_ms > now)
            .map(|p| OAuthPendingFlow {
                state: p.state.expose().clone(),
                code_verifier: p.verifier.expose().clone(),
                expires_at_ms: p.expires_at_ms,
            })
    }

    /// Reloads a pending flow kept by the app after a process restart. Returns true when it was
    /// restored. An expired flow, a malformed one or an expiry further away than a fresh flow
    /// would have is refused (false); a flow already pending in memory is never replaced.
    pub fn restore_pending(&self, flow: OAuthPendingFlow) -> bool {
        let now = self.now();
        let well_formed = pkce::is_valid_verifier(&flow.code_verifier)
            && valid_token(&flow.state)
            && flow.expires_at_ms > now
            && flow.expires_at_ms <= now + PENDING_TTL_MS;
        if !well_formed {
            return false;
        }
        let mut st = self.lock();
        let ended = st
            .ended_state
            .as_ref()
            .is_some_and(|s| pkce::constant_time_eq(s.expose(), &flow.state));
        if st.pending.is_some() || ended {
            return false;
        }
        st.pending = Some(Pending {
            state: Redacted::new(flow.state),
            verifier: Redacted::new(flow.code_verifier),
            expires_at_ms: flow.expires_at_ms,
        });
        tracing::info!(provider = self.provider_id, "oauth pending flow restored");
        true
    }

    /// The token pair for the app's secure storage.
    pub fn export(&self) -> Option<OAuthTokens> {
        let st = self.lock();
        st.tokens.as_ref().map(|t| OAuthTokens {
            access_token: t.access.expose().clone(),
            refresh_token: t.refresh.as_ref().map(|r| r.expose().clone()),
            expires_at_ms: t.expires_at_ms,
            scope: t.scope.clone(),
            username: st.username.clone(),
        })
    }

    /// Loads the pair kept by the app (start-up), or clears it (`None`). No network.
    pub fn restore(&self, tokens: Option<OAuthTokens>) -> CoreResult<()> {
        let restored = match tokens {
            Some(t) => {
                if !valid_token(&t.access_token)
                    || t.refresh_token.as_deref().is_some_and(|r| !valid_token(r))
                {
                    return Err(CoreError::new(ErrorKind::InvalidInput, "malformed tokens"));
                }
                Some((
                    TokenSet {
                        access: Redacted::new(t.access_token),
                        refresh: t.refresh_token.map(Redacted::new),
                        expires_at_ms: t.expires_at_ms,
                        scope: t.scope,
                    },
                    t.username,
                ))
            }
            None => None,
        };
        let mut st = self.lock();
        match restored {
            Some((tokens, username)) => {
                st.tokens = Some(tokens);
                st.username = username;
            }
            None => {
                st.tokens = None;
                st.username = None;
            }
        }
        st.reconnect_required = false;
        st.revision += 1;
        st.epoch += 1;
        Ok(())
    }

    /// Best-effort revocation of a token pair that arrived for a grant already dropped.
    async fn revoke_discarded(&self, tokens: TokenSet, cancel: &CancellationToken) {
        let token = tokens.refresh.unwrap_or(tokens.access);
        match self
            .http
            .post_form(&self.endpoints.revoke, &[("token", &token)], cancel)
            .await
        {
            Ok(r) if (200..300).contains(&r.status) => {
                tracing::info!(provider = self.provider_id, "late oauth grant revoked");
            }
            _ => tracing::warn!(
                provider = self.provider_id,
                "late oauth grant discarded; revocation failed"
            ),
        }
    }
}

/// True when `callback` (without query) is the registered redirect `registered`. A private-use
/// redirect registered as `scheme:/path` (RFC 8252 7.1) comes back from DeviantArt re-serialised
/// as `scheme://path` (verified 2026-12-12): both spellings name the same URI. Anything else,
/// including another path, host or scheme, is refused.
fn same_redirect(callback: &str, registered: &str) -> bool {
    if callback == registered {
        return true;
    }
    match registered.split_once(":/") {
        Some((scheme, rest)) if !rest.starts_with('/') => callback == format!("{scheme}://{rest}"),
        _ => false,
    }
}

fn not_connected() -> CoreError {
    CoreError::new(ErrorKind::AuthenticationRequired, "account not connected")
}

/// Printable ASCII, bounded: anything else is not a token we send in a header.
fn valid_token(t: &str) -> bool {
    !t.is_empty() && t.len() <= MAX_TOKEN_LEN && t.bytes().all(|b| b.is_ascii_graphic())
}

/// Provider-controlled error codes kept in logs: short, `[a-z0-9_]` only.
pub(super) fn sanitize(code: &str) -> String {
    code.chars()
        .filter(|c| c.is_ascii_alphanumeric() || *c == '_')
        .take(40)
        .collect::<String>()
        .to_ascii_lowercase()
}

#[cfg(test)]
mod tests {
    use super::same_redirect;

    const REGISTERED: &str = "io.github.bruno0416.wallhub:/oauth/deviantart";

    #[test]
    fn the_double_slash_spelling_of_the_registered_redirect_is_the_same_uri() {
        assert!(same_redirect(REGISTERED, REGISTERED));
        assert!(same_redirect(
            "io.github.bruno0416.wallhub://oauth/deviantart",
            REGISTERED
        ));
        for other in [
            "io.github.bruno0416.wallhub:///oauth/deviantart",
            "io.github.bruno0416.wallhub://oauth/deviantart/",
            "io.github.bruno0416.wallhub://evil/oauth/deviantart",
            "io.github.bruno0416.wallhub.dev://oauth/deviantart",
            "io.github.bruno0416.wallhub:/oauth/other",
            "https://oauth/deviantart",
        ] {
            assert!(!same_redirect(other, REGISTERED), "{other}");
        }
    }
}
