"""Components sheet: the real Morph Expressive 1.0.0 components WallHub uses, drawn with WallHub token roles.

Each block is titled with the Morph class name. Geometry follows the tokens (shape.*, component.*, spacing.*) and Material 3
Expressive proportions. This is a visual specification drawn in SVG, not a screenshot of the Flutter widgets; Flutter
goldens replace it in v0.1.0.
"""
from system_lib import Svg, Theme, brand, px, tok, type_style

W, H = 1800, 2470
PAD, COLW, GUT = 40, 540, 50


def tw(s, size):
    return len(s) * size * 0.56


class Sheet:
    def __init__(self, mode):
        self.t = Theme(mode)
        self.mode = mode
        self.s = Svg(W, H)
        self.cur = [PAD, PAD, PAD]  # y cursor per column

    # --- layout helpers
    def col_x(self, c):
        return PAD + c * (COLW + GUT)

    def section(self, c, cls, note):
        t, s = self.t, self.s
        x, y = self.col_x(c), self.cur[c]
        import textwrap
        s.text(x, y + 14, cls if len(cls) < 68 else cls.split(" / ")[0] + " + more", 15, t("onSurface"), 700)
        lines = textwrap.wrap(note, 88)
        for i, ln in enumerate(lines):
            s.text(x, y + 32 + i * 15, ln, 11.5, t("onSurfaceVariant"), 400)
        self.cur[c] = y + 32 + len(lines) * 15 + 12
        return x, self.cur[c]

    def done(self, c, h):
        self.cur[c] += h + 34

    # --- drawing blocks
    def button(self, x, y, label, style, h=40, icon=None, variant="primary", w=None):
        t, s = self.t, self.s
        r = h / 2
        fam = {"primary": ("primary", "onPrimary", "primaryContainer", "onPrimaryContainer"),
               "secondary": ("secondary", "onSecondary", "secondaryContainer", "onSecondaryContainer"),
               "tertiary": ("tertiary", "onTertiary", "tertiaryContainer", "onTertiaryContainer"),
               "danger": ("danger", "onError", "errorContainer", "onErrorContainer"),
               "muted": ("onSurfaceVariant", "surface", "surfaceContainerHighest", "onSurfaceVariant")}[variant]
        base, on, cont, oncont = fam
        size, wt = type_style("labelLarge", True)
        n = tw(label, size) + 48 + (28 if icon else 0)
        w = w or n
        if style == "filled":
            s.rect(x, y, w, h, r, t(base)); fg = t(on)
        elif style == "tonal":
            s.rect(x, y, w, h, r, t(cont)); fg = t(oncont)
        elif style == "elevated":
            s.rect(x, y, w, h, r, t("surfaceContainerLow"), extra=s.shadow(1)); fg = t(base)
        elif style == "outlined":
            s.rect(x + .5, y + .5, w - 1, h - 1, r, "none", t("outline"), 1); fg = t(base)
        else:
            fg = t(base)
        cx = x + w / 2 + (14 if icon else 0)
        s.text(cx, y + h / 2 + size * 0.36, label, size, fg, wt, "middle")
        if icon:
            s.icon(icon, x + 24 + 9, y + h / 2, 18, fg)
        return w

    def chip(self, x, y, label, kind, selected=False, icon=None, trailing=None):
        t, s = self.t, self.s
        h = px("component.chip.height")
        r = px("shape.large") / 2 + 0  # chip radius token is shape.large (16) at height 32 -> pill
        size, wt = type_style("labelLarge")
        lead = 28 if (icon or (selected and kind == "filter")) else 0
        trail = 26 if trailing else 0
        w = tw(label, size) + 24 + lead + trail
        if selected:
            s.rect(x, y, w, h, r, t("secondaryContainer")); fg = t("onSecondaryContainer")
        elif kind == "suggestion":
            s.rect(x + .5, y + .5, w - 1, h - 1, r, t("surfaceContainerLow"), t("outlineVariant"), 1); fg = t("onSurfaceVariant")
        else:
            s.rect(x + .5, y + .5, w - 1, h - 1, r, "none", t("outlineVariant"), 1); fg = t("onSurfaceVariant")
        tx = x + 12 + lead + tw(label, size) / 2
        s.text(tx, y + h / 2 + size * 0.36, label, size, fg, wt, "middle")
        if selected and kind == "filter":
            s.icon("checkmark", x + 12 + 9, y + h / 2, 18, fg)
        elif icon:
            s.icon(icon, x + 12 + 9, y + h / 2, 18, t("primary"))
        if trailing:
            s.icon(trailing, x + w - 12 - 9, y + h / 2, 18, fg)
        return w

    def draw(self):
        t, s = self.t, self.s
        s.rect(0, 0, W, H, 0, t("surface"))
        s.text(PAD, 42, "WallHub component sheet", 28, t("onSurface"), 700)
        s.text(PAD, 66, f"Morph Expressive 1.0.0 components WallHub uses ({self.mode}). Concept, not final UI: "
               "drawn from tokens, replaced by Flutter goldens in v0.1.0.", 13, t("onSurfaceVariant"))
        self.cur = [96, 96, 96]
        self.col1(); self.col2(); self.col3()
        s.h = max(self.cur) + 10
        s.body.insert(0, "")  # keep order stable
        s.body[1] = s.body[1].replace(f'height="{H}"', f'height="{s.h:g}"')
        return s

    # ------------------------------------------------------------ column 1
    def col1(self):
        t, s = self.t, self.s
        x, y = self.section(0, "MorphButton + MorphButtonStyle", "filled / tonal / elevated / outlined / text; variants primary, secondary, tertiary, muted, danger; sizes xs 32, sm 40, md 56")
        w = self.button(x, y, "Download", "filled", icon="arrow_download")
        w2 = self.button(x + w + 12, y, "Folder", "tonal", icon="folder_add")
        self.button(x + w + w2 + 24, y, "Cancel", "text")
        y2 = y + 52
        w = self.button(x, y2, "Elevated", "elevated"); w2 = self.button(x + w + 12, y2, "Outlined", "outlined")
        self.button(x + w + w2 + 24, y2, "Remove", "tonal", variant="danger")
        self.button(x, y2 + 52, "Primary action (md, 56)", "filled", h=56, w=300)
        self.done(0, 52 + 52 + 56)

        x, y = self.section(0, "MorphIconButton + MorphAsyncButton", "xs..xl sizes, 48 dp touch target; async button turns into a progress state")
        for i, (ic, fill, filled) in enumerate([("heart", None, False), ("heart", "tonal", True), ("share", None, False),
                                                  ("more_vertical", None, False)]):
            cx = x + 24 + i * 64
            if fill == "tonal":
                s.circle(cx, y + 24, 20, t("secondaryContainer"))
            s.icon(ic, cx, y + 24, 24, t("onSecondaryContainer") if fill else t("onSurfaceVariant"), filled=filled)
        # async button (progress)
        s.rect(x + 280, y + 4, 150, 40, 20, t("primary"))
        s.circle(x + 306, y + 24, 9, "none", t("onPrimary"), 3)
        s.text(x + 372, y + 29, "Downloading", 13, t("onPrimary"), 700, "middle")
        self.done(0, 52)

        x, y = self.section(0, "MorphFab / MorphExtendedFab / MorphFabMenu", "sizes small 40, regular 56, medium 80, large 96; shape.large; elevation.level3")
        s.rect(x, y + 8, 56, 56, px("shape.large"), t("primaryContainer"), extra=s.shadow(3))
        s.icon("add", x + 28, y + 36, 24, t("onPrimaryContainer"))
        s.rect(x + 80, y + 24, 40, 40, px("shape.medium"), t("primaryContainer"))
        s.icon("add", x + 100, y + 44, 20, t("onPrimaryContainer"))
        s.rect(x + 144, y + 8, 160, 56, px("shape.large"), t("primaryContainer"), extra=s.shadow(3))
        s.icon("arrow_clockwise", x + 174, y + 36, 24, t("onPrimaryContainer"))
        s.text(x + 243, y + 41, "Refresh", 14, t("onPrimaryContainer"), 700, "middle")
        self.done(0, 72)

        x, y = self.section(0, "MorphChip + MorphChipType + MorphChipGroup", "assist / filter / input / suggestion; height 32 (48 hit), shape.large; selected = secondaryContainer + check")
        cx = x
        cx += self.chip(cx, y, "General", "filter", True) + 8
        cx += self.chip(cx, y, "Anime", "filter", False) + 8
        cx += self.chip(cx, y, "People", "filter", False) + 8
        cx = x; y += 44
        cx += self.chip(cx, y, "Sort: Date added", "assist", False, icon="arrow_sort") + 8
        cx += self.chip(cx, y, "1920x1080", "input", False, trailing="dismiss") + 8
        y += 44; cx = x
        cx += self.chip(cx, y, "landscape", "suggestion") + 8
        cx += self.chip(cx, y, "+ abstract", "suggestion")
        self.done(0, 44 * 2 + 32)

        x, y = self.section(0, "MorphSegmentedToggle / MorphSegmentedButton", "Library switch: Favourites, Collections, Downloads")
        w = 480; h = 40
        s.rect(x, y, w, h, h / 2, t("surfaceContainerHigh"))
        sw = (w - 8) / 3
        s.rect(x + 4, y + 4, sw, h - 8, (h - 8) / 2, t("secondaryContainer"))
        for i, lab in enumerate(["Favourites", "Collections", "Downloads"]):
            s.text(x + 4 + sw * i + sw / 2, y + 25, lab, 14, t("onSecondaryContainer") if i == 0 else t("onSurfaceVariant"), 700 if i == 0 else 500, "middle")
        y2 = y + 56
        for i, lab in enumerate(["Grid", "List"]):
            sx = x + i * 120
            s.rect(sx + .5, y2 + .5, 119, 39, 20 if False else 0, t("secondaryContainer") if i == 0 else "none", t("outline"), 1)
            s.text(sx + 60, y2 + 25, lab, 14, t("onSecondaryContainer") if i == 0 else t("onSurface"), 500, "middle")
        self.done(0, 56 + 40)

        x, y = self.section(0, "MorphSwitch / MorphCheckbox / MorphRadio / MorphSlider", "settings, filters sheet, grid density")
        s.rect(x, y + 4, 52, 32, 16, t("primary"))
        s.circle(x + 36, y + 20, 12, t("onPrimary"))
        s.icon("checkmark", x + 36, y + 20, 14, t("primary"))
        s.rect(x + 72, y + 4, 52, 32, 16, t("surfaceContainerHighest"), t("outline"), 2)
        s.circle(x + 88, y + 20, 8, t("outline"))
        s.rect(x + 160, y + 11, 18, 18, 2, t("primary")); s.icon("checkmark", x + 169, y + 20, 14, t("onPrimary"))
        s.rect(x + 190, y + 11, 18, 18, 2, "none", t("onSurfaceVariant"), 2)
        s.circle(x + 244, y + 20, 10, "none", t("primary"), 2); s.circle(x + 244, y + 20, 5, t("primary"))
        s.circle(x + 274, y + 20, 10, "none", t("onSurfaceVariant"), 2)
        s.rect(x + 310, y + 14, 180, 12, 6, t("secondaryContainer")); s.rect(x + 310, y + 14, 90, 12, 6, t("primary"))
        s.rect(x + 396, y + 4, 4, 32, 2, t("primary"))
        self.done(0, 40)

        x, y = self.section(0, "MorphTextField", "folder name, API key (Settings); error uses danger/error roles")
        s.rect(x, y, 400, 56, px("shape.extraSmall"), "none", t("outline"), 1)
        s.text(x + 16, y + 34, "Neon city", 16, t("onSurface"), 400)
        s.text(x + 12, y - 0, "", 1, t("onSurface"))
        s.rect(x + 12, y - 7, 66, 14, 0, t("surface"))
        s.text(x + 16, y + 4, "Folder name", 12, t("primary"), 500)
        s.text(x + 16, y + 74, "Supporting text", 12, t("onSurfaceVariant"))
        self.done(0, 82)

        x, y = self.section(0, "MorphBadge / MorphTooltip / MorphDivider", "provider badge uses an app-level ProviderBadge; Morph badge for counts")
        s.circle(x + 20, y + 20, 12, t("surfaceContainerHigh")); s.icon("arrow_download", x + 20, y + 20, 16, t("onSurfaceVariant"))
        s.rect(x + 22, y + 2, 16, 16, 8, t("error")); s.text(x + 30, y + 14, "3", 10, t("onError"), 700, "middle")
        s.rect(x + 70, y + 4, 150, 28, px("shape.extraSmall"), t("inverseSurface"))
        s.text(x + 145, y + 23, "Open in browser", 12, t("onInverseSurface"), 500, "middle")
        s.line(x + 250, y + 18, x + 540, y + 18, t("outlineVariant"), 1)
        self.done(0, 40)

    # ------------------------------------------------------------ column 2
    def col2(self):
        t, s = self.t, self.s
        x, y = self.section(1, "MorphAppBar / MorphSelectionAppBar / MorphToolbar", "app bar 64 dp, titleLarge, transparent over surface; selection mode uses secondaryContainer")
        s.rect(x, y, 400, 64, 0, t("surface"))
        s.icon("navigation", x + 28, y + 32, 24, t("onSurface"))
        s.label(x + 64, y + 40, "Wallhaven", "titleLarge", t("onSurface"))
        s.icon("search", x + 316, y + 32, 24, t("onSurfaceVariant")); s.icon("more_vertical", x + 360, y + 32, 24, t("onSurfaceVariant"))
        s.rect(x, y + 76, 400, 64, 0, t("secondaryContainer"))
        s.icon("dismiss", x + 28, y + 108, 24, t("onSecondaryContainer")); s.label(x + 64, y + 116, "3 selected", "titleLarge", t("onSecondaryContainer"))
        s.icon("heart", x + 316, y + 108, 24, t("onSecondaryContainer")); s.icon("folder_add", x + 360, y + 108, 24, t("onSecondaryContainer"))
        self.done(1, 140)

        x, y = self.section(1, "MorphSearchBar / MorphSearchAnchor", "56 dp, full shape, surfaceContainerHigh; label states the scope: Search Wallhaven")
        s.rect(x, y, 400, 56, 28, t("surfaceContainerHigh"))
        s.icon("search", x + 28, y + 28, 24, t("onSurfaceVariant"))
        s.label(x + 56, y + 34, "Search Wallhaven", "bodyLarge", t("onSurfaceVariant"))
        s.icon("options", x + 372, y + 28, 24, t("onSurfaceVariant"))
        self.done(1, 56)

        x, y = self.section(1, "MorphNavigationBar + MorphNavigationBarDestination", "80 dp, indicator 64 x 32 secondaryContainer, filled icon when active; Explore / Library / Colours")
        s.rect(x, y, 412, 80, 0, t("surfaceContainer"))
        for i, (ic, lab) in enumerate([("compass_northwest", "Explore"), ("image_multiple", "Library"), ("color", "Colours")]):
            cx = x + 412 / 6 * (2 * i + 1); act = i == 0
            if act:
                s.rect(cx - 32, y + 12, 64, 32, 16, t("secondaryContainer"))
            s.icon(ic, cx, y + 28, 24, t("onSecondaryContainer") if act else t("onSurfaceVariant"), filled=act)
            s.label(cx, y + 62, lab, "labelMedium", t("onSurface") if act else t("onSurfaceVariant"), "middle", act)
        self.done(1, 80)

        x, y = self.section(1, "MorphNavigationRail + MorphNavigationRailDestination", "medium / expanded widths replace the bar; 80 dp wide")
        s.rect(x, y, 80, 310, 0, t("surface"))
        s.rect(x + 12, y + 16, 56, 56, px("shape.large"), t("primaryContainer"))
        s.icon("add", x + 40, y + 44, 24, t("onPrimaryContainer"))
        for i, (ic, lab) in enumerate([("compass_northwest", "Explore"), ("image_multiple", "Library"), ("color", "Colours")]):
            cy = y + 96 + i * 72; act = i == 0
            if act:
                s.rect(x + 8, cy, 64, 32, 16, t("secondaryContainer"))
            s.icon(ic, x + 40, cy + 16, 24, t("onSecondaryContainer") if act else t("onSurfaceVariant"), filled=act)
            s.label(x + 40, cy + 48, lab, "labelMedium", t("onSurface") if act else t("onSurfaceVariant"), "middle", act)
        self.done(1, 310)

        x, y = self.section(1, "MorphNavigationDrawer + Destination + Section", "360 dp, destination 56 dp, selected = secondaryContainer pill; providers section, no All providers")
        s.rect(x, y, 360, 330, 0, t("surfaceContainerLow"))
        s.label(x + 28, y + 40, "Providers", "titleSmall", t("onSurfaceVariant"))
        s.rect(x + 12, y + 56, 336, 56, 28, t("secondaryContainer"))
        s.icon("globe", x + 40, y + 84, 24, t("onSecondaryContainer"), filled=True)
        s.label(x + 68, y + 90, "Wallhaven", "labelLarge", t("onSecondaryContainer"), emphasized=True)
        s.icon("settings", x + 320, y + 84, 24, t("onSecondaryContainer"))
        s.line(x + 28, y + 136, x + 332, y + 136, t("outlineVariant"), 1)
        for i, (ic, lab) in enumerate([("settings", "Settings"), ("info", "About and licences")]):
            cy = y + 152 + i * 56
            s.icon(ic, x + 40, cy + 28, 24, t("onSurfaceVariant")); s.label(x + 68, cy + 33, lab, "labelLarge", t("onSurfaceVariant"))
        self.done(1, 330)

        x, y = self.section(1, "MorphMenu / MorphDropdownMenu", "chip-to-menu for sort and options; elevation.level2, radius shape.extraSmall")
        s.rect(x, y, 220, 150, px("shape.extraSmall"), t("surfaceContainer"), extra=s.shadow(2))
        for i, (lab, sel) in enumerate([("Date added", True), ("Relevance", False), ("Favorites", False), ("Views", False)]):
            cy = y + 8 + i * 34
            if sel:
                s.rect(x + 4, cy, 212, 32, 4, t("secondaryContainer"))
            s.label(x + 16, cy + 21, lab, "labelLarge", t("onSecondaryContainer") if sel else t("onSurface"))
            if sel:
                s.icon("checkmark", x + 196, cy + 16, 18, t("onSecondaryContainer"))
        self.done(1, 150)

    # ------------------------------------------------------------ column 3
    def col3(self):
        t, s = self.t, self.s
        x, y = self.section(2, "MorphCard + MorphCardType", "elevated / filled / outlined; radius shape.medium (12); cards are rare, wallpapers are the content")
        for i, (typ, fill, st) in enumerate([("filled", t("surfaceContainerHighest"), None), ("outlined", "none", t("outlineVariant")),
                                              ("elevated", t("surfaceContainerLow"), None)]):
            cx = x + i * 178
            s.rect(cx + (.5 if st else 0), y + (.5 if st else 0), 170 - (1 if st else 0), 110 - (1 if st else 0), px("shape.medium"), fill, st, 1,
                   extra=s.shadow(1) if typ == "elevated" else "")
            s.label(cx + 14, y + 36, typ.capitalize(), "titleSmall", t("onSurface"))
            s.label(cx + 14, y + 56, "Collection", "bodySmall", t("onSurfaceVariant"))
        self.done(2, 110)

        x, y = self.section(2, "MorphList + MorphListItem (+ Avatar / Image)", "72 dp two-line rows: downloads, settings, provider list; trailing action")
        for i, (a, b, ic) in enumerate([("wallpaper_0412.jpg", "Downloading 64%", "arrow_download"), ("Neon city", "24 items", "folder"),
                                         ("Rate limited", "Retry in 40 s", "warning")]):
            cy = y + i * 72
            s.circle(x + 36, cy + 36, 20, t("primaryContainer") if i < 2 else t("errorContainer"))
            s.icon(ic, x + 36, cy + 36, 24, t("onPrimaryContainer") if i < 2 else t("onErrorContainer"))
            s.label(x + 76, cy + 32, a, "bodyLarge", t("onSurface")); s.label(x + 76, cy + 52, b, "bodyMedium", t("onSurfaceVariant"))
            s.icon("more_vertical", x + 500, cy + 36, 24, t("onSurfaceVariant"))
        self.done(2, 72 * 3)

        x, y = self.section(2, "MorphDialog + MorphDialogActions", "312 dp, radius shape.extraLarge (28), surfaceContainerHigh, scrim 32 %; elevation.level3")
        s.rect(x, y, 330, 190, px("shape.extraLarge"), t("surfaceContainerHigh"), extra=s.shadow(3))
        s.icon("error_circle", x + 165, y + 38, 24, t("secondary"))
        s.label(x + 165, y + 82, "Clear cache?", "headlineSmall", t("onSurface"), "middle")
        s.label(x + 24, y + 112, "Downloaded files and favourites stay.", "bodyMedium", t("onSurfaceVariant"))
        w = self.button(x + 150, y + 138, "Cancel", "text"); self.button(x + 150 + w + 8, y + 138, "Clear", "text")
        self.done(2, 190)

        x, y = self.section(2, "MorphBottomSheet + MorphBottomSheetHeader + DragHandle", "filters sheet; top radius shape.extraLarge, surfaceContainerLow, drag handle 32 x 4")
        s.rect(x, y, 412, 190, 0, t("surfaceContainerLow"))
        s.path(f"M{x} {y + 190} V{y + 28} A28 28 0 0 1 {x + 28} {y} H{x + 384} A28 28 0 0 1 {x + 412} {y + 28} V{y + 190} Z", t("surfaceContainerLow"))
        s.rect(x + 190, y + 10, 32, 4, 2, t("onSurfaceVariant"), opacity=0.4)
        s.label(x + 24, y + 56, "Filters", "titleLarge", t("onSurface"))
        s.label(x + 24, y + 86, "Categories", "labelLarge", t("onSurfaceVariant"))
        cx = x + 24
        for lab, sel in [("General", True), ("Anime", True), ("People", False)]:
            cx += self.chip(cx, y + 98, lab, "filter", sel) + 8
        self.button(x + 24, y + 140, "Apply", "filled")
        self.done(2, 190)

        x, y = self.section(2, "MorphSnackbar + MorphSnackbarHost", "inverseSurface, radius shape.small, action button; elevation.level3")
        s.rect(x, y, 380, 48, px("shape.small"), t("inverseSurface"), extra=s.shadow(3))
        s.label(x + 16, y + 29, "Added to Favourites", "bodyMedium", t("onInverseSurface"))
        s.label(x + 350, y + 29, "Undo", "labelLarge", t("inversePrimary"), "end", True)
        self.done(2, 48)

        x, y = self.section(2, "MorphProgressIndicator / MorphLoadingIndicator / MorphSkeleton", "linear and circular (flat or wavy), determinate for downloads; MorphRefreshIndicator for pull to refresh")
        s.rect(x, y + 6, 300, 4, 2, t("secondaryContainer")); s.rect(x, y + 6, 180, 4, 2, t("primary"))
        # wavy
        import math
        pts = []
        for i in range(0, 301, 3):
            pts.append(f"{x + i:.1f} {y + 32 + 3 * math.sin(i / 300 * 2 * math.pi * 6):.2f}")
        s.path("M" + " L".join(pts[:61]), "none", t("primary"), 4)
        s.path("M" + " L".join(pts[60:]), "none", t("secondaryContainer"), 4)
        s.circle(x + 350, y + 22, 18, "none", t("secondaryContainer"), 4)
        s.path(f"M{x + 350} {y + 4} A18 18 0 1 1 {x + 332} {y + 22}", "none", t("primary"), 4)
        s.rect(x + 400, y, 40, 40, 14, t("primaryContainer"))
        s.rect(x + 452, y + 4, 80, 14, px("shape.extraSmall"), t("surfaceContainerHighest"))
        s.rect(x + 452, y + 24, 56, 14, px("shape.extraSmall"), t("surfaceContainerHighest"))
        self.done(2, 54)

        x, y = self.section(2, "MorphCardContainerTransform / MorphPageIndicator / MorphCarousel", "behaviours rather than looks: see motion/README.md; page indicator for onboarding only")
        for i in range(4):
            s.circle(x + 10 + i * 20, y + 10, 4 if i else 5, t("primary") if i == 0 else t("outlineVariant"))
        self.done(2, 24)


def build(mode):
    return Sheet(mode).draw()
