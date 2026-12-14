-- v0.2.0: second provider, saved searches, per-provider sessions, checksum duplicate hints.
-- Forward-only. Existing rows keep NULL checksums (unknown), never a guessed value.

-- Provider-declared MD5 of the original (Alpha Coders `md5_checksum`), lowercase hex.
ALTER TABLE wallpapers ADD COLUMN md5 TEXT CHECK (md5 IS NULL OR length(md5) = 32);
CREATE INDEX idx_wallpapers_md5 ON wallpapers (md5) WHERE md5 IS NOT NULL;

-- MD5 of the downloaded bytes, computed by the engine alongside sha256.
ALTER TABLE downloads ADD COLUMN md5 TEXT CHECK (md5 IS NULL OR length(md5) = 32);
CREATE INDEX idx_downloads_md5 ON downloads (md5) WHERE md5 IS NOT NULL;

CREATE TABLE saved_searches (
    id          INTEGER PRIMARY KEY,
    provider_id TEXT    NOT NULL REFERENCES providers (id) ON DELETE RESTRICT,
    name        TEXT    NOT NULL CHECK (length(trim(name)) BETWEEN 1 AND 80),
    query_json  TEXT    NOT NULL CHECK (json_valid(query_json)),
    created_at  INTEGER NOT NULL,
    UNIQUE (provider_id, name)
) STRICT;

CREATE INDEX idx_saved_searches_provider ON saved_searches (provider_id, created_at DESC);

-- Explore state per provider (query and scroll anchor), restored after a switch or process death.
CREATE TABLE provider_sessions (
    provider_id        TEXT    PRIMARY KEY REFERENCES providers (id) ON DELETE RESTRICT,
    query_json         TEXT    NOT NULL CHECK (json_valid(query_json)),
    anchor_external_id TEXT,
    updated_at         INTEGER NOT NULL
) STRICT;
