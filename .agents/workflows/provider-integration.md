# Provider integration

1. **Compliance first**: read the provider's official API docs and terms; fill
   `docs/providers/<id>.md` (auth, endpoints, parameters, pagination, limits, attribution, licence,
   content rules, sources with dates). Complete
   [`../checklists/provider-compliance.md`](../checklists/provider-compliance.md). If any item is
   "not permitted" or "unknown and material", stop and escalate to the owner.
2. **Capabilities**: write the `ProviderDescriptor` (capabilities with support levels, sort
   options, categories, auth model, rate limits) in the doc, then in code.
3. **Fixtures**: record representative responses (search page, last page, empty, detail, 401,
   429) into `rust/crates/wallhub_core/tests/fixtures/<id>/`, with secrets removed. Recording uses
   the developer's own key outside CI; fixtures are reviewed for personal data.
4. **Implement** the provider module: query builder, normalization, pagination adapter, error
   mapping, rate limiter config. No changes to generic UI code should be needed; if they are, the
   capability model is missing something — fix the model, not the widget.
5. **Tests**: per `rules/providers.md` §Tests.
6. **UI**: drawer entry, provider-specific settings (credentials) if any, attribution display.
7. **Docs**: `docs/providers/capabilities.md` matrix, roadmap status, user-facing help strings.
8. **Live check** (manual, opt-in): run the ignored live contract tests with the developer's key;
   record the date and result in the provider doc.
