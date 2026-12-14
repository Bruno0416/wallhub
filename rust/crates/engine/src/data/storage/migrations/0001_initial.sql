-- Migration 1: MVP subset of docs/data/schema.md (providers, wallpapers, favorites, folders,
-- folder_items, downloads, search_history, provider_preferences, app_preferences).
-- Never edit after release; add 0002_*.sql instead.

CREATE TABLE providers (
    id            TEXT    PRIMARY KEY CHECK (length(id) BETWEEN 1 AND 64),
    enabled       INTEGER NOT NULL DEFAULT 1 CHECK (enabled IN (0, 1)),
    sort_order    INTEGER NOT NULL DEFAULT 0,
    status        TEXT    NOT NULL DEFAULT 'active' CHECK (status IN ('active', 'retired')),
    first_used_at INTEGER,
    last_used_at  INTEGER
) STRICT;

CREATE TABLE wallpapers (
    id                INTEGER PRIMARY KEY,
    provider_id       TEXT    NOT NULL REFERENCES providers (id) ON DELETE RESTRICT,
    external_id       TEXT    NOT NULL CHECK (length(external_id) >= 1),
    page_url          TEXT    NOT NULL,
    source_url        TEXT,
    thumb_url         TEXT    NOT NULL,
    preview_url       TEXT    NOT NULL,
    original_url      TEXT    NOT NULL,
    width             INTEGER NOT NULL CHECK (width >= 0),
    height            INTEGER NOT NULL CHECK (height >= 0),
    file_size         INTEGER CHECK (file_size IS NULL OR file_size >= 0),
    mime              TEXT,
    purity            TEXT    NOT NULL DEFAULT 'safe' CHECK (purity IN ('safe', 'sketchy', 'nsfw')),
    category          TEXT    CHECK (category IS NULL OR category IN ('general', 'anime', 'people')),
    colors_json       TEXT    NOT NULL DEFAULT '[]' CHECK (json_valid(colors_json)),
    remote_favorites  INTEGER CHECK (remote_favorites IS NULL OR remote_favorites >= 0),
    remote_views      INTEGER CHECK (remote_views IS NULL OR remote_views >= 0),
    remote_created_at INTEGER,
    first_seen_at     INTEGER NOT NULL,
    last_seen_at      INTEGER NOT NULL,
    UNIQUE (provider_id, external_id)
) STRICT;

CREATE INDEX idx_wallpapers_last_seen ON wallpapers (last_seen_at);

CREATE TABLE favorites (
    wallpaper_id INTEGER PRIMARY KEY REFERENCES wallpapers (id) ON DELETE RESTRICT,
    added_at     INTEGER NOT NULL
) STRICT;

CREATE INDEX idx_favorites_added ON favorites (added_at DESC, wallpaper_id DESC);

CREATE TABLE folders (
    id         INTEGER PRIMARY KEY,
    name       TEXT    NOT NULL COLLATE NOCASE UNIQUE CHECK (length(name) BETWEEN 1 AND 80),
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
) STRICT;

CREATE TABLE folder_items (
    folder_id    INTEGER NOT NULL REFERENCES folders (id) ON DELETE CASCADE,
    wallpaper_id INTEGER NOT NULL REFERENCES wallpapers (id) ON DELETE RESTRICT,
    position     INTEGER NOT NULL,
    added_at     INTEGER NOT NULL,
    PRIMARY KEY (folder_id, wallpaper_id)
) STRICT, WITHOUT ROWID;

CREATE INDEX idx_folder_items_order ON folder_items (folder_id, position);
CREATE INDEX idx_folder_items_wallpaper ON folder_items (wallpaper_id);

CREATE TABLE downloads (
    id               INTEGER PRIMARY KEY,
    wallpaper_id     INTEGER NOT NULL REFERENCES wallpapers (id) ON DELETE RESTRICT,
    status           TEXT    NOT NULL CHECK (status IN
                         ('queued', 'running', 'committing', 'succeeded', 'failed', 'cancelled')),
    destination_kind TEXT    NOT NULL DEFAULT 'mediastore' CHECK (destination_kind IN ('mediastore', 'saf')),
    content_uri      TEXT,
    display_name     TEXT    NOT NULL,
    mime             TEXT,
    bytes_total      INTEGER CHECK (bytes_total IS NULL OR bytes_total >= 0),
    bytes_done       INTEGER NOT NULL DEFAULT 0 CHECK (bytes_done >= 0),
    sha256           TEXT    CHECK (sha256 IS NULL OR length(sha256) = 64),
    attempt          INTEGER NOT NULL DEFAULT 1,
    error_code       TEXT,
    file_missing     INTEGER NOT NULL DEFAULT 0 CHECK (file_missing IN (0, 1)),
    created_at       INTEGER NOT NULL,
    started_at       INTEGER,
    finished_at      INTEGER,
    updated_at       INTEGER NOT NULL
) STRICT;

CREATE INDEX idx_downloads_wallpaper ON downloads (wallpaper_id);
CREATE UNIQUE INDEX idx_downloads_active_unique ON downloads (wallpaper_id)
    WHERE status IN ('queued', 'running', 'committing');
CREATE INDEX idx_downloads_status ON downloads (status, created_at DESC);
CREATE INDEX idx_downloads_sha256 ON downloads (sha256) WHERE sha256 IS NOT NULL;

CREATE TABLE search_history (
    id            INTEGER PRIMARY KEY,
    provider_id   TEXT    NOT NULL REFERENCES providers (id) ON DELETE RESTRICT,
    query_key     TEXT    NOT NULL CHECK (length(query_key) >= 1),
    label         TEXT    NOT NULL CHECK (length(label) >= 1),
    use_count     INTEGER NOT NULL DEFAULT 1,
    first_used_at INTEGER NOT NULL,
    last_used_at  INTEGER NOT NULL,
    UNIQUE (provider_id, query_key)
) STRICT;

CREATE INDEX idx_history_recent ON search_history (provider_id, last_used_at DESC);

CREATE TABLE provider_preferences (
    provider_id TEXT    NOT NULL REFERENCES providers (id) ON DELETE CASCADE,
    key         TEXT    NOT NULL,
    value       TEXT    NOT NULL,
    updated_at  INTEGER NOT NULL,
    PRIMARY KEY (provider_id, key)
) STRICT, WITHOUT ROWID;

CREATE TABLE app_preferences (
    key        TEXT    PRIMARY KEY,
    value      TEXT    NOT NULL,
    updated_at INTEGER NOT NULL
) STRICT, WITHOUT ROWID;
