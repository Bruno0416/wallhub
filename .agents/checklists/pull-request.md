# Pull request checklist

Mirrors `.github/PULL_REQUEST_TEMPLATE.md`; the template is what authors fill in.

- [ ] Base branch is `candidate` (only the promotion PR targets `main`).
- [ ] Title in Conventional Commits; `!` if breaking.
- [ ] Description: what, why, how verified, requirement ids, risks.
- [ ] Draft until `scripts/ci/preflight.sh full` is READY on the head SHA; the validated SHA
      (`build/preflight/<sha>/report.txt`) equals the PR head; criteria in
      [`docs/release/local-validation.md`](../../docs/release/local-validation.md#candidate-acceptance-criteria).
- [ ] Evidence: commands + results; screenshots for UI; run links.
- [ ] Tests added/updated; none skipped or weakened.
- [ ] Docs and ADRs updated.
- [ ] New code follows feature-first Clean Architecture and product-agnostic naming (ADR-0023);
      files keep one responsibility (no growing screens or services).
- [ ] No secrets, no generated build output, lockfiles updated consistently.
- [ ] Security reviewer requested when touching credentials/permissions/signing/workflows.
- [ ] `Candidate gate` green on latest head.
