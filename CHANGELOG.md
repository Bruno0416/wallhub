# Changelog

All notable user-facing changes to WallHub are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). Sections are generated from
Conventional Commits at release preparation (`scripts/release/changelog.py`); see
[`docs/release/versioning.md`](docs/release/versioning.md).

## [Unreleased]

## [0.7.0] - 2026-12-14

The first public release. Nothing was released before, so this section also lists the features of
the earlier unpublished versions (`0.1.0` to `0.6.0`) that are still in the app. The first entries
of each group are new in 0.7.0, then 0.6.0 and 0.5.0.

### Added

- Free software: WallHub is licensed under GPL-3.0-only, and its icon and motion libraries under
  Apache-2.0. About › Source code opens the public repository; About › Open-source licences now
  includes WallHub itself and both libraries with their licence texts and notices.

- AMOLED: Settings › AMOLED turns the main background pure black whenever the theme is dark (Dark,
  or System at night), with or without device colours. Cards, sheets and menus keep their tones.
  Off by default; it applies at once and from the first frame of a cold start.
- Tap Explore again: on the home feed it opens the search field with the keyboard; with the search
  form open it focuses the field again; with a search applied (text, tag, colour, similar or saved)
  it returns to the source's home feed with your filters, and Back does not bring the search back.
  TalkBack offers the same action on the selected Explore tab.
- About, redesigned: version and developer, then Privacy & data (privacy policy, storage and cache,
  app permissions), Legal & credits (wallpaper providers, open-source licences, credits) and
  Project links. The privacy policy describes what the app sends and keeps, as checked in the code.
- Open-source licences: every bundled component (fonts and icons, Android libraries, the native
  engine's Rust crates, the developer's own libraries), with its licence text and notices, readable
  offline.

- Launch animation: the approved launch fan opens on the Android 12+ splash (710 ms, native vector animation) and
  hands over to the first screen with a 200 ms fade; Android 10 and 11 show the still symbol. The mark sits
  straight on the window with no disc behind it, and its hub is dark on the light window.

- Hidden tags: Settings › Hidden tags keeps a list of tags you never want to see, per provider or
  for all, with a master switch, edit, Undo and "Clear all". Explore, Search, colour, tag and
  similar results and the viewer's swipe skip wallpapers with those tags; Favourites, Collections
  and Downloads never hide anything. Wallhaven excludes them itself; Alpha Coders results are
  filtered on the device. Searching a hidden tag on purpose shows it, with a note and a link to
  the list. Long-press a tag in details to hide it, with Undo.
- Tag search by exact tag: pick a suggestion and the search becomes that tag (a removable chip);
  tapping a tag in details searches it, also on Alpha Coders.
- Tag, colour and similar results have the same filters and sort as Explore, limited to what the
  provider can combine with each search.
- Fit card in details: how well the wallpaper fits your screen, right after the main details.

- Explore keeps looking by itself when your filters skip a whole batch of wallpapers, and says so
  ("Looking further…"); if it still finds nothing it offers "Keep looking", "Show portrait
  instead" and "Reset filters".
- Downloads offers Retry for a failed save of a retired source when the file was already
  downloaded and checked, so nothing is requested from that source again.
- Library: swipe between Favourites, Collections and Downloads; the selector's indicator follows
  your finger and settles softly, and each section keeps its scroll, sort and selection.
- The favourite heart pulses briefly and gives a light haptic tick when you add a wallpaper.
- "Open on <provider>" in details for sources that do not allow saving files, with the reason.

- Credits and licence in wallpaper details: title, author, licence with a link, required credit
  and the changes made by the catalogue.
- Palette search: pick up to five colours and choose "Any colour" or "Full palette"; Wallhaven and
  Alpha Coders refine the results already loaded, and say so.
- Saved palettes: name, edit, reuse and delete sets of colours; kept on the device.
- "Find similar colours" from a wallpaper's palette in details.
- Alpha Coders as a second provider (API 4.0), with your own personal key: phone and desktop
  catalogues, newest and highest rated, search, tags with suggestions, random, minimum size and
  aspect ratio filters, and the full-resolution original.
- Provider list in the side menu with an animated selection; each provider keeps its own query
  and scroll position, also after the app is closed.
- Home quick filters for orientation, minimum size, colour and catalogue, with an expressive sort
  menu.
- Default orientation setting (portrait by default; landscape, square, any or fit my screen).
- Long-press menu on wallpapers: open, favourite, add to collection, save, share, copy link, open
  on the provider site.
- Full-resolution viewer with zoom; tappable tags and colours and similar wallpapers open a
  results screen.
- Saved searches per provider.
- Request budget display (per minute and per day) and a page-limit notice for plans with a cap.
- Estimated dominant colours for providers without colour data, used to refine loaded results
  (labelled as a refinement, never as a catalogue-wide search).
- Hints when the same image is already in your library from another provider (never merged).
- A short explanation before the first save: where the file goes and why no permission is needed.
- Explore the Wallhaven catalogue with quick filters, infinite scroll and pull to refresh.
- Search with the filters Wallhaven supports (categories, content, sort, order, resolution,
  ratio, orientation) and recent searches.
- Colour search: Wallhaven's 29-colour palette or any HEX colour matched to its nearest filter.
- Wallpaper details with zoom, real metadata, similar wallpapers and a "fit my screen" estimate.
- Downloads to the gallery (`Pictures/<app>`) without storage permissions, with retry and history.
- Library: favourites, collections and downloads, each item showing its provider.
- Settings: theme, grid density, language (English, Spanish), search history, duplicates,
  image cache, and API keys validated before they are stored.
- Swipe up on a wallpaper in details to open its information panel (the Info button stays).
- Swipe left or right in the viewer to move through the wallpapers of the list you opened it from
  (feed, results, favourites, collection or downloads), with previous and next accessibility actions.

### Changed

- Empty states (Favourites, Collections, a collection, Downloads, no results, hidden tags, source
  setup) and error states show their icon on a Material 3 Expressive shape in theme colours, and
  scroll when large text does not fit. Rebuilt into this same release as version code 9.
- One expressive menu for every dropdown and overflow menu: rounded panel, items that morph on
  press, opening from its anchor, with keyboard and TalkBack support.
- Tags in details are rounded pills with a 48 dp touch area; tap searches, long-press offers
  "Search this tag" and "Hide this tag" (also as accessibility actions).
- The round buttons over the image (back, more, favourite) are frosted glass with no outline.
- The favourite heart: outline when off, filled coral when on, in the same glass container; it
  springs only when you tap it.
- Settings and About: section titles line up with their cards; About shows the official logo and
  the version from the build.
- Only Wallhaven and Alpha Coders are offered; DeviantArt stays paused and does not appear.

- "Fits my screen" accepts any portrait wallpaper that covers your screen with a reasonable crop
  (up to 40 %) and a mild enlargement (up to 1.5×), and asks Wallhaven only for portrait images
  of a suitable size, so Explore fills with wallpapers right away.
- The side menu's Favourites, Collections, Downloads, Settings and About icons, and each
  provider's settings button, are now filled like the rest of the app.

- WallHub now focuses on Wallhaven and Alpha Coders. NASA SVS, Wallpapers.com, ArtPexels and
  NexWall (and, earlier, CalyxOS Wallpapers) are no longer offered; wallpapers you saved from them
  stay in your favourites, collections and downloads with their credits, licence and source link.
  Saved NexWall wallpapers show their details and link but no picture, as its licence only covers
  showing images through its service.
- The side menu shows its providers the moment it opens, with no empty gap or late jump.
- Downloads are offered only where the provider's terms allow it.
- Settings rows show filled icons in their tonal circles; actions and navigation keep line icons.
- Provider settings show whether a key is needed or optional, whether it is ready, and whether
  downloads are allowed.
- Favourites, collections and downloads mix wallpapers from every provider, past and present, and
  always show where each one comes from.
- An empty search in a narrowed orientation first offers to show all orientations, keeping the
  search words.
- Explore opens in portrait by default.
- Search opens the active provider's own settings when a key is needed.

### Fixed

- Press ripples stay inside rounded rows and round colour swatches (they spilled out of the corners
  of switch rows such as "Use device colours").

- Predictive back: slow and held back gestures from a wallpaper commit again. Dropdowns of the
  screen behind no longer open an invisible popup for one frame, which took window focus and made
  the system cancel the gesture.
- The favourite heart is one clean glyph: outlined in the neutral icon colour when off, entirely
  red when on, with no leftover outline, on a tonal glass circle readable over any picture.
- Every chip of a filter row (sort, orientation, size, colour, categories, criteria) shares one
  pill style and one 36 dp height, at every font size, with a 48 dp touch area.
- Opening a wallpaper whose original was not cached no longer shows one frame of the image at the
  wrong size before it settles.
- Alpha Coders: the end of a list is detected from the size of the page the API returned (fewer
  than 30 items), not after hidden or filtered items were removed.

- Explore leaves the same space above and below the filter chips (the chips sat close to the
  search bar with a larger gap before the results).
- The favourite heart is the same size whether it is on or off (the off state used to draw a
  larger circle).

- Wallpapers whose size the provider does not publish no longer show a wrong resolution or fit.
- A download that fails right away (for example offline) now shows the failure in details
  instead of staying on "Waiting".
- The downloads list shows provider names ("NASA SVS", "Alpha Coders") instead of their ids.
- The collections entry is no longer scrolled out of view after switching providers.
- The frosted glass on wallpaper tiles no longer disappears while scrolling.
- The viewer now shows the original file instead of a scaled preview.
- The details toolbar and panels follow the chosen theme: light or dark, and device colours
  (Material You) when they are on.
- Starting, cancelling or finishing the back gesture in details no longer flashes a cropped,
  low-resolution thumbnail; a cancelled gesture restores the same image, zoom and controls.
- The back gesture in the viewer now follows your finger and returns to the wallpaper's tile; the
  picture no longer shifts vertically when the original is not cached yet.
- Opening and closing the viewer is faster (300 ms) and eases in and out. A cancelled back gesture
  now springs back from where you let go instead of freezing and jumping, and a completed one
  continues from the same spot into the tile instead of restarting.
- On phones whose system does not report back gesture progress (seen on ColorOS 17), the viewer
  now previews the way back as soon as the gesture starts, returns smoothly when cancelled and
  continues from there when completed, instead of staying still until release.
- Double tap in the viewer zooms 2.5x of what is on screen for every image size.
- Feeds no longer end early when a page is short or all its items are unusable.
- A spent daily budget no longer blocks a provider after midnight, and a long server wait fails
  fast instead of leaving a spinner.

### Performance

- Originals use their own cache budget, so they never evict thumbnails; cancelling a load really
  stops the transfer.
- Large originals are decoded in tiles at the zoom level shown, not at full size.
- Small request budgets prefetch fewer pages; tag suggestions are cached.

### Security

- Images of retired NexWall wallpapers are never requested again, and the app no longer sends
  its package name to any provider.
- Downloads are refused by the engine itself, not only hidden, where a provider has not
  authorised them.
- Personal keys travel only to their own provider's API (as a header or query parameter), never
  to image hosts, redirects, logs, the database or error messages; tests guard against leaks.
- No shared key ships in the app; quotas are respected and keys are never rotated.
