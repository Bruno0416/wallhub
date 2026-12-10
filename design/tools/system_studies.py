"""Six conceptual phone studies (412 x 915 dp), light and dark. Colours come from the tokens; thumbnails are the
brand's own abstract wallpapers (design/brand/graphics/wallpapers), never real photos or provider content.
Every frame carries the caption "Concept, not final UI"."""
import subprocess
import tempfile
from pathlib import Path

from system_lib import (ROOT, Svg, Theme, brand, data_uri, has_icon, px, ref_color, render_to_png_bytes, tok, type_style)

PW, PH, CAP = 412, 915, 44
WP_DIR = ROOT / "design/brand/graphics/wallpapers"
WPS = ["tide", "quiet-fan", "fan-bloom", "chromatic-burst", "amoled-orbits"]
# Wallhaven's fixed colour palette (provider-declared capability data, docs/providers/wallhaven.md; not a WallHub colour).
_wp_cache = {}


def wallhaven_palette():
    import json
    return json.loads((ROOT / "design/system/product-studies/wallhaven-palette.json").read_text())["colors"]


def wp_uri(name):
    if name not in _wp_cache:
        png = render_to_png_bytes((WP_DIR / f"{name}.svg").read_text(), 420)
        with tempfile.NamedTemporaryFile(suffix=".png") as f:
            f.write(png); f.flush()
            jpg = subprocess.run(["magick", f.name, "-quality", "82", "jpeg:-"], capture_output=True, check=True).stdout
        _wp_cache[name] = "data:image/jpeg;base64," + __import__("base64").b64encode(jpg).decode()
    return _wp_cache[name]


def tw(s, size):
    return len(s) * size * 0.56


class Frame:
    def __init__(self, mode):
        self.mode = mode
        self.t = Theme(mode)
        self.s = Svg(PW, PH + CAP)
        self._wp_defs = {}

    # -------------------------------------------------- basic parts
    def bg(self, role="surface"):
        self.s.rect(0, 0, PW, PH, 0, self.t(role))

    def status_bar(self, color=None, y=0):
        t, s = self.t, self.s
        col = color or t("onSurface")
        s.label(20, y + 17, "9:41", "labelMedium", col, emphasized=True)
        s.icon("wifi_1", PW - 70, y + 12, 14, col, filled=True)
        s.icon("cellular_data_1", PW - 50, y + 12, 14, col, filled=True)
        s.icon("battery_10", PW - 28, y + 12, 16, col, filled=True)

    def gesture_bar(self, color=None, bg=None):
        s, t = self.s, self.t
        if bg:
            s.rect(0, PH - 24, PW, 24, 0, bg)
        s.rect((PW - 108) / 2, PH - 10, 108, 4, 2, color or t("onSurface"), opacity=0.9)

    def icon_btn(self, name, cx, cy, color=None, filled=False, container=None, size=24):
        s, t = self.s, self.t
        if container:
            s.circle(cx, cy, 20, container)
        s.icon(name, cx, cy, size, color or t("onSurfaceVariant"), filled=filled)

    def app_bar(self, title, leading="navigation", trailing=(), y=24, color=None, bg=None):
        t, s = self.t, self.s
        if bg:
            s.rect(0, y, PW, 64, 0, bg)
        col = color or t("onSurface")
        if leading:
            self.icon_btn(leading, 32, y + 32, col)
        s.label(72 if leading else 16, y + 40, title, "titleLarge", col)
        for i, ic in enumerate(reversed(trailing)):
            self.icon_btn(ic, PW - 32 - i * 48, y + 32, color or t("onSurfaceVariant"))

    def nav_bar(self, active):
        t, s = self.t, self.s
        top = PH - 24 - 80
        s.rect(0, top, PW, 104, 0, t("surfaceContainer"))
        items = [("compass_northwest", "Explore"), ("image_multiple", "Library"), ("color", "Colours")]
        for i, (ic, lab) in enumerate(items):
            cx = PW / 6 * (2 * i + 1); act = i == active
            if act:
                s.rect(cx - 32, top + 12, 64, 32, 16, t("secondaryContainer"))
            s.icon(ic, cx, top + 28, 24, t("onSecondaryContainer") if act else t("onSurfaceVariant"), filled=act)
            s.label(cx, top + 62, lab, "labelMedium", t("onSurface") if act else t("onSurfaceVariant"), "middle", act)
        self.gesture_bar()

    def search_bar(self, y, text="Search Wallhaven", leading="search", trailing="options", typed=False):
        t, s = self.t, self.s
        s.rect(16, y, PW - 32, 56, 28, t("surfaceContainerHigh"))
        s.icon(leading, 44, y + 28, 24, t("onSurface" if typed else "onSurfaceVariant"))
        s.label(72, y + 34, text, "bodyLarge", t("onSurface") if typed else t("onSurfaceVariant"))
        if trailing:
            s.icon(trailing, PW - 44, y + 28, 24, t("onSurfaceVariant"))

    def chip(self, x, y, label, selected=False, icon=None, trailing=None, disabled=False, kind="filter"):
        t, s = self.t, self.s
        h = px("component.chip.height")
        r = h / 2
        size, wt = type_style("labelLarge")
        lead = 26 if (icon or (selected and kind == "filter")) else 0
        trail = 24 if trailing else 0
        w = tw(label, size) + 24 + lead + trail
        op = tok("opacity.disabledContent") if disabled else None
        if selected:
            s.rect(x, y, w, h, r, t("secondaryContainer")); fg = t("onSecondaryContainer")
        else:
            s.rect(x + .5, y + .5, w - 1, h - 1, r, "none", t("outlineVariant"), 1, opacity=op); fg = t("onSurfaceVariant")
        s.text(x + 12 + lead + tw(label, size) / 2, y + h / 2 + size * 0.36, label, size, fg, wt, "middle", opacity=op)
        if selected and kind == "filter":
            s.icon("checkmark", x + 12 + 9, y + h / 2, 18, fg)
        elif icon:
            s.icon(icon, x + 12 + 9, y + h / 2, 18, fg, opacity=op)
        if trailing:
            s.icon(trailing, x + w - 12 - 9, y + h / 2, 18, fg, opacity=op)
        return w

    def button(self, x, y, label, style="filled", h=40, icon=None, w=None):
        t, s = self.t, self.s
        size, wt = type_style("labelLarge", True)
        w = w or tw(label, size) + 48 + (28 if icon else 0)
        if style == "filled":
            s.rect(x, y, w, h, h / 2, t("primary")); fg = t("onPrimary")
        elif style == "tonal":
            s.rect(x, y, w, h, h / 2, t("secondaryContainer")); fg = t("onSecondaryContainer")
        else:
            fg = t("primary")
        s.text(x + w / 2 + (14 if icon else 0), y + h / 2 + size * 0.36, label, size, fg, wt, "middle")
        if icon:
            s.icon(icon, x + 24 + 9, y + h / 2, 18, fg)
        return w

    # -------------------------------------------------- imagery
    def thumb(self, x, y, w, h, idx, r=None, fx=0.5, fy=0.3, zoom=1.0, heart=None, badge=None):
        """Abstract wallpaper crop. idx picks the wallpaper; fx/fy/zoom vary the crop."""
        s, t = self.s, self.t
        r = px("shape.thumbnail.comfortable") if r is None else r
        name = WPS[idx % len(WPS)]
        if name not in self._wp_defs:
            iid = f"wp{len(self._wp_defs)}"
            self._wp_defs[name] = iid
            s.defs.append(f'<image id="{iid}" width="420" height="933" xlink:href="{wp_uri(name)}" '
                          f'preserveAspectRatio="none"/>')
        iid = self._wp_defs[name]
        iw = max(w, h * 420 / 933) * zoom
        ih = iw * 933 / 420
        ox = x - (iw - w) * fx
        oy = y - (ih - h) * fy
        cid = s.clip_round(x, y, w, h, r)
        s.add(f'<g clip-path="url(#{cid})"><use xlink:href="#{iid}" transform="translate({ox:.1f} {oy:.1f}) '
              f'scale({iw / 420:.4f})"/></g>')
        if heart is not None:
            hx, hy = x + w - 22, y + 22
            s.circle(hx, hy, 16, self.t("ext.imageScrim"),
                     opacity=tok("opacity.badgeBackdrop"))
            s.icon("heart", hx, hy, 18, t("ext.onImage"), filled=heart)
        if badge:
            self.provider_badge(x + 8, y + h - 8 - 22, badge)

    def provider_badge(self, x, y, name):
        s, t = self.s, self.t
        size, wt = type_style("labelSmall", True)
        w = tw(name, size) + 16
        s.rect(x, y, w, 22, 11, t("ext.imageScrim"), opacity=tok("opacity.badgeBackdrop"))
        s.text(x + w / 2, y + 15, name, size, t("ext.onImage"), wt, "middle")
        return w

    def caption(self, num, name):
        s, t = self.s, self.t
        s.rect(0, PH, PW, CAP, 0, t("surfaceContainerLowest"))
        s.text(PW / 2, PH + 27, f"Concept, not final UI  ·  {num} {name}  ·  {self.mode}", 12, t("onSurfaceVariant"), 500, "middle")

    def finish(self, num, name):
        self.caption(num, name)
        return self.s


# ---------------------------------------------------------------------------------------------- screens
def explore_body(f, dim=False):
    t, s = f.t, f.s
    f.bg(); f.status_bar()
    f.app_bar("Wallhaven", "navigation", ("more_vertical",))
    f.search_bar(92)
    x = 16
    x += f.chip(x, 164, "Date added", icon="arrow_sort", kind="assist") + 8
    x += f.chip(x, 164, "General", True) + 8
    x += f.chip(x, 164, "Anime", True) + 8
    x += f.chip(x, 164, "People") + 8
    f.chip(x, 164, "1920x1080")
    gw, gh, gap = 186, 248, 8
    y0 = 212
    crops = [(0, .5, .35, 1.0), (1, .3, .2, 1.4), (2, .5, .5, 1.2), (3, .5, .3, 1.0), (4, .4, .5, 1.3), (0, .8, .7, 1.7)]
    for i, (wp, fx, fy, z) in enumerate(crops):
        cx = 16 + (i % 2) * (gw + gap); cy = y0 + (i // 2) * (gh + gap)
        f.thumb(cx, cy, gw, gh, wp, fx=fx, fy=fy, zoom=z, heart=(i == 1))
    f.nav_bar(0)


def study1(mode):
    f = Frame(mode); explore_body(f)
    return f.finish(1, "Explore")


def study2(mode):
    f = Frame(mode); explore_body(f)
    t, s = f.t, f.s
    s.rect(0, 0, PW, PH, 0, t("scrim"), opacity=tok("opacity.scrimModal"))
    dw = 340
    s.path(f"M0 0 H{dw - 16} A16 16 0 0 1 {dw} 16 V{PH - 16} A16 16 0 0 1 {dw - 16} {PH} H0 Z", t("surfaceContainerLow"))
    f.status_bar()
    s.label(28, 76, "Providers", "titleSmall", t("onSurfaceVariant"))
    rows = [("Wallhaven", "Ready · API key optional", True), ("Alpha Coders", "Key required", False), ("NASA SVS", "Ready", False)]
    y = 96
    for name, status, act in rows:
        if act:
            s.rect(12, y, dw - 24, 64, 32, t("secondaryContainer"))
        col = t("onSecondaryContainer") if act else t("onSurfaceVariant")
        s.icon("globe", 40, y + 32, 24, col, filled=act)
        s.label(68, y + 28, name, "labelLarge", t("onSecondaryContainer") if act else t("onSurface"), emphasized=act)
        s.label(68, y + 47, status, "bodySmall", col)
        s.icon("settings", dw - 44, y + 32, 24, col)
        y += 68
    s.label(28, y + 40, "Library", "titleSmall", t("onSurfaceVariant"))
    y += 52
    for ic, lab in [("heart", "Favourites"), ("folder", "Collections"), ("arrow_download", "Downloads")]:
        s.icon(ic, 40, y + 28, 24, t("onSurfaceVariant")); s.label(68, y + 33, lab, "labelLarge", t("onSurface"))
        y += 56
    s.line(28, y + 12, dw - 28, y + 12, t("outlineVariant"), 1)
    y += 24
    for ic, lab in [("settings", "Settings"), ("info", "About and licences")]:
        s.icon(ic, 40, y + 28, 24, t("onSurfaceVariant")); s.label(68, y + 33, lab, "labelLarge", t("onSurface"))
        y += 56
    s.label(28, PH - 70, "One provider at a time.", "bodySmall", t("onSurfaceVariant"))
    s.label(28, PH - 54, "Each keeps its own filters and pages.", "bodySmall", t("onSurfaceVariant"))
    f.gesture_bar()
    return f.finish(2, "Provider drawer")


def study3(mode):
    f = Frame(mode); t, s = f.t, f.s
    f.bg(); f.status_bar()
    s.rect(16, 36, PW - 32, 56, 28, t("surfaceContainerHigh"))
    s.icon("arrow_left", 44, 64, 24, t("onSurface"))
    s.label(72, 72, "mountain", "bodyLarge", t("onSurface"))
    s.rect(72 + 80, 52, 2, 24, 1, t("primary"))
    s.icon("dismiss", PW - 44, 64, 24, t("onSurfaceVariant"))
    s.label(16, 118, "Search Wallhaven", "titleSmall", t("primary"), emphasized=True)
    s.label(16, 136, "Results come from Wallhaven only. Filters are Wallhaven's own.", "bodySmall", t("onSurfaceVariant"))

    def group(y, title, chips):
        s.label(16, y, title, "labelLarge", t("onSurfaceVariant"), emphasized=True)
        x = 16; yy = y + 12
        for lab, sel, extra in chips:
            w = tw(lab, 14) + 24 + (26 if sel else 0) + (24 if extra == "lock" else 0)
            if x + w > PW - 16:
                x = 16; yy += 40
            f.chip(x, yy, lab, sel, trailing="lock_closed" if extra == "lock" else None, disabled=extra == "lock")
            x += w + 8
        return yy + 44
    y = 170
    y = group(y, "Categories", [("General", True, None), ("Anime", True, None), ("People", False, None)])
    y = group(y + 8, "Purity", [("SFW", True, None), ("Sketchy", False, None), ("NSFW (needs API key)", False, "lock")])
    y = group(y + 8, "Sort by", [("Relevance", True, None), ("Date added", False, None), ("Views", False, None),
                                  ("Favorites", False, None), ("Toplist", False, None), ("Random", False, None)])
    y = group(y + 8, "Resolution", [("At least 1920x1080", False, None), ("Exact", False, None), ("Ratio 16x9", False, None)])
    y += 14
    s.rect(16, y, PW - 32, 48, px("shape.medium"), t("ext.infoContainer"))
    s.icon("info", 40, y + 24, 20, t("ext.onInfoContainer"))
    s.label(60, y + 29, "Orientation is a local filter on loaded results.", "bodySmall", t("ext.onInfoContainer"))
    y += 76
    s.label(16, y, "Recent searches (on this device)", "labelLarge", t("onSurfaceVariant"), emphasized=True)
    for i, q in enumerate(["forest mist", "neon city", "minimal dark"]):
        yy = y + 14 + i * 52
        s.icon("history", 36, yy + 26, 24, t("onSurfaceVariant")); s.label(68, yy + 31, q, "bodyLarge", t("onSurface"))
        s.icon("arrow_left", PW - 32, yy + 26, 20, t("onSurfaceVariant"))
    f.button(PW - 16 - 128, PH - 24 - 72, "Search", "filled", h=56, w=128)
    f.gesture_bar()
    return f.finish(3, "Search within the active provider")


def study4(mode):
    f = Frame(mode); t, s = f.t, f.s
    f.bg(); f.status_bar()
    f.app_bar("Colours", None, ("info",))
    s.rect(16, 96, PW - 32, 60, px("shape.medium"), t("ext.infoContainer"))
    s.icon("globe", 40, 126, 22, t("ext.onInfoContainer"))
    s.label(64, 120, "Wallhaven colour filter", "labelLarge", t("ext.onInfoContainer"), emphasized=True)
    s.label(64, 140, "A fixed palette of 29 colours offered by the provider.", "bodySmall", t("ext.onInfoContainer"))
    s.label(16, 190, "Provider palette", "titleSmall", t("onSurfaceVariant"))
    cols = wallhaven_palette()
    n, sw, gap = 6, 52, 14
    left = (PW - (n * sw + (n - 1) * gap)) / 2
    sel = 20
    for i, hexv in enumerate(cols):
        cx = left + (i % n) * (sw + gap); cy = 208 + (i // n) * (sw + gap)
        s.rect(cx, cy, sw, sw, 14, hexv)
        s.rect(cx + .5, cy + .5, sw - 1, sw - 1, 14, "none", t("outlineVariant"), 1)
        if i == sel:
            s.rect(cx - 4, cy - 4, sw + 8, sw + 8, 18, "none", t("primary"), 3)
            s.icon("checkmark", cx + sw / 2, cy + sw / 2, 24, t("ext.onImage"))
    yb = 208 + 5 * (sw + gap) + 6
    s.label(16, yb + 10, "Matching wallpapers", "titleSmall", t("onSurfaceVariant"))
    tx = 16
    for i in range(3):
        f.thumb(tx, yb + 24, 122, 150, [3, 2, 0][i], fx=.5, fy=.4, zoom=1.2 + .2 * i)
        tx += 122 + 8
    f.nav_bar(2)
    return f.finish(4, "Colour selector (provider palette)")


def study5(mode):
    f = Frame(mode); t, s = f.t, f.s
    onimg = t("ext.onImage")
    f.thumb(0, 0, PW, PH, 3, r=0, fx=.5, fy=0, zoom=1.0)
    s.defs.append('<linearGradient id="gt" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#000" stop-opacity="0.45"/>'
                  '<stop offset="1" stop-color="#000" stop-opacity="0"/></linearGradient>'.replace("#000", t("ext.imageScrim")))
    s.defs.append('<linearGradient id="gb" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#000" stop-opacity="0"/>'
                  '<stop offset="0.45" stop-color="#000" stop-opacity="0.62"/><stop offset="1" stop-color="#000" stop-opacity="0.82"/>'
                  '</linearGradient>'.replace("#000", t("ext.imageScrim")))
    s.rect(0, 0, PW, 150, 0, "url(#gt)")
    s.rect(0, PH - 400, PW, 400, 0, "url(#gb)")
    f.status_bar(onimg)
    f.icon_btn("arrow_left", 32, 56, onimg)
    f.icon_btn("share", PW - 80, 56, onimg); f.icon_btn("more_vertical", PW - 32, 56, onimg)
    y = PH - 330
    f.provider_badge(16, y, "Wallhaven")
    s.label(16, y + 60, "Abstract waves", "headlineSmall", onimg, emphasized=True)
    s.label(16, y + 86, "3840 x 2160  ·  16:9  ·  PNG  ·  8.2 MB", "bodyMedium", onimg)
    s.label(16, y + 106, "Uploaded by a Wallhaven user  ·  1.2k favourites", "bodySmall", onimg)
    x = 16
    for lab in ["abstract", "gradient", "dark"]:
        w = tw(lab, 14) + 24
        s.rect(x + .5, y + 124.5, w - 1, 31, 16, "none", onimg, 1, opacity=0.6)
        s.text(x + w / 2, y + 145, lab, 14, onimg, 500, "middle")
        x += w + 8
    by = y + 176
    f.button(16, by, "Download", "filled", h=56, icon="arrow_download", w=176)
    for i, (ic, filled) in enumerate([("heart", False), ("folder_add", False), ("open", False)]):
        cx = 232 + 28 + i * 60
        s.circle(cx, by + 28, 24, t("ext.imageScrim"), opacity=tok("opacity.badgeBackdrop"))
        s.icon(ic, cx, by + 28, 24, onimg, filled=filled)
    f.gesture_bar(onimg)
    return f.finish(5, "Wallpaper detail")


def study6(mode):
    f = Frame(mode); t, s = f.t, f.s
    f.bg(); f.status_bar()
    f.app_bar("Library", None, ("search",))
    # segmented toggle
    sy = 96; w = PW - 32; h = 40
    s.rect(16, sy, w, h, h / 2, t("surfaceContainerHigh"))
    sw = (w - 8) / 3
    s.rect(20, sy + 4, sw, h - 8, (h - 8) / 2, t("secondaryContainer"))
    for i, lab in enumerate(["Favourites", "Collections", "Downloads"]):
        s.text(20 + sw * i + sw / 2, sy + 25, lab, 14, t("onSecondaryContainer") if i == 0 else t("onSurfaceVariant"), 700 if i == 0 else 500, "middle")
    s.label(16, 166, "Folders", "titleSmall", t("onSurfaceVariant"))
    fx = 16
    for i, (name, n) in enumerate([("Neon city", 24), ("Calm", 12), ("Space", 8)]):
        s.rect(fx, 178, 124, 110, px("shape.medium"), t("surfaceContainerHighest"))
        for j in range(4):
            f.thumb(fx + 8 + (j % 2) * 52, 186 + (j // 2) * 38, 48, 34, (i + j) % 5, r=6, fx=.5, fy=.4, zoom=1.2)
        fx += 132
    for i, (name, n) in enumerate([("Neon city", 24), ("Calm", 12), ("Space", 8)]):
        s.label(16 + i * 132, 306, f"{name}  ·  {n}", "labelMedium", t("onSurface"))
    s.label(16, 336, "Favourites", "titleSmall", t("onSurfaceVariant"))
    gw, gh = 186, 226
    badges = ["Wallhaven", "NASA SVS", "Wallhaven", "Alpha Coders"]
    crops = [(1, .4, .2, 1.3), (3, .5, .4, 1.1), (0, .6, .5, 1.5), (2, .5, .3, 1.2)]
    for i, (wp, fx_, fy_, z) in enumerate(crops):
        cx = 16 + (i % 2) * (gw + 8); cy = 348 + (i // 2) * (gh + 8)
        f.thumb(cx, cy, gw, gh, wp, fx=fx_, fy=fy_, zoom=z, heart=True, badge=badges[i])
    f.nav_bar(1)
    return f.finish(6, "Library: favourites and folders")


STUDIES = [("explore", "Explore", study1), ("drawer", "Provider drawer", study2), ("search", "Search", study3),
           ("colours", "Colour selector", study4), ("detail", "Detail", study5), ("library", "Library", study6)]
