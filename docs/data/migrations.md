# Migrations

How the SQLite schema evolves. Workflow for authors:
[`.agents/workflows/database-migration.md`](../../.agents/workflows/database-migration.md). Rules:
[`.agents/rules/rust.md`](../../.agents/rules/rust.md) §SQLite. Decision:
[ADR-0004](../architecture/decisions/0004-sqlite-rusqlite.md). Migrations 1 to 5 exist (see
[schema](schema.md#migration-1-as-implemented) and the history below).

## Mechanism

**As implemented:** `rusqlite_migration` is not a dependency. `storage/migrations.rs` holds a static
ordered `MIGRATIONS` list (`include_str!` of `storage/migrations/NNNN_*.sql`); each pending entry runs
in its own `BEGIN IMMEDIATE` transaction together with the `PRAGMA user_version` bump and a
`foreign_key_check`. A database with a higher `user_version` is refused untouched
(`DatabaseFailure`, "schema too new"). The paragraphs below describe the original design.

- Library: `rusqlite_migration` 2.9.0 (Apache-2.0) with `rusqlite` 0.44. It stores the applied count in
  SQLite's `user_version` pragma, applies pending migrations in order and atomically (docs:
  <https://docs.rs/rusqlite_migration/2.9.0/rusqlite_migration/>, accessed 2026-12-10). It requires that
  nothing else touches `user_version`; WallHub never does.
- Definition: SQL files `rust/crates/engine/src/data/storage/migrations/NNNN_<name>.sql`
  (`0001_initial.sql`, ...) embedded with `include_str!` into a `const`
  `Migrations::from_slice(&[M::up(...), ...])`. Version = number of migrations; version 1 is the
  [schema](schema.md) in this folder.
- Run at `init_core` on the writer connection, before any other query ([rust-core](../architecture/rust-core.md)).
  Pragmas (`journal_mode=WAL`, `foreign_keys=ON`, `busy_timeout`, `synchronous=NORMAL`) are applied at
  connection open, outside migrations ([integrity](integrity.md)).
- **Forward-only**: no `down` migrations are written. Recovery from a bad migration is "fix forward".
  An app older than the database (`user_version` greater than known migrations) refuses to open it
  (`StorageError::SchemaTooNew`) rather than guessing; the UI explains that the app must be updated.
- A failed migration leaves the database unchanged (transactional) and blocks startup with a recovery
  screen ([error-handling](../architecture/error-handling.md)).

## History

| Version | File | Change |
|---|---|---|
| 1 | `0001_initial.sql` | Initial schema (v0.1.0) |
| 2 | `0002_v0_2_0.sql` | Second provider, saved searches, per-provider sessions, checksum duplicate hints |
| 3 | `0003_v0_3_0.sql` | Per-item attribution and tone classes in snapshots, saved palettes |
| 4 | `0004_v0_4_0.sql` | v0.4.0 (D-0401): `UPDATE providers SET status = 'retired', enabled = 0 WHERE id = 'calyxos'`. Non-destructive: favourites, folder items, download records, history, saved searches and wallpaper snapshots that name `calyxos` stay (foreign keys `ON DELETE RESTRICT`); a database without CalyxOS rows is unaffected. Tested from a real v3 database with a CalyxOS favourite, a mixed folder, a download record and history (`tests/storage_v4.rs`), plus `foreign_key_check` and `integrity_check` |
| 5 | `0005_v0_5_0.sql` | v0.5.0 (D-0501): `UPDATE providers SET status = 'retired', enabled = 0 WHERE id IN ('nasa-svs', 'wallpapers-com', 'artpexels', 'nexwall')`. Non-destructive: favourites, folder items, download records, history, saved searches, sessions and wallpaper snapshots that name them stay (foreign keys `ON DELETE RESTRICT`); a database without those rows is unaffected. Regenerable caches (stored catalogue indexes `data_dir/catalogs/`, short-lived image copies) are removed by the engine outside the migration. Tested from a real v4 database with favourites, a mixed folder, download records, history, a saved search and a session of every retired provider (`tests/storage_v5.rs`: `retired_providers_library_survives_the_v5_upgrade`, `upgrade_without_retired_provider_rows_is_a_no_op`), plus `foreign_key_check` and `integrity_check` |

| 6 | `0006_v0_7_0.sql` | v0.7.0 ([ADR-0029](../architecture/decisions/0029-hidden-tags.md)): new table `hidden_tags` (STRICT, CHECK-constrained, unique per normalised name and scope) plus two indexes. Additive only: no existing row or column changes; preferences written before v0.7.0 read `hidden_tags_enabled` as on. Tested from a real v5 database with a favourite, a folder item, a preference and a saved search (`tests/storage_v6.rs`) |

Like every migration it raises `user_version`: a v0.3.x build refuses a database already opened by
v0.4.0 (`SchemaTooNew`); downgrades are not supported.

Regenerable data is removed outside migrations: the stored CalyxOS catalogue index
(`<data>/catalogs/calyxos.json`) is deleted at start-up by `CatalogService::remove_retired`.

## Rules for authors

1. Never edit or reorder a migration after it shipped in a release; add a new one.
2. One concern per migration; each is a transaction. Prefer additive changes (new table, new
   nullable column, new index).
3. Changes SQLite's `ALTER TABLE` cannot do (drop/alter constraints, change types) use the
   create-new-copy-drop-rename procedure from the SQLite documentation
   (<https://www.sqlite.org/lang_altertable.html>), ending with `PRAGMA foreign_key_check` which
   must return no rows (use the migration's foreign-key check option).
4. Data migrations are SQL where possible; Rust hooks only when SQL cannot express them, with their
   own test.
5. Breaking changes (dropping or renaming user data) need `feat!:` / `BREAKING CHANGE:`, an
   explanation in the PR, and an ADR if they reverse a decision ([general rules](../../.agents/rules/general.md)).
6. Cache-only tables (`cached_*`, `wallpaper_colors`) may be dropped and recreated freely; personal
   tables never lose data silently.
7. Update [schema](schema.md) in the same PR; the schema snapshot test fails otherwise.

## Tests (all required for every migration)

| Test | Purpose |
|---|---|
| `migrations.validate()` | Library check that the list is well formed |
| Fresh to latest | Apply all migrations to an empty DB; run `PRAGMA integrity_check` and `foreign_key_check` |
| Upgrade from each released version | Fixture databases `tests/fixtures/db/vN.sqlite` (generated by a script from the migration SQL of that release plus seed data) are upgraded to latest; row counts and key values are asserted |
| Fresh equals upgraded | `sqlite_master` of a fresh latest DB equals that of an upgraded old DB (normalised) |
| Schema snapshot | `sqlite_master` dump compared with committed `schema.snapshot.sql`; a diff must be reviewed |
| Too-new DB | A DB with a higher `user_version` returns `SchemaTooNew` and is not modified |
| Constraint tests | Unique identity, one active download, RESTRICT on referenced wallpapers, CASCADE on folders |

## Related

[schema](schema.md) · [integrity](integrity.md) · [`docs/engineering/testing-strategy.md`](../engineering/testing-strategy.md)
