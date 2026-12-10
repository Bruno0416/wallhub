# Documentation rules

- Index: [`docs/README.md`](../../docs/README.md). Every document is linked from it (or from a
  section index it links to). `scripts/validation/check_docs.py` enforces links and reachability.
- One topic, one home. Link instead of repeating. If two documents state the same fact, one must
  be the reference and the other link to it.
- Each document starts with a one-paragraph purpose and ends (when useful) with "Related" links.
- No empty or placeholder documents. If a topic is not decided, write what is known, what is
  pending, and link the open question in `docs/project/open-questions.md`.
- Diagrams: Mermaid in fenced ```` ```mermaid ```` blocks. Keep them small and correct.
- Requirements use stable ids (`FR-…`, `NFR-…`); never renumber; deprecate instead.
- ADRs: `docs/architecture/decisions/NNNN-title.md` using the template in that folder.
  Status: Proposed → Accepted → (Superseded by NNNN | Deprecated). Never edit the decision of an
  accepted ADR; supersede it.
- Update docs in the same PR as the code they describe. `CHANGELOG.md` `Unreleased` is updated
  automatically from Conventional Commits at release preparation; do not hand-edit released sections.
- `docs/project/status.md` must always describe the real state of the repository; update it when
  closing a phase.
- Honesty: never document unimplemented functionality as available; mark planned items with their
  target version.
