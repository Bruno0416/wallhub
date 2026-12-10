"""Markdown helpers: fence-aware link extraction, GitHub-style heading anchors."""
from __future__ import annotations

import re
from pathlib import Path

FENCE_RE = re.compile(r"^(\s*)(`{3,}|~{3,})(.*)$")
LINK_RE = re.compile(r"(?<!\!)\[(?:[^\]\\]|\\.)*\]\(\s*<?([^)\s>]+)>?(?:\s+\"[^\"]*\")?\s*\)")
IMG_RE = re.compile(r"\!\[(?:[^\]\\]|\\.)*\]\(\s*<?([^)\s>]+)>?(?:\s+\"[^\"]*\")?\s*\)")
REFDEF_RE = re.compile(r"^\s{0,3}\[[^\]]+\]:\s*<?(\S+?)>?(?:\s+.*)?$")
HEADING_RE = re.compile(r"^(#{1,6})\s+(.*?)\s*#*\s*$")


def strip_fences(text: str) -> tuple[str, list[tuple[str, str]]]:
    """Return (text with fenced blocks blanked, [(info, body)] of fenced blocks)."""
    out, blocks, cur, info, marker = [], [], [], "", None
    for line in text.splitlines():
        m = FENCE_RE.match(line)
        if marker is None:
            if m:
                marker, info, cur = m.group(2)[0] * len(m.group(2)), m.group(3).strip(), []
                out.append("")
            else:
                out.append(line)
        else:
            if m and m.group(2).startswith(marker[0]) and len(m.group(2)) >= len(marker) and not m.group(3).strip():
                blocks.append((info, "\n".join(cur)))
                marker = None
                out.append("")
            else:
                cur.append(line)
                out.append("")
    if marker is not None:
        blocks.append((info, "\n".join(cur)))
    return "\n".join(out), blocks


def strip_inline_code(line: str) -> str:
    return re.sub(r"`+[^`]*`+", "", line)


def links(text: str) -> list[str]:
    body, _ = strip_fences(text)
    found: list[str] = []
    for line in body.splitlines():
        line = strip_inline_code(line)
        found += LINK_RE.findall(line)
        found += IMG_RE.findall(line)
        m = REFDEF_RE.match(line)
        if m:
            found.append(m.group(1))
    return found


def slugify(heading: str) -> str:
    h = re.sub(r"!?\[([^\]]*)\]\([^)]*\)", r"\1", heading)  # links -> text
    h = re.sub(r"[`*_~]", "", h).strip().lower()
    h = re.sub(r"[^\w\- ]", "", h, flags=re.UNICODE)
    return h.replace(" ", "-")


def anchors(text: str) -> set[str]:
    body, _ = strip_fences(text)
    seen: dict[str, int] = {}
    result: set[str] = set()
    for line in body.splitlines():
        m = HEADING_RE.match(line)
        if not m:
            continue
        slug = slugify(m.group(2))
        n = seen.get(slug, 0)
        seen[slug] = n + 1
        result.add(slug if n == 0 else f"{slug}-{n}")
    return result


def is_external(target: str) -> bool:
    return bool(re.match(r"^(?:[a-zA-Z][a-zA-Z0-9+.-]*:|//)", target))


def resolve_target(src: Path, target: str, root: Path) -> tuple[Path | None, str]:
    """Return (file path or None for pure-anchor, anchor)."""
    from urllib.parse import unquote
    path_part, _, anchor = target.partition("#")
    path_part = unquote(path_part.split("?")[0])
    if not path_part:
        return None, anchor
    base = root if path_part.startswith("/") else src.parent
    return (base / path_part.lstrip("/")).resolve(), anchor
