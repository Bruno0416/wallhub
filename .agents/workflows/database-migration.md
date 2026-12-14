# Database migration

1. Describe the change in `docs/data/schema.md` and `docs/data/migrations.md` (new version number,
   reason, data transformation, rollback/compat notes).
2. Add a new numbered migration in `engine::data::storage::migrations` (never edit an applied
   migration). Forward-only, inside one transaction, sets `PRAGMA user_version`.
3. Data-preserving: copy-transform-swap for table rebuilds; keep foreign keys valid
   (`PRAGMA foreign_key_check` must be empty after migration).
4. Tests: open a fixture DB at the previous version, migrate, assert data and integrity; also test
   fresh install produces the same schema as upgrade (schema dump comparison).
5. Performance: migrations on 10k favorites / 100k cached rows complete within the budget in
   `docs/architecture/performance.md`.
6. Crash safety: an interrupted migration leaves the DB at the previous version (transaction).
7. PR with `feat(storage): …` or `feat(storage)!:` when it breaks downgrade.
