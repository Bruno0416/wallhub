# Definition of done

- [ ] Acceptance criteria met and demonstrated (test output, screenshots, run links).
- [ ] Required tests added per `rules/testing.md`; all suites for touched layers pass locally.
- [ ] Format and lint clean (`cargo fmt/clippy`, `dart format`, `flutter analyze`,
      `scripts/ci/run_infra_checks.sh` for docs/CI changes).
- [ ] No invariant from `AGENTS.md` §4 violated; no placeholder presented as finished.
- [ ] `scripts/validation/check_architecture.py` passes: no product-named identifiers, layer imports
      respected (domain/data/presentation), no feature cycles, Rust domain free of I/O.
- [ ] No secrets, debug leftovers, commented-out code, TODOs without an issue link.
- [ ] User-visible strings localized (en + es); accessibility checked for UI changes.
- [ ] Docs updated in the same PR (architecture, data, providers, requirement status).
- [ ] PR merged into `candidate` with `Candidate gate` green on the final head SHA.
- [ ] `docs/project/status.md` reflects the new state when a phase/milestone changes.
- [ ] Results reported with PASS / FAIL / BLOCKED / NOT APPLICABLE, nothing inflated.
