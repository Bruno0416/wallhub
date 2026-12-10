# 0001. Record architecture decisions

- **Status:** Accepted
- **Date:** 2026-12-10
- **Deciders:** orchestrator
- **Related:** [`.agents/workflows/architecture-change.md`](../../../.agents/workflows/architecture-change.md),
  [`docs/project/decisions.md`](../../project/decisions.md)

## Context

WallHub is built across many sessions by different agents that do not share conversation
history. Structural decisions must survive sessions and be checkable.

## Decision

Structural decisions are recorded as Architecture Decision Records in
`docs/architecture/decisions/NNNN-slug.md`, using [`template.md`](template.md). Numbers are never
reused. Accepted ADRs are immutable except for status changes; a changed decision is a new ADR
that supersedes the old one. `docs/project/decisions.md` indexes all ADRs and lighter decisions.

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Decisions only in chat/session reports | Lost between sessions; not reviewable |
| One large decisions document | Hard to supersede individual decisions; merge conflicts |

## Consequences

- Positive: new agents can reconstruct the reasoning; reviews can cite ADRs.
- Negative: small overhead per structural change.
