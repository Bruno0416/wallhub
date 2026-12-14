# Data integrity

How SQLite is configured and used so the library survives crashes, process kills and concurrent
access. Rules: [`.agents/rules/rust.md`](../../.agents/rules/rust.md) §SQLite. Planned for v0.1.0.

## Connections and pragmas

| Item | Setting | Reason |
|---|---|---|
| Connections | 1 writer (`Mutex<Connection>`) + 3 readers, all in `spawn_blocking` | WAL allows concurrent readers with one writer |
| `journal_mode` | `WAL` | Durable and concurrent; persists in the file |
| `synchronous` | `NORMAL` | In WAL mode a power loss can lose the last transactions but never corrupts the database; acceptable for a wallpaper library (downloads rows are also reconciled at startup) |
| `foreign_keys` | `ON` on **every** connection (it is per connection) | Enforces [schema](schema.md) relations |
| `busy_timeout` | 5000 ms | Writers wait instead of failing on brief contention |
| `journal_size_limit` | 16 MiB | Keeps the WAL file from growing unbounded |
| `wal_autocheckpoint` | default (1000 pages); `PRAGMA wal_checkpoint(PASSIVE)` after the collector | Controls WAL size |
| `cache_size` | -4096 (4 MiB) per connection | Bounded memory |
| `trusted_schema` | `OFF`; no extension loading | Hardening |

The bundled SQLite comes from `libsqlite3-sys` compiled with the NDK clang, so behaviour does not
depend on the device's system SQLite.

## Transactions

- Every multi-statement change is one transaction opened with `BEGIN IMMEDIATE` (takes the write
  lock up front, no mid-transaction `SQLITE_BUSY` upgrade surprises). Transactions are short and never
  span an `.await` or network call.
- Invariants kept by a single transaction:
  - favorite add: upsert `wallpapers` + insert `favorites`;
  - folder add/reorder: all `position` updates together;
  - page cache write: upsert `wallpapers` + `cached_queries` + `cached_query_items`;
  - download completion: update `downloads` (status, `content_uri`, hash) + dedup link;
  - history insert: upsert row + trim to the cap.
- All SQL is static text with bound parameters; user text never reaches SQL via formatting.

## Crash and kill recovery

- Android may kill the process at any time. WAL recovery runs automatically on the next open; an
  interrupted transaction is rolled back, a committed one is intact.
- Startup reconciliation (after migrations): `downloads` rows in `running|committing` become
  `failed(interrupted)` unless the adapter proves the file exists (`committing`), orphan `.part` and
  `.tmp` files are deleted ([downloads](../architecture/downloads.md)).
- Integrity check: `PRAGMA quick_check` runs in the background at most once every 7 days and
  whenever the previous session did not record a clean shutdown (a hint, not a guarantee). A failure
  surfaces `StorageError::Corrupt`.
- Corruption response: the damaged file is renamed `library.db.corrupt-<timestamp>` (kept for
  support and manual recovery, not deleted), a fresh database is created, the user is told that the
  library could not be restored, and logs are exportable. Export/import of the library is not in
  v0.1.0; this is the main data-loss exposure and is tracked in
  [open questions](../project/open-questions.md).
- Disk full (`SQLITE_FULL`) maps to `StorageError::DiskFull`; writes fail cleanly, reads continue,
  caches are shrunk ([cache](../architecture/cache.md#4-invalidation)).

## Concurrency rules

- Only `engine::data::storage` executes SQL ([module boundaries](../architecture/module-boundaries.md)).
- Readers never hold a connection across `.await`; connection checkout is a bounded semaphore.
- Writers do bounded work (batches of at most 500 rows for bulk operations) so interactive writes
  such as "add favorite" stay under the busy timeout.
- No application-level locks on top of SQLite for correctness; uniqueness is by constraints
  (identity unique, one active download partial unique index), so races surface as constraint errors
  mapped to idempotent success or a typed error.

## Cache cleanup consistency

Cache tables can be deleted at any time without harming personal data because personal tables only
reference `wallpapers`, never cache tables. The collector deletes in the order given in
[retention](retention.md#collector), relying on `RESTRICT` to prove it never removes referenced
wallpapers: a foreign-key failure is a logged bug, not data loss.

## Tests

Fault tests with a fixture DB: kill the process (spawned test binary) in the middle of a write
transaction and reopen; concurrent writers and readers stress; FK violation tests; collector tests
asserting referenced rows survive; disk-full simulation via a tiny `max_page_count` pragma.

## Related

[migrations](migrations.md) · [retention](retention.md) · [schema](schema.md)
