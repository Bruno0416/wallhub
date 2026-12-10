# Future ideas (non-committal)

This document collects ideas that are not scheduled, not committed and not part of any version, so they are neither lost nor mistaken for plans. Each idea needs an owner decision, a requirement and an entry in a version document before work starts. One idea is permanently excluded and listed here to stop it from returning.

## Permanently excluded (never scheduled)

- **Federated or global search, "All providers", mixed remote feeds, cross-provider ranking.** [ADR-0003](../architecture/decisions/0003-single-active-provider.md). Proposals of this kind are rejected at review, including as "experiments".
- Everything in the [scope exclusions](../product/scope.md) (accounts, backend, sync, social, uploads, auto-apply, live wallpapers, editor, AI, scraping, monetization).

## Candidate ideas

| Idea | Value | Constraints / open points |
|---|---|---|
| ArtPexels provider | Official API, 60 req/min, pagination with totals, orientation and sort params | Key is emailed and bound to a package id; keys must not be embedded in public bundles; includes AI-generated content (`isAiGenerated`); ToS personal non-commercial; single small operator. See [alternatives](../providers/alternatives.md) |
| NexWall provider | Phone-portrait focus | No official docs found; only a third-party listing. Excluded until official terms and API exist |
| armeabi-v7a ABI | Older devices | Revisit with real install data; size and 16 KB alignment implications |
| Export/import of the local library (user-controlled file) | Device migration without cloud; mitigates the no-backup decision for v0.1.0 ([R-17](risks.md)) | Must stay local; format and privacy to design; no sync service |
| Tablet/foldable layouts | Larger screens | Needs design work; fit-my-screen for unfolded states |
| Provider-specific onboarding hints for BYO keys | Easier key setup | Must not become a mandatory onboarding wall |
| Resume of interrupted downloads | Large originals on poor networks | Needs provider range-request support per host |
| iOS or desktop targets | Reach | Excluded initially ([scope X13](../product/scope.md)); reconsider only after v0.5.0 |
| Additional curated static catalogues (public-domain collections) | More content with clear licences | Each needs a compliance review and per-item licences |
| Accessibility audit by external users | Quality | Process, not feature |

## Rules for promoting an idea

1. Owner decision recorded in [open questions](../project/open-questions.md).
2. Compliance review for any new provider ([checklist](../../.agents/checklists/provider-compliance.md)).
3. Requirement ids, stories and traceability entries created.
4. Added to a version document with exit criteria.

## Related

[Roadmap overview](overview.md) - [Excluded providers](../providers/excluded-providers.md)
