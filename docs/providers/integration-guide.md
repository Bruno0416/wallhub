# Provider integration guide

This guide tells a contributor which documents to produce and which gates to pass when adding or changing a provider, without repeating the procedure itself. The step-by-step procedure is [`.agents/workflows/provider-integration.md`](../../.agents/workflows/provider-integration.md); the rules are [`.agents/rules/providers.md`](../../.agents/rules/providers.md) and [`.agents/checklists/provider-compliance.md`](../../.agents/checklists/provider-compliance.md).

## Product-level gates before any code

1. The provider appears in the [status table](overview.md) with a target version; if it is conditional, its blocking decision in [risks](../roadmap/risks.md) is closed with evidence.
2. A provider document `docs/providers/<id>.md` exists using the standard sections (Status, Verified facts, Uncertain, Sources with URL and date, Authentication, Endpoints, Parameters and enums, Pagination model, Limits, Attribution, Licensing, Content rules, Capability mapping, Reconsideration conditions). Uncertainties are carried over, never resolved by guessing.
3. A column is added to the [capabilities matrix](capabilities.md) using the five support levels.
4. Requirements affected (FR-SEARCH, FR-PAGINATION, FR-DOWNLOAD, FR-DETAIL-007) are reviewed for the new provider; new ids are added instead of overloading existing ones.
5. The owner has approved the provider for the target version ([roadmap](../roadmap/overview.md)).

## Definition of done for a provider (product view)

- Capability-driven UI works with no change to generic feature code (NFR-MAINTAINABILITY-001); the diff proves it.
- Credentials flow (if any) uses the standard settings entry and secure storage; no key in the APK (NFR-COMPLIANCE-005).
- Attribution/licence display matches the provider document.
- Fixtures, query-builder, pagination and error tests exist; live tests are opt-in only; the date of the last live check is recorded in the provider document.
- Drawer entry, settings entry, help strings in English and Spanish.
- Status, roadmap, capabilities matrix and [traceability](../product/traceability.md) updated.

## Anti-patterns to reject in review

Mixing results with another provider, adding provider-specific widgets to generic screens, parsing provider JSON in Kotlin, embedding keys, scraping HTML for missing fields, a "search all" shortcut, bulk download buttons ([ADR-0003](../architecture/decisions/0003-single-active-provider.md)).

## Related

[Providers overview](overview.md) - [Provider system](../architecture/provider-system.md) - [Excluded providers](excluded-providers.md)
