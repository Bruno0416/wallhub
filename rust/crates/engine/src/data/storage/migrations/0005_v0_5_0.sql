-- v0.5.0: only Wallhaven and Alpha Coders stay active; NASA SVS, Wallpapers.com, ArtPexels and
-- NexWall are no longer offered (docs/project/decisions.md, D-0501).
-- Non-destructive, like v4: the provider rows are marked retired; every favourite, folder item,
-- download record, history entry, saved search, session and wallpaper snapshot that names them is
-- kept untouched (no DELETE, and the foreign keys stay ON DELETE RESTRICT). Only the flag
-- changes, so a library item keeps showing its historical origin. Nothing happens for a provider
-- that was never used. Regenerable caches (stored catalogue indexes, short-lived image copies)
-- are removed by the engine outside migrations.
UPDATE providers SET status = 'retired', enabled = 0
    WHERE id IN ('nasa-svs', 'wallpapers-com', 'artpexels', 'nexwall');
