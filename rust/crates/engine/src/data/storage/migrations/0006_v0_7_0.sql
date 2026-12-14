-- v0.7.0: hidden tags (content preferences). Additive only: no existing row is touched.
-- A hidden tag is global (provider_id NULL) or scoped to one provider. provider_id is plain text
-- (no foreign key): a scope may name a provider that was never browsed. `normalized` is the
-- lower-cased, whitespace-collapsed name computed by the engine (domain/tags.rs); it is unique per
-- scope, so the same tag cannot be hidden twice for the same providers.
CREATE TABLE hidden_tags (
    id          INTEGER PRIMARY KEY,
    name        TEXT    NOT NULL CHECK (length(trim(name)) BETWEEN 1 AND 64),
    normalized  TEXT    NOT NULL CHECK (length(normalized) BETWEEN 1 AND 64),
    provider_id TEXT    CHECK (provider_id IS NULL OR length(provider_id) BETWEEN 1 AND 64),
    tag_id      TEXT    CHECK (tag_id IS NULL OR length(tag_id) BETWEEN 1 AND 64),
    enabled     INTEGER NOT NULL DEFAULT 1 CHECK (enabled IN (0, 1)),
    created_at  INTEGER NOT NULL,
    updated_at  INTEGER NOT NULL
) STRICT;

CREATE UNIQUE INDEX idx_hidden_tags_scope ON hidden_tags (normalized, coalesce(provider_id, ''));
CREATE INDEX idx_hidden_tags_created ON hidden_tags (created_at, id);
