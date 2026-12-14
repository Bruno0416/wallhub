# Iconography

Which icon family WallHub uses inside the app, how, and which icon stands for which concept. The app icon is a
different subject: see [`design/android/`](../../android/README.md).

## Decision

**Fluent System Icons (Microsoft, MIT) through `fluent_icons_kit` 0.1.2, with the `FluentIcons.line` / `FluentIcons.filled`
accessors.** It is not a new dependency choice: `morph_expressive` 1.0.0 already depends on `fluent_icons_kit ^0.1.2`,
re-exports `FluentIcons`, and its own default glyphs (`MorphIcons`) are Fluent codepoints from the same fonts.
Choosing anything else would ship two icon families side by side.

## What was evaluated (verified in the local pub cache)

| Option | Verdict |
|---|---|
| **`fluent_icons_kit` 0.1.2 (Fluent System Icons, MIT)** | **Chosen.** Native `IconData` in two TrueType fonts (`FluentKitLine`, `FluentKitFilled`), 5,899 glyphs (2,930 line, 2,969 filled), every name verified below exists in both. Same family Morph uses internally. Licence: MIT (kit `LICENSE`) + upstream Microsoft MIT notice (`THIRD_PARTY_NOTICES.md`); must be reproduced in the app's licence screen. |
| Material Icons (built-in `Icons`, via `material_ui` 1.13.0) | Available (Morph components take `IconData`, so any `IconData` works), Apache-2.0. Rejected: a second family next to Morph's own Fluent glyphs; filled/outlined variants are separate names, not guaranteed for every glyph. |
| Material Symbols (variable font: weight/grade/optical size) | Not shipped by `material_ui`/`morph_expressive` as a package; would mean bundling a multi-megabyte variable font or a third-party package. Variable axes are attractive but not needed (below). Rejected for v0.1.0. |
| lucide, phosphor, hugeicons, iconly, solar, cupertino icons (also in the cache) | Third-party stroke/duotone sets; each would be a second family and add a dependency. Rejected. |

How Morph takes icons: widget parameters are `IconData` (for example `MorphChipToggle.icon`,
`MorphBottomSheetHeader.icon`, navigation destinations) or `Widget`; nothing requires a specific package. So the family is a
free choice, and Fluent is the one that matches the components' default glyphs.

## Rules

1. **Active = filled, inactive = outlined.** Navigation destinations, favourite toggles, selected chips: `FluentIcons.filled.x`
   when on/selected, `FluentIcons.line.x` otherwise. Where a glyph has no distinct filled drawing (`search`, `filter`,
   `arrow_sort`, `arrow_download`, `history`, `open`; see the sheet), selection is shown by the component container/colour,
   never by swapping to a different icon.
2. **Sizes (proposed tokens for the tokens agent; Morph's default is 24):** `icon.sm` 20 (chips, inline with body text),
   `icon.md` 24 (default: app bar, list leading, buttons), `icon.lg` 28 (navigation bar destinations, large buttons),
   `icon.xl` 40 (empty/error states). Touch targets stay 48 dp regardless of glyph size.
3. **Weight, grade, optical size:** the fonts are static. There is one stroke weight (Fluent Regular, about 1.5 px on the 24 px
   grid) and no axes. Do not fake weight with stroke or shadows. Emphasis comes from filled vs line and from colour roles.
4. **Colour:** icons take the colour of their role (`onSurface`, `onSurfaceVariant` equivalent, `primary` when active). Never a
   brand colour at full strength and never a provider colour. No gradients on icons.
5. **Alignment:** centre in a square box; next to text, align to the text's first-line centre, gap 8 dp (12 dp in lists).
   Do not nudge individual glyphs; if one looks off, report it upstream.
6. **Accessibility:** decorative icons next to a label are excluded from semantics; icon-only controls carry a localized
   `semanticLabel`/tooltip (`MorphTooltip`) and a 48 x 48 dp target. State is never conveyed by icon shape or colour alone
   (see [accessibility](../../../docs/design/accessibility.md)). Icons scale with `IconTheme`, not with text scale; layouts
   around them must still survive large text.
7. **Provider marks are not icons from this set.** A provider is shown by its display name and `ProviderBadge`; no
   provider logos are bundled (see product scope).
8. **Never** import the fonts by hand or hard-code codepoints in feature code: use `FluentIcons.line.<name>` /
   `FluentIcons.filled.<name>`.

## Concept map (all names verified to exist in both line and filled sets of `fluent_icons_kit` 0.1.2)

| WallHub concept | Icon name | Distinct filled drawing? | Note |
|---|---|---|---|
| Explore (home feed of the active provider) | `compass_northwest` | yes | |
| Search | `search` | no | |
| Providers (switcher, drawer section) | `globe` | yes | provider list, not a "search everywhere" metaphor |
| Filters | `filter` | no | chip row entry point; `options` (sliders) is the alternative for the full sheet |
| Colours (colour search / palette) | `color` | yes | |
| Resolution | `slide_size` | yes | |
| Orientation | `orientation` | yes | portrait/landscape glyph pair `rectangle_portrait` / `rectangle_landscape` can label the options |
| Sort | `arrow_sort` | no | |
| Favourites | `heart` | yes | the canonical on/off pair |
| Folders | `folder` (`folder_open` when expanded) | yes | |
| Downloads | `arrow_download` | no | |
| History | `history` | no | |
| Settings | `settings` | yes | |
| External link (open on the provider site) | `open` | no | |
| Info | `info` | yes | |
| Error | `error_circle` | yes | `warning` for recoverable warnings |
| Cache | `storage` | yes | `broom` for "clear cache"; `database` only for library data |

Other names used by Morph defaults and common actions (also verified): `add`, `dismiss`, `checkmark`, `delete`,
`more_vertical`, `arrow_left`, `chevron_right`, `share`, `cloud_off`, `wifi_off`, `arrow_clockwise`.

## Evidence

[`icon-sheet.png`](icon-sheet.png) renders line and filled for the 18 concepts above directly from the package fonts
(`design/tools/android_iconsheet.sh`; the script fails if a name is missing from either set). Inspected: all 18 glyphs are
recognisable and consistent in weight. Not done: an on-device rendering at 20/24/28 dp (needs the Flutter app, v0.1.0).
