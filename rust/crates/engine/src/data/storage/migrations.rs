//! Forward-only schema migrations driven by `PRAGMA user_version`.
//!
//! `MIGRATIONS[i]` brings the database from version `i` to `i + 1`. Each runs in its own
//! immediate transaction together with the `user_version` bump, so a failure leaves the database
//! unchanged. Never edit or reorder a shipped entry; append a new file.

use rusqlite::{Connection, TransactionBehavior};

use crate::domain::error::{CoreError, CoreResult};

pub const MIGRATIONS: &[&str] = &[
    include_str!("migrations/0001_initial.sql"),
    include_str!("migrations/0002_v0_2_0.sql"),
    include_str!("migrations/0003_v0_3_0.sql"),
    include_str!("migrations/0004_v0_4_0.sql"),
    include_str!("migrations/0005_v0_5_0.sql"),
    include_str!("migrations/0006_v0_7_0.sql"),
];

/// Schema version this build creates and understands.
pub fn latest_version() -> u32 {
    MIGRATIONS.len() as u32
}

pub fn current_version(conn: &Connection) -> CoreResult<u32> {
    let v: i64 = conn.query_row("PRAGMA user_version", [], |r| r.get(0))?;
    u32::try_from(v).map_err(|_| CoreError::database("invalid user_version"))
}

/// Applies every pending migration. A database newer than this build is refused untouched.
pub fn run(conn: &mut Connection) -> CoreResult<()> {
    let current = current_version(conn)?;
    if current > latest_version() {
        return Err(CoreError::database(format!(
            "schema too new: database is v{current}, app supports v{}",
            latest_version()
        )));
    }
    for (index, sql) in MIGRATIONS.iter().enumerate().skip(current as usize) {
        let target = index as u32 + 1;
        let tx = conn.transaction_with_behavior(TransactionBehavior::Immediate)?;
        tx.execute_batch(sql)
            .map_err(|e| CoreError::database(format!("migration {target} failed: {e}")))?;
        tx.pragma_update(None, "user_version", target)?;
        let violations: i64 =
            tx.query_row("SELECT count(*) FROM pragma_foreign_key_check", [], |r| {
                r.get(0)
            })?;
        if violations != 0 {
            return Err(CoreError::database(format!(
                "migration {target} left foreign key violations"
            )));
        }
        tx.commit()?;
    }
    Ok(())
}
