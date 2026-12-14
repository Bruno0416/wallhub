//! In-memory request budget of the Alpha Coders key, fed by response headers and `query-count`.

use std::sync::Mutex;
use std::time::{SystemTime, UNIX_EPOCH};

use super::dto::PROVIDER_ID;
use crate::domain::model::QuotaStatus;
use crate::infrastructure::net::ApiResponse;

const DAY_MS: i64 = 86_400_000;

pub fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn header_u32(resp: &ApiResponse, names: &[&str]) -> Option<u32> {
    names
        .iter()
        .find_map(|n| resp.header(n))
        .and_then(|v| v.trim().parse::<u32>().ok())
}

/// Budget values present in `resp`, as `(minute_limit, minute_remaining, day_limit, day_remaining)`.
///
/// Header names are not documented beyond "`X-RateLimit-Limit` and remaining headers"
/// (docs/providers/alpha-coders.md). Assumption: the unscoped `x-ratelimit-limit` and
/// `x-ratelimit-remaining` describe the per-minute window (the one a 429 enforces); explicit
/// `-minute` / `-day` variants (either name order) take precedence. `query-count` is the
/// authoritative source and overwrites whatever headers inferred.
pub fn from_headers(resp: &ApiResponse) -> [Option<u32>; 4] {
    [
        header_u32(
            resp,
            &[
                "x-ratelimit-limit-minute",
                "x-ratelimit-minute-limit",
                "x-ratelimit-limit",
            ],
        ),
        header_u32(
            resp,
            &[
                "x-ratelimit-remaining-minute",
                "x-ratelimit-minute-remaining",
                "x-ratelimit-remaining",
            ],
        ),
        header_u32(resp, &["x-ratelimit-limit-day", "x-ratelimit-day-limit"]),
        header_u32(
            resp,
            &["x-ratelimit-remaining-day", "x-ratelimit-day-remaining"],
        ),
    ]
}

#[derive(Debug, Default)]
struct Inner {
    status: Option<QuotaStatus>,
    /// When the day fields were last written. Tracked apart from `observed_at`, which any
    /// minute-only header merge refreshes: a day value is only trusted on the UTC day it was seen.
    day_observed_at: i64,
}

impl Inner {
    fn day_is_current(&self) -> bool {
        self.day_observed_at.div_euclid(DAY_MS) == now_ms().div_euclid(DAY_MS)
    }

    /// Forgets day values observed on an earlier UTC day.
    fn drop_stale_day(&mut self) {
        if !self.day_is_current()
            && let Some(s) = self.status.as_mut()
        {
            s.day_remaining = None;
        }
    }

    fn status_mut(&mut self) -> &mut QuotaStatus {
        self.status.get_or_insert_with(|| QuotaStatus {
            provider_id: PROVIDER_ID.to_string(),
            minute_limit: None,
            minute_remaining: None,
            day_limit: None,
            day_remaining: None,
            max_page: None,
            tier: None,
            observed_at: 0,
        })
    }
}

#[derive(Debug, Default)]
pub struct QuotaTracker {
    inner: Mutex<Inner>,
}

impl QuotaTracker {
    fn guard(&self) -> std::sync::MutexGuard<'_, Inner> {
        self.inner.lock().unwrap_or_else(|p| p.into_inner())
    }

    /// The snapshot; a day budget from an earlier UTC day is reported as unknown.
    pub fn snapshot(&self) -> Option<QuotaStatus> {
        let mut g = self.guard();
        g.drop_stale_day();
        g.status.clone()
    }

    /// Replaces the snapshot (`query-count`, which carries the day budget).
    pub fn set(&self, status: QuotaStatus) {
        let mut g = self.guard();
        g.day_observed_at = now_ms();
        g.status = Some(status);
    }

    /// Forgets everything (the credential changed).
    pub fn reset(&self) {
        *self.guard() = Inner::default();
    }

    /// Applies `f` to the minute-level fields (snapshot created empty when absent).
    pub fn update(&self, f: impl FnOnce(&mut QuotaStatus)) {
        let mut g = self.guard();
        g.drop_stale_day();
        let status = g.status_mut();
        f(status);
        status.observed_at = now_ms();
    }

    /// Like [`update`](Self::update) for closures that write day fields: restamps the day.
    pub fn update_day(&self, f: impl FnOnce(&mut QuotaStatus)) {
        let mut g = self.guard();
        g.drop_stale_day();
        f(g.status_mut());
        let now = now_ms();
        g.day_observed_at = now;
        g.status_mut().observed_at = now;
    }

    /// Marks the daily budget spent for the current UTC day.
    pub fn mark_day_spent(&self) {
        self.update_day(|s| s.day_remaining = Some(0));
    }

    /// Merges the headers of `resp` when it carries any budget value.
    pub fn observe(&self, resp: &ApiResponse) {
        let [min_limit, min_rem, day_limit, day_rem] = from_headers(resp);
        if [min_limit, min_rem, day_limit, day_rem]
            .iter()
            .all(Option::is_none)
        {
            return;
        }
        let merge = |s: &mut QuotaStatus| {
            s.minute_limit = min_limit.or(s.minute_limit);
            s.minute_remaining = min_rem.or(s.minute_remaining);
            s.day_limit = day_limit.or(s.day_limit);
            s.day_remaining = day_rem.or(s.day_remaining);
        };
        if day_limit.is_some() || day_rem.is_some() {
            self.update_day(merge);
        } else {
            self.update(merge);
        }
    }

    /// True when the daily budget was seen empty on the current UTC day.
    pub fn day_exhausted(&self) -> bool {
        let g = self.guard();
        g.day_is_current()
            && g.status
                .as_ref()
                .is_some_and(|s| s.day_remaining == Some(0))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn minute_only() -> ApiResponse {
        ApiResponse {
            status: 200,
            body: Vec::new(),
            headers: vec![("x-ratelimit-remaining".into(), "20".into())],
        }
    }

    #[test]
    fn yesterdays_empty_day_is_not_revived_by_a_minute_only_merge() {
        let t = QuotaTracker::default();
        t.mark_day_spent();
        assert!(t.day_exhausted());
        // The empty day budget was seen yesterday.
        t.guard().day_observed_at = now_ms() - DAY_MS - 1;
        assert!(!t.day_exhausted());
        t.observe(&minute_only());
        assert!(!t.day_exhausted(), "minute merge must not restamp the day");
        let s = t.snapshot().unwrap();
        assert_eq!((s.day_remaining, s.minute_remaining), (None, Some(20)));
    }

    #[test]
    fn todays_empty_day_survives_minute_merges() {
        let t = QuotaTracker::default();
        t.mark_day_spent();
        t.observe(&minute_only());
        assert!(t.day_exhausted());
    }
}
