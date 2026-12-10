# 0019. Repository language is English; owner reports in Spanish

- **Status:** Accepted
- **Date:** 2026-12-10
- **Deciders:** orchestrator (owner may override)
- **Related:** [`AGENTS.md`](../../../AGENTS.md) §4

## Context

Code and identifiers must be in English. Documentation is read mainly by coding agents from
different vendors and must be consistent with identifiers, commit messages and provider API docs
(all English). The owner prefers communication in Spanish.

## Decision

Code, identifiers, commits, PRs, repository documentation, ADRs and agent rules are written in
English. Session reports, questions and summaries addressed to the owner are written in Spanish.
User-facing app strings are localized (English template, Spanish translation).

## Alternatives considered

| Option | Why not chosen |
|---|---|
| Spanish documentation | Mixed-language docs next to English identifiers; weaker for agents |
| Bilingual documentation | Doubles maintenance; drift between versions |

## Consequences

- Positive: single source of truth, consistent terminology.
- Negative: the owner reads repository docs in English. If the owner prefers Spanish docs, this
  ADR is superseded and docs are translated in a dedicated change.
