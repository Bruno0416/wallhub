//! In-flight request registry: request id -> abort handle of the engine task.

use std::collections::{HashMap, HashSet};
use std::sync::Mutex;

use tokio::task::AbortHandle;

/// Ids cancelled before their call registered are remembered, up to this many.
const MAX_EARLY_CANCELS: usize = 1024;

#[derive(Default)]
struct State {
    running: HashMap<u64, AbortHandle>,
    /// `cancel(id)` that arrived before `register(id)` (Kotlin cancels from another thread).
    early: HashSet<u64>,
}

#[derive(Default)]
pub struct Registry {
    state: Mutex<State>,
}

impl Registry {
    fn lock(&self) -> std::sync::MutexGuard<'_, State> {
        self.state.lock().unwrap_or_else(|p| p.into_inner())
    }

    /// Stores the abort handle. When the id was already cancelled the task is aborted at once.
    pub fn register(&self, id: u64, handle: AbortHandle) {
        let mut s = self.lock();
        if s.early.remove(&id) {
            handle.abort();
        }
        s.running.insert(id, handle);
    }

    /// Forgets a finished request.
    pub fn finish(&self, id: u64) {
        self.lock().running.remove(&id);
    }

    /// Aborts the request, or remembers the id when it has not registered yet.
    pub fn cancel(&self, id: u64) {
        let mut s = self.lock();
        match s.running.get(&id) {
            Some(h) => h.abort(),
            None => {
                if s.early.len() >= MAX_EARLY_CANCELS {
                    s.early.clear();
                }
                s.early.insert(id);
            }
        }
    }

    pub fn in_flight(&self) -> usize {
        self.lock().running.len()
    }
}
