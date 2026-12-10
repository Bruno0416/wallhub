# Architecture change

Use for: new crate/module/feature folder, new dependency with architectural impact, change of a
boundary, persistence/networking/state/navigation strategy, bridge model, CI/release model.

1. Check existing ADRs in `docs/architecture/decisions/`. If one covers the topic, the change must
   supersede it explicitly.
2. Write an ADR (copy `docs/architecture/decisions/template.md`): context, decision, alternatives
   considered with reasons, consequences (positive/negative), status `Proposed`.
3. Get the decision accepted (owner or orchestrator, per scope). Set `Accepted` and date.
4. Update affected docs (`docs/architecture/*`, `.agents/rules/*` if a rule changes,
   `docs/project/decisions.md` index).
5. Implement in small PRs referencing the ADR id.
6. Permanent product decisions (e.g. ADR-0003) can only be changed by an explicit owner decision.
