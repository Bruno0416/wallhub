#!/usr/bin/env python3
"""Keep-a-Changelog tooling driven by Conventional Commits.

- generate a release section from commits (public types only; internal types are excluded)
- validate that CHANGELOG.md has a well-formed, non-empty, unique `## [X.Y.Z] - date` section
- extract the section body: this EXACT text is the GitHub Release notes (CHANGELOG == release notes)
- move `Unreleased` content into a new version section, maintain compare links
"""
from __future__ import annotations

import argparse
import re
import subprocess
import sys
from dataclasses import dataclass
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.common import die  # noqa: E402
from version import SemVer  # noqa: E402

CATEGORIES = ["Added", "Changed", "Fixed", "Performance", "Security", "Removed"]
TYPE_TO_CATEGORY = {"feat": "Added", "fix": "Fixed", "perf": "Performance",
                    "design": "Changed", "revert": "Removed"}
INTERNAL_TYPES = {"docs", "ci", "chore", "test", "refactor", "style", "build"}
CC_RE = re.compile(r"^(?P<type>[a-z]+)(?:\((?P<scope>[^)]+)\))?(?P<bang>!)?:\s+(?P<desc>.+)$")
PR_SUFFIX = re.compile(r"\s+\(#\d+\)$")
SECTION_RE = re.compile(r"^## \[(?P<name>[^\]]+)\](?: - (?P<date>\d{4}-\d{2}-\d{2}))?\s*$", re.M)
LINK_RE = re.compile(r"^\[(?P<name>[^\]]+)\]:\s*(?P<url>\S+)\s*$", re.M)
TRAILER_RE = re.compile(r"^Changelog:\s*(?P<cat>\w+)\s*$", re.M | re.I)
UNRELEASED_PLACEHOLDER = "No unreleased changes."


@dataclass
class Commit:
    subject: str
    body: str = ""
    sha: str = ""


def classify(c: Commit) -> tuple[str, str, bool] | None:
    """Return (category, text, breaking) for a public change, or None when excluded."""
    m = CC_RE.match(PR_SUFFIX.sub("", c.subject.strip()))
    if not m:
        return None
    ctype, scope, desc = m.group("type"), m.group("scope"), m.group("desc").strip()
    breaking = bool(m.group("bang")) or bool(re.search(r"^BREAKING[ -]CHANGE:", c.body, re.M))
    tr = TRAILER_RE.search(c.body)
    if tr:
        cat = tr.group("cat").capitalize()
        if cat.lower() == "skip":
            return None
        if cat not in CATEGORIES:
            raise ValueError(f"commit {c.sha[:8] or c.subject!r}: unknown Changelog trailer {cat!r}")
    elif scope and scope.lower() == "security":
        cat = "Security"
    elif ctype in TYPE_TO_CATEGORY:
        cat = TYPE_TO_CATEGORY[ctype]
    elif ctype in INTERNAL_TYPES and breaking:
        cat = "Changed"
    else:
        return None
    desc = desc[0].upper() + desc[1:]
    return cat, desc, breaking


def collect(commits: list) -> dict:
    out: dict = {c: [] for c in CATEGORIES}
    for c in commits:
        r = classify(c)
        if r is None:
            continue
        cat, text, breaking = r
        entry = f"**BREAKING:** {text}" if breaking else text
        if entry not in out[cat]:
            out[cat].append(entry)
    return out


def render_body(entries: dict) -> str:
    parts = []
    for cat in CATEGORIES:
        items = entries.get(cat) or []
        if items:
            # breaking entries first within a category
            items = sorted(items, key=lambda s: (not s.startswith("**BREAKING:**")))
            parts.append(f"### {cat}\n\n" + "\n".join(f"- {i}" for i in items))
    return "\n\n".join(parts)


def generate_section(version: str, date: str, commits: list) -> str:
    SemVer.parse(version)
    body = render_body(collect(commits))
    if not body:
        raise ValueError("no user-facing changes since the previous release; refusing to create an empty section")
    return f"## [{version}] - {date}\n\n{body}\n"


# ---- parsing ----------------------------------------------------------------------------------

def sections(text: str) -> list:
    """[(name, date, body)] in document order. Body excludes the trailing link block."""
    ms =list(SECTION_RE.finditer(text))
    result = []
    for i, m in enumerate(ms):
        end = ms[i + 1].start() if i + 1 < len(ms) else len(text)
        body = text[m.end():end]
        body = re.sub(r"(?m)^\[[^\]]+\]:\s*\S+\s*$", "", body).strip("\n")
        result.append((m.group("name"), m.group("date"), body.strip()))
    return result


def validate(text: str, version: str, repo_url: str | None = None) -> list:
    problems = []
    secs = sections(text)
    names = [s[0] for s in secs]
    for n in {n for n in names if names.count(n) > 1}:
        problems.append(f"duplicate changelog section [{n}]")
    found = [s for s in secs if s[0] == version]
    if not found:
        problems.append(f"CHANGELOG.md has no '## [{version}] - YYYY-MM-DD' section")
        return problems
    _, date, body = found[0]
    if not date:
        problems.append(f"section [{version}] has no release date")
    if not body or not re.search(r"^- \S", body, re.M):
        problems.append(f"section [{version}] has no entries")
    for m in re.finditer(r"^### (.+)$", body, re.M):
        if m.group(1).strip() not in CATEGORIES:
            problems.append(f"section [{version}] has unknown category '### {m.group(1).strip()}'")
    versions = [n for n in names if n.lower() != "unreleased"]
    parsed = []
    for n in versions:
        try:
            parsed.append(SemVer.parse(n))
        except ValueError:
            problems.append(f"section [{n}] is not a valid SemVer version")
    if parsed != sorted(parsed, reverse=True):
        problems.append("version sections are not in descending SemVer order")
    if repo_url:
        links = {m.group("name"): m.group("url") for m in LINK_RE.finditer(text)}
        if version not in links:
            problems.append(f"missing compare link '[{version}]: {repo_url}/...' at the end of CHANGELOG.md")
    return problems


def extract(text: str, version: str) -> str:
    for name, _, body in sections(text):
        if name == version:
            if not body:
                raise ValueError(f"section [{version}] is empty")
            return body + "\n"
    raise ValueError(f"CHANGELOG.md has no section [{version}]")


def _split_unreleased(text: str):
    ms = list(SECTION_RE.finditer(text))
    unrel = next((m for m in ms if m.group("name").lower() == "unreleased"), None)
    if unrel is None:
        raise ValueError("CHANGELOG.md has no '## [Unreleased]' section")
    idx = ms.index(unrel)
    end = ms[idx + 1].start() if idx + 1 < len(ms) else len(text)
    return unrel, end


def parse_entries(body: str) -> dict:
    entries: dict = {c: [] for c in CATEGORIES}
    cur = None
    for line in body.splitlines():
        h = re.match(r"^### (.+?)\s*$", line)
        if h:
            cur = h.group(1) if h.group(1) in CATEGORIES else None
        elif cur and line.startswith("- "):
            entries[cur].append(line[2:].strip())
    return entries


def release_section(text: str, version: str, date: str, commits: list) -> str:
    """Return CHANGELOG text with Unreleased entries + generated entries moved to [version]."""
    SemVer.parse(version)
    if any(s[0] == version for s in sections(text)):
        raise ValueError(f"CHANGELOG.md already has a section [{version}]")
    unrel, end = _split_unreleased(text)
    manual = parse_entries(text[unrel.end():end])
    gen = collect(commits)
    merged = {c: list(manual[c]) + [e for e in gen[c] if e not in manual[c]] for c in CATEGORIES}
    body = render_body(merged)
    if not body:
        raise ValueError("no user-facing changes (empty Unreleased and no public commits); refusing empty release")
    new = (text[:unrel.end()] + f"\n{UNRELEASED_PLACEHOLDER}\n\n## [{version}] - {date}\n\n{body}\n\n"
           + text[end:].lstrip("\n"))
    return new


def update_links(text: str, repo_url: str, tag_prefix: str = "v") -> str:
    """Rebuild the compare-link block from the version sections present."""
    names = [s[0] for s in sections(text)]
    vers = [n for n in names if n.lower() != "unreleased"]
    text = re.sub(r"(?m)^\[[^\]]+\]:\s*\S+\s*$\n?", "", text).rstrip("\n") + "\n\n"
    lines = []
    first = vers[0] if vers else None
    lines.append(f"[Unreleased]: {repo_url}/compare/{tag_prefix}{first}...HEAD" if first
                 else f"[Unreleased]: {repo_url}/commits")
    for i, v in enumerate(vers):
        if i + 1 < len(vers):
            lines.append(f"[{v}]: {repo_url}/compare/{tag_prefix}{vers[i + 1]}...{tag_prefix}{v}")
        else:
            lines.append(f"[{v}]: {repo_url}/releases/tag/{tag_prefix}{v}")
    return text + "\n".join(lines) + "\n"


def git_commits(root: Path, rev_range: str) -> list:
    res = subprocess.run(["git", "-C", str(root), "log", "--no-merges", "--format=%H%x1f%s%x1f%b%x1e", rev_range],
                         capture_output=True, text=True, check=True)
    commits = []
    for rec in res.stdout.split("\x1e"):
        rec = rec.strip("\n")
        if not rec:
            continue
        sha, subject, body = (rec.split("\x1f") + ["", ""])[:3]
        commits.append(Commit(subject, body, sha))
    return commits


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest="cmd", required=True)
    v = sub.add_parser("validate")
    v.add_argument("--changelog", default="CHANGELOG.md")
    v.add_argument("--version", required=True)
    v.add_argument("--repo-url")
    e = sub.add_parser("extract")
    e.add_argument("--changelog", default="CHANGELOG.md")
    e.add_argument("--version", required=True)
    e.add_argument("--output", help="write notes here (default stdout)")
    g = sub.add_parser("generate")
    g.add_argument("--version", required=True)
    g.add_argument("--date", required=True)
    g.add_argument("--range", required=True, help="git revision range, e.g. v0.1.0..HEAD")
    g.add_argument("--root", default=".")
    ns = ap.parse_args(argv)
    try:
        if ns.cmd == "validate":
            problems = validate(Path(ns.changelog).read_text(encoding="utf-8"), ns.version, ns.repo_url)
            for p in problems:
                print(f"error: {p}", file=sys.stderr)
            return 1 if problems else 0
        if ns.cmd == "extract":
            notes = extract(Path(ns.changelog).read_text(encoding="utf-8"), ns.version)
            if ns.output:
                Path(ns.output).write_text(notes, encoding="utf-8")
            else:
                sys.stdout.write(notes)
        else:
            sys.stdout.write(generate_section(ns.version, ns.date, git_commits(Path(ns.root), ns.range)))
    except (ValueError, OSError, subprocess.CalledProcessError) as exc:
        die(str(exc))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
