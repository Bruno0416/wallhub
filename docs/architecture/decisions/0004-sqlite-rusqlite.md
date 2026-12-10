# 0004. SQLite through rusqlite, owned by the Rust core

- **Status:** Accepted
- **Date:** 2026-12-10
- **Deciders:** owner / orchestrator
- **Related:** [data model](../../data/data-model.md), [schema](../../data/schema.md), [migrations](../../data/migrations.md), [integrity](../../data/integrity.md), NFR-RELIABILITY-004

## Context

The local library (favorites, folders, downloads, history, colours) is relational, small
(thousands to tens of thousands of rows), single-user and must survive process kills. Only the Rust
core may open the database (AGENTS.md). Versions checked on crates.io, 2026-12-10: `rusqlite`
0.44.0 (MIT, MSRV 1.89, feature `bundled` compiles SQLite with the NDK clang), `rusqlite_migration`
2.9.0 (Apache-2.0, uses `user_version`), `sqlx` 0.9.1, `refinery` 0.10.0. Android's system SQLite is
not reachable from Rust.

## Decision

- Use `rusqlite` 0.44 with `bundled`, one writer connection plus a small reader pool, every call in
  `spawn_blocking`; pragmas `WAL`, `synchronous=NORMAL`, `foreign_keys=ON`, `busy_timeout`.
- Schema evolves through `rusqlite_migration` 2.x: forward-only SQL migrations, `user_version`,
  tested from every released version ([migrations](../../data/migrations.md)).
- Only `wallhub_core::storage` executes SQL; static statements with bound parameters.
- No image BLOBs and no secrets in the database.
- Times are `INTEGER` epoch milliseconds; `STRICT` tables with `CHECK` constraints.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| `sqlx` | Async and compile-time-checked queries are not needed for a small local DB; heavier build and macros; its pool adds complexity on mobile |
| `diesel` | ORM and schema DSL overhead without need; slower to cross-compile |
| Dart-side `drift`/`sqflite`/`sqlite3` | Violates "only Rust opens SQLite"; splits transactions across the bridge |
| `refinery` for migrations | Heavier (MSRV 1.92, more dependencies) than the `user_version` approach |
| Embedded KV stores (`redb`, `sled`) | No relational constraints, no ad-hoc queries for library filters |
| Realm/ObjectBox | Extra native runtimes, licensing and platform coupling |
| System SQLite via JNI | Needs JNI and varies by device version |

## Consequences

- Positive: relational integrity (FKs, unique identity), simple testing with in-memory DBs, fast
  open (no migration table), no device SQLite variance.
- Negative / costs: `bundled` increases build time and APK size slightly; `rusqlite` is
  synchronous so all access is wrapped in the blocking pool; a library that relies on `user_version`
  breaks if anything else changes it (rule: never).
- Follow-ups: take the current 0.44 patch release at adoption (0.44.0 was released the day of
  research); decide on library export/import ([open questions](../../project/open-questions.md)).
