//! Bounded pull queue of serialised engine events (download progress).
//!
//! The engine pushes from its runtime; Kotlin drains with a blocking call that has a timeout.
//! When full, the oldest `Progress` event is dropped first (progress is superseded by the next
//! one); state changes and commit requests are only dropped when the queue holds nothing else.

use std::collections::VecDeque;
use std::sync::{Condvar, Mutex};
use std::time::Duration;

use engine::domain::model::{AccountChanged, DownloadEvent, DownloadEventKind};

/// Default capacity of the queue.
pub const DEFAULT_CAPACITY: usize = 512;

struct Entry {
    droppable: bool,
    json: String,
}

pub struct EventQueue {
    capacity: usize,
    items: Mutex<VecDeque<Entry>>,
    ready: Condvar,
}

impl EventQueue {
    pub fn new(capacity: usize) -> Self {
        Self {
            capacity: capacity.max(1),
            items: Mutex::new(VecDeque::new()),
            ready: Condvar::new(),
        }
    }

    /// Serialises and enqueues a download event.
    pub fn push_download(&self, event: &DownloadEvent) {
        match serde_json::to_string(event) {
            Ok(json) => self.push(json, event.kind == DownloadEventKind::Progress),
            Err(_) => tracing::warn!("download event not serialisable"),
        }
    }

    /// Serialises and enqueues an account change as `{"account_changed": {...}}` (never
    /// dropped before progress events: a missed one would leave a stale grant in storage).
    pub fn push_account(&self, event: &AccountChanged) {
        match serde_json::to_string(&serde_json::json!({ "account_changed": event })) {
            Ok(json) => self.push(json, false),
            Err(_) => tracing::warn!("account event not serialisable"),
        }
    }

    pub fn push(&self, json: String, droppable: bool) {
        let mut q = self.items.lock().unwrap_or_else(|p| p.into_inner());
        if q.len() >= self.capacity {
            match q.iter().position(|e| e.droppable) {
                Some(i) => {
                    q.remove(i);
                }
                None => {
                    q.pop_front();
                }
            }
        }
        q.push_back(Entry { droppable, json });
        drop(q);
        self.ready.notify_one();
    }

    /// Blocks up to `timeout` for the next event; `None` on timeout.
    pub fn next(&self, timeout: Duration) -> Option<String> {
        let mut q = self.items.lock().unwrap_or_else(|p| p.into_inner());
        if let Some(e) = q.pop_front() {
            return Some(e.json);
        }
        let (mut q, _) = self
            .ready
            .wait_timeout_while(q, timeout, |q| q.is_empty())
            .unwrap_or_else(|p| p.into_inner());
        q.pop_front().map(|e| e.json)
    }

    pub fn len(&self) -> usize {
        self.items.lock().unwrap_or_else(|p| p.into_inner()).len()
    }

    pub fn is_empty(&self) -> bool {
        self.len() == 0
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::Arc;
    use std::time::Instant;

    #[test]
    fn times_out_when_empty() {
        let q = EventQueue::new(4);
        let t = Instant::now();
        assert_eq!(q.next(Duration::from_millis(40)), None);
        assert!(t.elapsed() >= Duration::from_millis(35));
    }

    #[test]
    fn delivers_in_order_and_wakes_a_waiter() {
        let q = Arc::new(EventQueue::new(4));
        let q2 = q.clone();
        let waiter = std::thread::spawn(move || q2.next(Duration::from_secs(5)));
        std::thread::sleep(Duration::from_millis(30));
        q.push("a".into(), false);
        q.push("b".into(), false);
        assert_eq!(waiter.join().unwrap().as_deref(), Some("a"));
        assert_eq!(q.next(Duration::ZERO).as_deref(), Some("b"));
        assert!(q.is_empty());
    }

    #[test]
    fn overflow_drops_progress_before_state_changes() {
        let q = EventQueue::new(3);
        q.push("changed".into(), false);
        q.push("p1".into(), true);
        q.push("p2".into(), true);
        q.push("commit".into(), false);
        let drained: Vec<_> = std::iter::from_fn(|| q.next(Duration::ZERO)).collect();
        assert_eq!(drained, ["changed", "p2", "commit"]);
        let q = EventQueue::new(2);
        for s in ["x", "y", "z"] {
            q.push(s.into(), false);
        }
        let drained: Vec<_> = std::iter::from_fn(|| q.next(Duration::ZERO)).collect();
        assert_eq!(drained, ["y", "z"]);
    }
}
