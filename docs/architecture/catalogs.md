# Curated catalogues (retired)

From v0.3.0 to v0.4.x WallHub supported **curated catalogues**: providers whose whole content was
a small, versioned local index built from official sources (bundled snapshot plus an explicit
"check for updates"), browsed and filtered offline (`FilterSupport::Indexed`), with precomputed
palettes and tone classes and source collections. Two used it: [CalyxOS](../providers/calyxos.md)
(retired in v0.4.0, D-0401) and [NASA SVS](../providers/nasa-svs.md) (retired in v0.5.0, D-0501).

With NASA SVS the machinery lost its last consumer and was **removed in v0.5.0** (decision D-0501
in [decisions](../project/decisions.md)):

- Engine: `data/catalog/` (index, search, provider, builder), `application/catalog.rs` (status and
  refresh), the bundled `engine/catalogs/nasa-svs.json`, the bounded fetch and image-header
  readers used by the builder (`infrastructure/fetch.rs`, `image_header.rs`), the tone classifier
  (`domain/tones.rs`) and in-memory decoding (`decode_sample_bytes`).
- Workspace: the `catalog_builder` host crate.
- Bridge: `provider_collections`, `catalog_status`, `catalog_refresh` and the types
  `CuratedCollection`, `CatalogStatus`, `CatalogOrigin`; capability fields `collections`,
  `curated_catalog`, `tone_classes` and `SearchQuery.collection` / `tones`.
- App: the collections screen, the catalogue information card and the tone and collection search
  sections.

What remains for personal data: refreshed indexes stored on the device (`<data>/catalogs/`) are
deleted at start-up (`runtime::remove_catalog_indexes`, regenerable data); saved library items of
both catalogues keep their snapshot (title, credit, licence, changes, tone classes) and their
thumbnails load from the retired image hosts (`data/providers/retired.rs`). Searches saved with a
collection or tones still decode; the retired fields are ignored.

## Related

[Providers overview](../providers/overview.md) - [Colour engine](color-engine.md) -
[Migrations](../data/migrations.md)
