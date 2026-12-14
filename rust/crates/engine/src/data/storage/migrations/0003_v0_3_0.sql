-- v0.3.0: per-item attribution and tone classes in wallpaper snapshots, saved palettes.
-- Forward-only. Existing rows keep NULL attribution and tones (unknown), never a guess.

-- Attribution (title, author, credit, licence, modifications) as JSON, for curated catalogues.
ALTER TABLE wallpapers ADD COLUMN attribution_json TEXT
    CHECK (attribution_json IS NULL OR json_valid(attribution_json));
-- Tone classes (JSON array of class names), NULL when unknown.
ALTER TABLE wallpapers ADD COLUMN tones_json TEXT
    CHECK (tones_json IS NULL OR json_valid(tones_json));

-- Palettes kept by the user: 1 to 5 colours (JSON array of 0xRRGGBB integers).
CREATE TABLE saved_palettes (
    id          INTEGER PRIMARY KEY,
    name        TEXT    NOT NULL COLLATE NOCASE UNIQUE
                        CHECK (length(trim(name)) BETWEEN 1 AND 80),
    colors_json TEXT    NOT NULL CHECK (json_valid(colors_json)
                        AND json_array_length(colors_json) BETWEEN 1 AND 5),
    created_at  INTEGER NOT NULL,
    updated_at  INTEGER NOT NULL
) STRICT;

CREATE INDEX idx_saved_palettes_created ON saved_palettes (created_at DESC, id DESC);
