# User stories, use cases and acceptance criteria

This document holds the user stories of WallHub with their use-case detail (preconditions, main flow, alternatives, errors) and verifiable acceptance criteria in one place, each linked to functional requirements, a target version and planned tests. It merges what would otherwise be separate use-case and acceptance-criteria documents so that traceability stays in one file; the matrix view is in [traceability](traceability.md). All stories are planned; none is implemented.

Actor in every story: the **user** (single owner-user of the device) unless stated. Test kinds: **RU** Rust unit, **RI** Rust integration with provider fixtures, **W** Android ViewModel / Compose UI / screenshot, **E2E** emulator smoke/integration against the fixture server, **MD** manual check on a real device (evidence required). Acceptance criteria ids are `AC-<story>.<n>`.

Index: [Explore](#explore) - [Pagination](#pagination) - [Provider](#provider) - [Search](#search) - [Colour](#colour) - [Fit my screen](#fit-my-screen) - [Detail](#detail) - [Download](#download) - [Library](#library) - [Settings](#settings) - [Localization](#localization) - [Later versions](#later-versions)

## Explore

### US-EXPLORE-001 First launch shows Wallhaven immediately
- **Objective:** see wallpapers within seconds of first launch with no setup. **FR:** FR-EXPLORE-001, -002, -004, -013, FR-PROVIDER-010. **Target:** v0.1.0.
- **Preconditions:** fresh install, network available, no credentials.
- **Main flow:** launch app -> Explore opens with Wallhaven selected -> skeleton grid appears -> first page (24 items) of the default sort loads -> thumbnails fade in.
- **Alternatives:** user changed the default provider earlier (FR-SETTINGS-001): that provider opens instead. Saved density applies.
- **Errors:** offline -> offline state with retry; Wallhaven 429 -> rate-limited state with retry-after countdown; server error -> error state; each keeps the app usable (drawer, library, settings reachable).
- **UI states:** initial loading (skeleton), items, offline, rate limited, server error.
- **Acceptance:** AC-EXPLORE-001.1 no account/permission/key prompt appears before content; AC-EXPLORE-001.2 app bar shows "Wallhaven" and its visual id; AC-EXPLORE-001.3 skeleton tiles have the same aspect ratio as final tiles (no layout shift); AC-EXPLORE-001.4 airplane mode shows the offline state, not a crash or empty grid.
- **Dependencies:** Wallhaven provider (M3), explore UI (M4). **Tests:** RI fixture first page; W skeleton and states; E2E cold start against fixture server; MD cold-start timing (NFR-PERFORMANCE-002/003).

### US-EXPLORE-002 Browse with sorts, categories, density and refresh
- **Objective:** change how the feed is ordered and presented. **FR:** FR-EXPLORE-003, -005..-011, -010. **Target:** v0.1.0.
- **Preconditions:** Explore showing a provider feed.
- **Main flow:** open sort menu -> list shows only the active provider's sorts (Wallhaven: latest, relevance, random, views, favorites, toplist) -> choose toplist -> time-range chip appears (1d..1y) -> new generation loads -> pull to refresh reloads page 1. Density switch changes columns instantly.
- **Alternatives:** random sort -> seed generated and kept; "shuffle again" generates a new seed. Relevance is only meaningful with text; disabled/hidden without a query (descriptor decides).
- **Errors:** refresh fails -> previous results stay, snackbar with retry.
- **UI states:** refreshing indicator, items, error banner over items.
- **Acceptance:** AC-EXPLORE-002.1 sort list equals the descriptor's sort list; AC-EXPLORE-002.2 time-range appears only for toplist; AC-EXPLORE-002.3 scrolling pages 1-3 of random never repeats an item (same seed); AC-EXPLORE-002.4 failed refresh does not clear visible items; AC-EXPLORE-002.5 density persists across restart.
- **Dependencies:** M3, M4. **Tests:** RU query builder per sort; RI random seed continuity; W sort menu from capabilities; E2E sort + refresh.

### US-EXPLORE-003 Understand loading, empty and error states
- **Objective:** never be left with a blank screen. **FR:** FR-EXPLORE-012. **Target:** v0.1.0.
- **Main flow:** each list shows exactly one of: loading, items, no-results (with "reset filters" action), error (typed, retry), offline.
- **Alternatives:** unauthorized (invalid key) -> message pointing to provider settings; invalid query -> message and reset action.
- **Acceptance:** AC-EXPLORE-003.1 every error kind from ADR-0017 has a distinct message and a test; AC-EXPLORE-003.2 retry triggers exactly one request; AC-EXPLORE-003.3 empty states have text, not only an icon.
- **Dependencies:** M2 error mapping. **Tests:** W golden per state; RI typed error mapping (401, 429, 5xx, offline).

## Pagination

### US-PAGINATION-001 Scroll endlessly without duplicates or glitches
- **Objective:** keep browsing without page buttons. **FR:** FR-PAGINATION-001..-007, -009. **Target:** v0.1.0.
- **Preconditions:** a feed with more than one page.
- **Main flow:** user scrolls -> near the end a next-page request starts (one in flight) -> items append -> repeat until the provider reports the end.
- **Alternatives:** the user changes sort while a page is loading -> old response dropped; local refinement empties a page -> bounded look-ahead then "no more matching in loaded results".
- **Errors:** page 3 fails -> items 1-2 stay, inline retry row for page 3 only; 429 -> wait for `Retry-After`, retry control disabled until then.
- **UI states:** loading-more row, inline error row, end-reached footer.
- **Acceptance:** AC-PAGINATION-001.1 never more than one in-flight request per (provider, generation, page); AC-PAGINATION-001.2 a stale-generation response is not rendered; AC-PAGINATION-001.3 no duplicate `(provider, external_id)` in the list; AC-PAGINATION-001.4 end state appears when `current_page == last_page`; AC-PAGINATION-001.5 look-ahead stops at the documented maximum.
- **Dependencies:** M3, M4. **Tests:** RU pagination state machine; RI end/empty/duplicate/401/429/offline per provider; W footer states; E2E scroll 5 pages.

## Provider

### US-PROVIDER-001 Switch provider and keep each one's state
- **Objective:** move between providers without losing place. **FR:** FR-PROVIDER-001..-009, -012. **Target:** v0.1.0 (UI with one provider and a fixture second provider for tests); real second provider v0.2.0.
- **Main flow:** open drawer -> entries show name, visual id, selected mark, configured/auth-needed indicator -> tap another provider -> content, search field, chips, filters, sorts, categories, pagination, auth info and actions are replaced by that provider's -> switch back -> previous query, filters, sort, seed, page cursor, scroll position and results are restored.
- **Alternatives:** target provider has no preserved state -> default feed loads; preserved state older than 30 min -> shows "updated N min ago".
- **Errors:** target provider offline/unauthorized -> typed error in its own context; previous provider unaffected.
- **UI states:** drawer with selected/configured/auth-needed; per-provider load/error states.
- **Acceptance:** AC-PROVIDER-001.1 there is no "All" entry; AC-PROVIDER-001.2 after A->B->A the scroll anchor, filters and loaded pages of A equal those before; AC-PROVIDER-001.3 B's filters never appear in A; AC-PROVIDER-001.4 drawer entries are built from descriptors only; AC-PROVIDER-001.5 switching shows the target state within 300 ms (NFR-PERFORMANCE-009).
- **Dependencies:** M3, M4, provider system ([architecture](../architecture/provider-system.md)). **Tests:** RU state store keyed by provider; W drawer; E2E with Wallhaven + fixture-only test provider; MD.

### US-PROVIDER-002 Configure optional Wallhaven API key
- **Objective:** unlock features that need a key (sensitive content, account defaults) without being forced to. **FR:** FR-SETTINGS-002, -003, FR-PROVIDER-003..-005. **Target:** v0.1.0.
- **Preconditions:** user owns a Wallhaven API key.
- **Main flow:** drawer entry settings (or Settings > Providers > Wallhaven) -> paste key -> "Test" calls Wallhaven with the key -> success marks provider configured -> sensitive-content control becomes enabled (still off).
- **Alternatives:** remove key -> secure storage cleared, controls disabled again.
- **Errors:** 401 invalid key -> "key rejected", key not saved as valid (and a stale key is never sent: an invalid key yields 401 even on SFW calls); network error -> "could not verify", user may save anyway.
- **UI states:** empty, testing, valid, invalid, removed.
- **Acceptance:** AC-PROVIDER-002.1 key is stored only in secure storage; AC-PROVIDER-002.2 the key is masked after saving and never logged; AC-PROVIDER-002.3 without a key, NSFW/purity controls show disabled with a reason; AC-PROVIDER-002.4 removing the key removes it from memory and storage; AC-PROVIDER-002.5 app works fully without a key.
- **Dependencies:** M1 secure credential plumbing (ADR-0009), M3. **Tests:** RI 401 handling; RU redaction; W settings states; MD secure-storage persistence after restart.

## Search

### US-SEARCH-001 Search by text and tags
- **Objective:** find wallpapers by words and tags on the active provider. **FR:** FR-SEARCH-001..-003, -017..-019. **Target:** v0.1.0.
- **Main flow:** tap search bar -> type "mountain lake" -> submit -> new generation -> results; optional include/exclude terms entered as `+tag` / `-tag` chips where the provider supports them; tapping a tag chip in detail starts a tag search.
- **Alternatives:** empty query returns to the default feed; provider without include/exclude hides that control.
- **Errors:** invalid query -> typed invalid-query state; zero results -> no-results with "reset all".
- **Acceptance:** AC-SEARCH-001.1 query builder output for Wallhaven equals the documented parameters for each input; AC-SEARCH-001.2 the search text of provider A is not shown after switching to B; AC-SEARCH-001.3 search runs once per submit (no per-keystroke requests unless debounced and documented); AC-SEARCH-001.4 history entry is recorded on submit.
- **Dependencies:** M3, M5. **Tests:** RU builder table tests (every q form: tag, `-tag`, `+a +b`, `@user`, `id:`, `type:`, `like:`); RI fixtures; W search UI; E2E.

### US-SEARCH-002 Filter by resolution, orientation, ratio, format, category and sensitive content
- **Objective:** narrow results by technical properties. **FR:** FR-SEARCH-004..-011, -018. **Target:** v0.1.0.
- **Main flow:** open filter sheet -> controls displayed from capabilities (Wallhaven: minimum resolution `atleast`, exact resolutions, ratios, file type `type:`, categories general/anime/people, purity) -> apply -> chips appear -> results reload.
- **Alternatives:** orientation (Wallhaven has no native orientation param) is a `LocalRefinement` on loaded results (from item dimensions), labelled accordingly, unless portrait ratio lists are verified as accepted by the API; sensitive-content requires the key for NSFW.
- **Errors:** `RequiresAuth` control shown disabled with reason; incompatible combination (e.g. `id:` with other terms) prevented by the builder.
- **UI states:** filter sheet, active chips, local-refinement label ("Refining loaded results").
- **Acceptance:** AC-SEARCH-002.1 each control exists only if its capability is not `Unsupported`; AC-SEARCH-002.2 a `LocalRefinement` filter carries the visible label and never shows a total from the server; AC-SEARCH-002.3 purity defaults to SFW and NSFW cannot be enabled without credentials; AC-SEARCH-002.4 applying filters starts one new generation.
- **Dependencies:** M3, M5. **Tests:** RU builder per capability (bitmasks `100/101/111`, `atleast`, `resolutions`, `ratios`); W filter sheet from capability fixtures; E2E apply/clear.

### US-SEARCH-003 Clear one filter or reset everything
- **FR:** FR-SEARCH-015, -016. **Target:** v0.1.0.
- **Main flow:** tap x on a chip -> that filter is removed and the query re-runs once; "Reset all" -> query, filters and sort return to provider defaults.
- **Acceptance:** AC-SEARCH-003.1 removing a chip changes only that parameter; AC-SEARCH-003.2 reset restores the provider's default sort; AC-SEARCH-003.3 the other providers' state is untouched.
- **Alternatives/errors:** removing the last filter while offline keeps the cached results state. **UI states:** chips row, empty chips row hides. **Dependencies:** M5. **Tests:** RU state reducer; W chip row; E2E.

### US-SEARCH-004 Search history and saved searches
- **FR:** FR-SEARCH-013, -014. **Target:** history v0.1.0, saved searches v0.2.0.
- **Main flow:** focusing the search bar lists recent queries of the active provider -> tap to rerun -> delete one or clear all. (v0.2.0) "Save search" stores query+filters+sort under a name; Saved list per provider.
- **Alternatives:** history disabled in Settings > Privacy (clear all). **Errors:** storage failure -> non-blocking message.
- **Acceptance:** AC-SEARCH-004.1 history is per provider; AC-SEARCH-004.2 history is local and clearable; AC-SEARCH-004.3 duplicate consecutive queries are stored once; AC-SEARCH-004.4 (v0.2.0) a saved search restores filters exactly.
- **Dependencies:** M1 storage, M5. **Tests:** RU repository tests; W list; E2E.

### US-SEARCH-005 Related wallpapers
- **FR:** FR-SEARCH-012, FR-DETAIL-010. **Target:** v0.1.0 (Wallhaven `like:<id>`).
- **Main flow:** detail -> "Related" -> a new result list opens as a query on the same provider titled "Related to <id>".
- **Alternatives:** provider without related capability hides the action. **Errors:** same as search.
- **Acceptance:** AC-SEARCH-005.1 the action is absent when capability is `Unsupported`; AC-SEARCH-005.2 results come from the same provider only; AC-SEARCH-005.3 back returns to the origin list with its scroll position.
- **Dependencies:** M3, M6. **Tests:** RU builder `like:`; E2E.

## Colour

### US-COLOR-001 Search by colour with HEX/RGB and a picker (Wallhaven adaptation)
- **Objective:** find wallpapers with a given dominant colour. **FR:** FR-COLOR-001..-004, -007..-009, FR-SEARCH-009. **Target:** v0.1.0.
- **Preconditions:** active provider declares colour capability (Wallhaven: Native, closed set of 29).
- **Main flow:** open colour control -> enter HEX/RGB or pick visually -> app shows the nearest allowed Wallhaven colour next to the chosen one with the note "nearest available colour" -> search runs with that value -> loaded results are additionally ordered/filtered by distance between the chosen colour and each item's `colors[]` (labelled "refining loaded results") -> colour added to recent colours.
- **Alternatives:** chosen colour is already allowed -> exact; provider without colour support hides the control (e.g. Alpha Coders until v0.2.0 refinement).
- **Errors:** invalid HEX -> inline validation, no request.
- **UI states:** picker, mapped-colour note, chip showing the mapped colour.
- **Acceptance:** AC-COLOR-001.1 HEX `#FF0000` maps to the nearest of the 29 values by the documented metric (deterministic; table test); AC-COLOR-001.2 the request carries exactly one allowed value without `#`; AC-COLOR-001.3 UI shows both the chosen and the mapped colour; AC-COLOR-001.4 recent colours keep the last 12 distinct values; AC-COLOR-001.5 colour names/HEX are accessible to TalkBack.
- **Dependencies:** M1 colour engine slice, M3, M5. **Tests:** RU distance + mapping golden table (29 values); RU HEX/RGB parsing; RI colour query; W picker.

## Fit my screen

### US-DEVICE-001 See and filter by how well a wallpaper fits my screen
- **FR:** FR-DEVICE-001..-008. **Target:** v0.1.0.
- **Preconditions:** device resolution known (or overridden in settings).
- **Main flow:** detail shows badge (Perfect/Excellent/Compatible/Flexible/Any), crop % and a crop preview, plus a quality note when upscaled -> in the filter sheet "Fits my screen" with tolerance selector (<=3%, <=10%, <=25%, <=40%, any) -> for Wallhaven the app sends `atleast` and `ratios` where they express the tolerance, and refines locally the remainder.
- **Alternatives:** item without dimensions -> no badge ("unknown"); override device resolution in settings.
- **Errors:** device metrics unavailable -> feature hidden with a hint to set it manually.
- **Acceptance:** AC-DEVICE-001.1 for device 1080x2400 and image 1440x2560 the app shows Compatible, crop 20.0%, no upscaling; AC-DEVICE-001.2 for 1920x1080 it shows Any, crop 74.7%, upscale 2.22x; AC-DEVICE-001.3 for 1080x2400 it shows Perfect; AC-DEVICE-001.4 downloaded file bytes are identical to the original (checksum); AC-DEVICE-001.5 the local part of the filter carries the "refining loaded results" label.
- **Dependencies:** M1 (formulas in Rust), M5, M6. **Tests:** RU table tests from [requirements](requirements.md#fr-device-fit-my-screen) examples (all 6 + the 4x4 ratio matrix); W badge/preview; MD on two physical or emulated screen sizes.

## Detail

### US-DETAIL-001 Inspect a wallpaper
- **FR:** FR-DETAIL-001, -004..-011. **Target:** v0.1.0.
- **Main flow:** tap tile -> detail opens with the thumbnail, then the preview replaces it -> shows resolution, ratio, format, size, origin (provider name + visual id), tags, colour chips, fit badge, uploader/credit if provided -> actions: download, favorite, folder, related, open original post.
- **Alternatives:** fields unknown -> "Unknown"; detail request (Wallhaven `/w/<id>`) adds tags and uploader beyond the list item.
- **Errors:** item removed at origin (404) -> "no longer available" state; sensitive item without key (401) -> explanation.
- **Acceptance:** AC-DETAIL-001.1 origin is always visible; AC-DETAIL-001.2 "Open original post" opens the item's provider URL via `https` after validation; AC-DETAIL-001.3 unknown values never display "0" or empty; AC-DETAIL-001.4 transition from tile has no blank frame.
- **Dependencies:** M3, M6. **Tests:** RI detail fixture; W detail states; E2E.

### US-DETAIL-002 Fullscreen and zoom
- **FR:** FR-DETAIL-002, -003. **Target:** v0.1.0.
- **Main flow:** tap preview -> fullscreen, chrome hidden -> pinch/double-tap to zoom, pan within bounds -> tap toggles chrome -> back returns.
- **Alternatives:** rotate device keeps zoom state reasonably; reduced motion disables the transition animation.
- **Errors:** original too large to decode -> falls back to a downsampled version, never crashes (bounded memory).
- **Acceptance:** AC-DETAIL-002.1 zoom range at least 1x-4x and pan limited to image bounds; AC-DETAIL-002.2 memory stays under NFR-PERFORMANCE-005 with a 30 MP image; AC-DETAIL-002.3 decoding does not run on the UI isolate.
- **Dependencies:** M6. **Tests:** W gesture tests; MD large-image check.

## Download

### US-DOWNLOAD-001 Download the original
- **FR:** FR-DOWNLOAD-001, -002, -006..-008, -010, -012, -013. **Target:** v0.1.0.
- **Preconditions:** detail open; provider authorizes the download (Wallhaven: public `path`).
- **Main flow:** tap Download -> duplicate check -> Rust streams to a temp file with progress -> size and type validated -> file moved to the Android destination -> history entry with metadata -> success message with "open".
- **Alternatives:** original not offered -> best authorized variant, clearly labelled; Wi-Fi-only enabled on mobile data -> asks for confirmation.
- **Errors:** see US-DOWNLOAD-002.
- **UI states:** idle, queued, downloading with percent, validating, done, failed.
- **Acceptance:** AC-DOWNLOAD-001.1 final file size equals announced length and checksum is stored; AC-DOWNLOAD-001.2 no file is visible at the destination before validation; AC-DOWNLOAD-001.3 non-image payload is rejected; AC-DOWNLOAD-001.4 no storage permission beyond the platform storage mechanism is requested; AC-DOWNLOAD-001.5 there is no "download all"/batch control anywhere.
- **Dependencies:** M2, M6, [downloads](../architecture/downloads.md). **Tests:** RU temp-file/atomic move; RI fixture server (full, truncated, wrong type); E2E download; MD gallery visibility.

### US-DOWNLOAD-002 Cancel, retry and recover from failure
- **FR:** FR-DOWNLOAD-003, -004, -009, -011. **Target:** v0.1.0.
- **Main flow:** during progress tap Cancel -> partial removed -> state cancelled -> Retry restarts from zero (resume is not promised in v0.1.0).
- **Errors:** out of space -> specific message and cleanup; connection lost -> failed with Retry; app killed mid-download -> next start removes orphan temp files and marks the entry failed.
- **Acceptance:** AC-DOWNLOAD-002.1 after cancel/failure no temp or partial file remains; AC-DOWNLOAD-002.2 out-of-space shows a distinct message; AC-DOWNLOAD-002.3 retry on a failed item creates a fresh attempt record; AC-DOWNLOAD-002.4 orphans are cleaned on start.
- **Dependencies:** US-DOWNLOAD-001. **Tests:** RU/RI failure injection (truncate, ENOSPC simulation, cancel token); E2E kill-restart; W states.

### US-DOWNLOAD-003 Avoid duplicate downloads
- **FR:** FR-DOWNLOAD-005, FR-LIBRARY-011. **Target:** v0.1.0.
- **Main flow:** user taps Download on an item already downloaded -> dialog "Already downloaded on <date>" with Open / Download again / Cancel.
- **Acceptance:** AC-DOWNLOAD-003.1 detection by `(provider_id, external_id)`; AC-DOWNLOAD-003.2 "Download again" creates a new file name without overwriting; AC-DOWNLOAD-003.3 deleted file at destination is handled (entry marked missing, re-download allowed).
- **Dependencies:** M1, M6. **Tests:** RU repository; E2E.

## Library

### US-LIBRARY-001 Favorite a wallpaper
- **FR:** FR-LIBRARY-001, -007, -010, -011. **Target:** v0.1.0.
- **Main flow:** tap heart in grid/detail -> item saved with metadata snapshot and origin -> appears in Library > Favorites; tap again removes.
- **Errors:** storage failure -> heart reverts with message. **Offline:** works offline for already loaded items.
- **Acceptance:** AC-LIBRARY-001.1 heart state is consistent between grid, detail and library; AC-LIBRARY-001.2 saved item keeps origin, dimensions and source URL; AC-LIBRARY-001.3 unfavoriting does not delete a downloaded file.
- **Dependencies:** M1, M7. **Tests:** RU repo; W heart; E2E.

### US-LIBRARY-002 Organize into folders
- **FR:** FR-LIBRARY-002, -003. **Target:** v0.1.0.
- **Main flow:** detail > "Add to folder" -> sheet lists folders with checkboxes and "New folder" -> select several -> saved. Library > Folders: rename, delete, open.
- **Alternatives:** delete folder -> confirmation stating items are kept.
- **Errors:** duplicate folder name -> inline error; empty name rejected.
- **Acceptance:** AC-LIBRARY-002.1 an item can be in N folders and favorites; AC-LIBRARY-002.2 deleting a folder keeps all items and files; AC-LIBRARY-002.3 folder item counts update immediately.
- **Dependencies:** M7. **Tests:** RU repo (many-to-many); W sheet; E2E.

### US-LIBRARY-003 Browse, sort and query the library (also offline)
- **FR:** FR-LIBRARY-004, -005, -007, -009, -013. **Target:** v0.1.0.
- **Main flow:** Library tab -> items from all providers in one list, each tile marked with its provider -> sort by date added/name/provider/resolution -> filters: origin, folder, favorites, downloaded, orientation -> text query over stored metadata.
- **Alternatives:** airplane mode: everything works using cached thumbnails and downloaded files; items without cached thumbnail show a placeholder with the provider mark.
- **Acceptance:** AC-LIBRARY-003.1 the controls are labelled local (no "searching Wallhaven"); AC-LIBRARY-003.2 every tile shows its provider; AC-LIBRARY-003.3 works in airplane mode in E2E; AC-LIBRARY-003.4 10,000 items first screen < 100 ms (NFR-PERFORMANCE-008).
- **Dependencies:** M7. **Tests:** RU queries; RU benchmark; E2E offline.

### US-LIBRARY-004 Items that became unavailable
- **FR:** FR-LIBRARY-008. **Target:** v0.1.0.
- **Main flow:** user opens a saved item whose remote is gone or provider unreachable -> detail shows stored metadata and cached thumbnail with "Unavailable at origin" and, if downloaded, "Open file".
- **Errors:** no cached thumbnail and no file -> placeholder with metadata only.
- **Acceptance:** AC-LIBRARY-004.1 never crashes or removes the entry automatically; AC-LIBRARY-004.2 user can remove it manually; AC-LIBRARY-004.3 re-download attempt reports the typed error.
- **Dependencies:** M7. **Tests:** RI 404 handling; W state.

### US-LIBRARY-005 Download history
- **FR:** FR-LIBRARY-006, FR-DOWNLOAD-012. **Target:** v0.1.0.
- **Main flow:** Library > Downloads lists attempts (done/failed/cancelled) with date, origin, size; open file, retry failed, remove entry; "Clear history" (does not delete files).
- **Acceptance:** AC-LIBRARY-005.1 entries persist across restarts; AC-LIBRARY-005.2 clearing history never deletes image files; AC-LIBRARY-005.3 each entry shows origin.
- **Dependencies:** M6, M7. **Tests:** RU; E2E.

## Settings

### US-SETTINGS-001 Appearance and density
- **FR:** FR-SETTINGS-004, -005. **Target:** v0.1.0.
- **Main flow:** Settings > Appearance: Light / Dark / System; grid density; applied immediately and persisted.
- **Acceptance:** AC-SETTINGS-001.1 theme change applies without restart; AC-SETTINGS-001.2 System follows the OS; AC-SETTINGS-001.3 contrast meets NFR-ACCESSIBILITY-003 in both themes.
- **Dependencies:** M8, Material 3 Expressive theming. **Tests:** W theme; screenshots light/dark; MD.

### US-SETTINGS-002 Default provider and content preferences
- **FR:** FR-SETTINGS-001, -003. **Target:** v0.1.0.
- **Main flow:** choose default provider (only released providers) -> next launch opens it; content preferences per provider shown only if supported (Wallhaven: sensitive content toggle, off by default, disabled without key).
- **Acceptance:** AC-SETTINGS-002.1 default is Wallhaven on a fresh install; AC-SETTINGS-002.2 NSFW toggle is not reachable without credentials; AC-SETTINGS-002.3 preferences are per provider.
- **Dependencies:** M8. **Tests:** RU prefs; W; E2E restart.

### US-SETTINGS-003 Manage cache and privacy data
- **FR:** FR-SETTINGS-007, -008, FR-DOWNLOAD-011. **Target:** v0.1.0.
- **Main flow:** Settings > Storage shows cache size and cap -> Clear thumbnail cache; Privacy shows statement and buttons to clear search history, download history, all local data (confirmation).
- **Acceptance:** AC-SETTINGS-003.1 cache never exceeds the cap after eviction; AC-SETTINGS-003.2 clearing cache does not remove downloads or library entries; AC-SETTINGS-003.3 "clear all local data" requires confirmation and does not delete downloaded files unless explicitly chosen.
- **Dependencies:** M1, M8. **Tests:** RU cache LRU; E2E.

### US-SETTINGS-004 About, licences and attributions
- **FR:** FR-SETTINGS-009. **Target:** v0.1.0.
- **Main flow:** Settings > About: version/build from `project.toml` (`BuildConfig`), open-source licences list, provider credits (Wallhaven rules ask to attribute authors; per-provider text as specified in provider docs).
- **Acceptance:** AC-SETTINGS-004.1 version equals `versionName`/`versionCode` of the APK; AC-SETTINGS-004.2 licence list includes every bundled third-party licence (Fluent System Icons, Google Sans Flex, Rust crates, AndroidX/Compose); AC-SETTINGS-004.3 each shipped provider has its credits entry.
- **Dependencies:** M8, M9. **Tests:** W; release smoke compares version.

## Localization

### US-L10N-001 Use the app in English or Spanish
- **FR:** FR-L10N-001..-005. **Target:** v0.1.0.
- **Main flow:** first launch follows system language (es -> Spanish, en or others -> English); Settings > Language: System / English / Espanol -> applied immediately.
- **Acceptance:** AC-L10N-001.1 no hard-coded user strings (lint/test over generated arb coverage); AC-L10N-001.2 both locales have the same keys (CI check); AC-L10N-001.3 plural and byte-size formatting follow locale; AC-L10N-001.4 provider text is not translated.
- **Dependencies:** M0 (gen-l10n setup), M8. **Tests:** W per locale; CI arb parity check.

## Later versions

| Story | Summary | FR | Target |
|---|---|---|---|
| US-PROVIDER-003 | Alpha Coders: user enters a personal key (BYO), sees quota hints (30/min, 500/day), `invalid_page` at the 200-page cap shown as a cap; no shared key. | FR-PROVIDER-004, FR-SETTINGS-002, FR-PAGINATION-007 | [v0.2.0](../roadmap/v0.2.0.md) |
| US-PROVIDER-004 | Navigation restore after process death keeps query/filters/sort/seed/scroll per provider. | FR-PROVIDER-008 | v0.2.0 |
| US-LIBRARY-006 | Library shows cross-provider duplicate hints by checksum, never auto-merging. | FR-LIBRARY-012 | v0.2.0 |
| US-COLOR-002 | Local colour refinement extended: dominant colour extraction on cached images for providers without colour data. | FR-COLOR-006 | v0.2.0 |
| US-SEARCH-006 | Saved searches (see US-SEARCH-004). | FR-SEARCH-014 | v0.2.0 |
| US-COLOR-003 | Classifications (AMOLED, dark, light, vibrant, pastel, monochrome, warm, cool, high contrast), saved palettes, similar colours. | FR-COLOR-005, -010..-017 | [v0.3.0](../roadmap/v0.3.0.md) |
| US-DETAIL-003 | Per-item attribution and licence (CalyxOS per-file licence, NASA credit) in detail and library. | FR-DETAIL-007 | v0.3.0 |
| US-EXPLORE-004 | Browse a static catalogue (CalyxOS, SVS) with local index search and no paging. | FR-PAGINATION-008 | v0.3.0 |
| US-EXPLORE-005 | Daily wallpaper and keyword browse for Wallpapers.com (conditional). | FR-DOWNLOAD-015 | [v0.4.0](../roadmap/v0.4.0.md) |
| US-PROVIDER-005 | DeviantArt login with OAuth PKCE, download only when the artist allows (conditional). | FR-DOWNLOAD-015 | [v0.5.0](../roadmap/v0.5.0.md) |

These later stories get full detail (flow, errors, acceptance) when their version enters definition-of-ready ([definition of ready](../../.agents/checklists/definition-of-ready.md)).

## Related

[Requirements](requirements.md) - [User flows](user-flows.md) - [Traceability](traceability.md) - [Testing strategy](../engineering/testing-strategy.md)
