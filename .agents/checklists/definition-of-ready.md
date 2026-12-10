# Definition of ready

A task may start when:

- [ ] It references requirement ids (`FR-…`/`NFR-…`) or an issue, and a target version.
- [ ] Acceptance criteria are written and verifiable.
- [ ] It is inside the target version scope (`docs/roadmap/vX.Y.Z.md`) and not an exclusion
      (`docs/product/scope.md`).
- [ ] Affected layers and documents are identified.
- [ ] Contracts it depends on (bridge, schema, provider capabilities) exist or are part of the task.
- [ ] External prerequisites (API docs verified, credentials for manual checks, design assets) are
      available or explicitly listed as blockers.
- [ ] For multi-agent work: owner role and write scope assigned.
