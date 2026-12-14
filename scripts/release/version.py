#!/usr/bin/env python3
"""SemVer 2.0.0 parsing/comparison, project.toml [android] version handling, versionCode policy."""
from __future__ import annotations

import argparse
import re
import sys
import tomllib
from dataclasses import dataclass
from functools import total_ordering
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.common import SEMVER_RE, die  # noqa: E402

ANDROID_TABLE_RE = re.compile(r"(?ms)^(\[android\][^\n]*\n)(.*?)(?=^\[|\Z)")
VERSION_NAME_RE = re.compile(r'(?m)^(version_name[ \t]*=[ \t]*)"[^"\n]*"')
VERSION_CODE_RE = re.compile(r'(?m)^(version_code[ \t]*=[ \t]*)"?\d+"?')


@total_ordering
@dataclass(frozen=True)
class SemVer:
    major: int
    minor: int
    patch: int
    pre: tuple = ()
    build: str = ""

    @classmethod
    def parse(cls, text: str) -> "SemVer":
        m = SEMVER_RE.match(text.strip())
        if not m:
            raise ValueError(f"not a valid SemVer 2.0.0 version: {text!r}")
        pre = tuple(m.group(4).split(".")) if m.group(4) else ()
        return cls(int(m.group(1)), int(m.group(2)), int(m.group(3)), pre, m.group(5) or "")

    def core(self) -> tuple:
        return (self.major, self.minor, self.patch)

    def _key(self):
        # No pre-release > any pre-release; numeric ids < alphanumeric ids; shorter set < longer.
        pre_key = [(0, int(i), "") if i.isdigit() else (1, 0, i) for i in self.pre]
        return (self.core(), 1 if not self.pre else 0, pre_key)

    def __eq__(self, other):  # build metadata is ignored for precedence
        return isinstance(other, SemVer) and self._key() == other._key()

    def __lt__(self, other):
        return self._key() < other._key()

    def __hash__(self):
        return hash(self._key())

    def __str__(self):
        s = f"{self.major}.{self.minor}.{self.patch}"
        if self.pre:
            s += "-" + ".".join(self.pre)
        return s + (f"+{self.build}" if self.build else "")

    @property
    def is_prerelease(self) -> bool:
        return bool(self.pre)

    def release_str(self) -> str:
        """Version without build metadata (what tags/changelog use)."""
        return str(SemVer(self.major, self.minor, self.patch, self.pre))


def parse_tag(tag: str) -> SemVer | None:
    if not tag.startswith("v"):
        return None
    try:
        return SemVer.parse(tag[1:])
    except ValueError:
        return None


def latest(versions: list) -> SemVer | None:
    parsed = [v if isinstance(v, SemVer) else SemVer.parse(v) for v in versions]
    return max(parsed) if parsed else None


def parse_project_text(text: str) -> tuple[SemVer, int]:
    """Return (version, versionCode) from project.toml `[android] version_name` / `version_code`."""
    try:
        android = tomllib.loads(text).get("android", {})
    except tomllib.TOMLDecodeError as exc:
        raise ValueError(f"project.toml is not valid TOML: {exc}") from None
    name, code = android.get("version_name"), android.get("version_code")
    if not isinstance(name, str):
        raise ValueError("project.toml [android] has no string 'version_name'")
    if not str(code).isdigit() or int(str(code)) < 1:
        raise ValueError(f"project.toml [android] version_code {code!r} must be a positive integer")
    sv = SemVer.parse(name)
    if sv.build:
        raise ValueError("version_name must not carry SemVer build metadata")
    return sv, int(str(code))


def read_project_version(path: Path) -> tuple[SemVer, int]:
    return parse_project_text(Path(path).read_text(encoding="utf-8"))


def write_project_version(text: str, version: SemVer, code: int) -> str:
    """Rewrite version_name/version_code inside the [android] table, leaving everything else byte-identical."""
    m = ANDROID_TABLE_RE.search(text)
    if not m:
        raise ValueError("project.toml has no [android] table to update")
    body = m.group(2)
    body, n1 = VERSION_NAME_RE.subn(rf'\g<1>"{version.release_str()}"', body, count=1)
    body, n2 = VERSION_CODE_RE.subn(rf'\g<1>"{code}"', body, count=1)
    if n1 != 1 or n2 != 1:
        raise ValueError("project.toml [android] must have version_name and version_code lines")
    return text[:m.start(2)] + body + text[m.end(2):]


def check_version_code(new_code: int, previous_codes: list) -> None:
    """versionCode must be strictly greater than every previously released one."""
    if new_code < 1:
        raise ValueError("versionCode must be >= 1")
    if previous_codes and new_code <= max(previous_codes):
        raise ValueError(f"versionCode {new_code} must be strictly greater than previous {max(previous_codes)}")


def check_bump(new: SemVer, new_code: int, prev: SemVer | None, prev_code: int | None) -> None:
    if prev is None:
        return
    if not new > prev:
        raise ValueError(f"version {new} must be greater than latest released {prev}")
    if prev_code is not None:
        check_version_code(new_code, [prev_code])


def tag_for(version: SemVer | str) -> str:
    return "v" + (version.release_str() if isinstance(version, SemVer) else str(version))


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("read")
    p.add_argument("--project", default="project.toml", help="project.toml holding [android] version_name/version_code")
    p = sub.add_parser("compare")
    p.add_argument("a")
    p.add_argument("b")
    p = sub.add_parser("check-bump")
    p.add_argument("--project", default="project.toml")
    p.add_argument("--latest", help="latest released version (X.Y.Z or vX.Y.Z)")
    p.add_argument("--latest-code", type=int)
    ns = ap.parse_args(argv)
    try:
        if ns.cmd == "read":
            v, code = read_project_version(ns.project)
            print(f"version={v.release_str()}\nversion_code={code}\ntag={tag_for(v)}")
        elif ns.cmd == "compare":
            a, b = SemVer.parse(ns.a.lstrip("v")), SemVer.parse(ns.b.lstrip("v"))
            print("lt" if a < b else "gt" if a > b else "eq")
        else:
            v, code = read_project_version(ns.project)
            prev = SemVer.parse(ns.latest.lstrip("v")) if ns.latest else None
            check_bump(v, code, prev, ns.latest_code)
            print("ok")
    except ValueError as exc:
        die(str(exc))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
