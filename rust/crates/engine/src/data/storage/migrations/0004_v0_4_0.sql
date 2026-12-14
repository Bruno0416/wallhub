-- v0.4.0: CalyxOS Wallpapers is no longer offered (docs/project/decisions.md, D-0401).
-- Non-destructive: the provider row is marked retired; every favourite, folder item, download
-- record, history entry and wallpaper snapshot that names it is kept untouched (no DELETE, and the
-- foreign keys stay ON DELETE RESTRICT). Only the flag changes, so a library item keeps showing
-- its historical origin. Nothing happens when the provider was never used.
UPDATE providers SET status = 'retired', enabled = 0 WHERE id = 'calyxos';
