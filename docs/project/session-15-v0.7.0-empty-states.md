# Session 15: v0.7.0 empty states, rebuilt into the same release

Branch: `fix/empty-state-shapes` (on top of `chore/post-release-v0.7.0`), merged into `main`.
Version: `0.7.0`, `version_code` 9 (the first published APK was 8). Owner decision: correct the
first public release in place (same release, same tag name, same production key), not a v0.7.1.
Deliverables (not in Git): `build/deliverables/v0.7.0/empty-states-rebuild/`.

## Scope and result

| Item | Result |
|---|---|
| Shared state artwork | `StateArtwork` (`shared/components/StateViews.kt`) draws the filled Fluent glyph on a Material 3 Expressive shape (`MaterialShapes`, vector geometry) in a theme container colour. `StateArt` picks shape and tone per context; `EmptyState` and `ErrorState` use it |
| Coverage | Favourites, Collections, a collection, Downloads, Explore and search results with no match (`ExploreMessage(icon = …)`), hidden tags, provider key or account setup, viewer "image unavailable", every `ErrorState` |
| Layout | Library empty states respect the tab bar inset (they sat under it before); `EmptyState` and `ExploreMessage` scroll when large text does not fit; Downloads is centred like the other two sections |
| Accessibility | The artwork has no semantics: TalkBack reads the title (heading), the body and the action |
| Rules | Empty and error states are now filled-first (owner decision), recorded in `.agents/rules/design-system.md` and `docs/design/android-design-system.md` |

Store screenshots show no empty state and stay unchanged. The release title is now `v0.7.0`
(`publish_release.py` already names a release after its tag; the long title came from the manual
publication in session 14).

## Validation

- `EmptyStateTest` (instrumented): the action is reachable by scrolling in a short container at
  font scale 2; the non-scrolling variant renders inside a lazy list; the artwork adds no content
  description and only one heading.
- Emulator (API 37, debug build, isolated data): light, dark, AMOLED and Material You; font scale
  2.0 at 1080x2400 and at 720x1280 @320; the Downloads, Collections and "Reset filters" actions.
- Instrumented suite (API 37): 140 cases, 139 PASS and 1 SKIPPED (the opt-in live download E2E).
  The first run caught a regression: the scrolling `ErrorState` inside the viewer's failure card
  took the pager's swipe (`WallpaperPagerTest`); the viewer now passes `scrollable = false`.
- The OnePlus 15 was not connected: no physical-device check.

Release build, signing, update test and publication evidence: the owner report in the deliverables
folder and the GitHub release manifest.
