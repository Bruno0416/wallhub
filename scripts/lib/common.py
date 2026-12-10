"""Shared helpers for CI/validation/release scripts (stdlib only)."""
from __future__ import annotations

import hashlib
import os
import re
import subprocess
import sys
from pathlib import Path

PASS, FAIL, BLOCKED, NA = "PASS", "FAIL", "BLOCKED", "NOT APPLICABLE"


def repo_root() -> Path:
    return Path(__file__).resolve().parents[2]


def artifact_slug(root: Path | None = None) -> str:
    """Distribution slug (`[project] name` in project.toml): artifact file names and the release
    manifest `product` field. The visible product name is `[product] name`; neither is used as an
    internal code identifier (ADR-0023)."""
    import tomllib

    data = tomllib.loads(((root or repo_root()) / "project.toml").read_text(encoding="utf-8"))
    slug = data.get("project", {}).get("name", "")
    if not re.fullmatch(r"[a-z][a-z0-9-]*", slug):
        die(f"project.toml: [project] name must be a lowercase slug, got {slug!r}")
    return slug


def sha256_file(path: Path | str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def run(cmd: list[str], *, check: bool = True, cwd: Path | str | None = None,
        env: dict | None = None, input_text: str | None = None) -> subprocess.CompletedProcess:
    return subprocess.run(cmd, check=check, cwd=cwd, env=env, input=input_text,
                          capture_output=True, text=True)


def set_output(name: str, value: str) -> None:
    """Append name=value to $GITHUB_OUTPUT when running in Actions (values are single-line)."""
    if "\n" in value:
        raise ValueError(f"multi-line output not supported for {name}")
    path = os.environ.get("GITHUB_OUTPUT")
    if path:
        with open(path, "a", encoding="utf-8") as fh:
            fh.write(f"{name}={value}\n")


def write_summary(markdown: str) -> None:
    path = os.environ.get("GITHUB_STEP_SUMMARY")
    if path:
        with open(path, "a", encoding="utf-8") as fh:
            fh.write(markdown + "\n")


def annotate(level: str, message: str) -> None:
    """Emit a GitHub workflow command annotation (level: error|warning|notice)."""
    msg = message.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")
    print(f"::{level}::{msg}")


class Findings:
    """Collects problems for a validator and prints a uniform report."""

    def __init__(self, name: str):
        self.name = name
        self.errors: list[str] = []
        self.notes: list[str] = []

    def error(self, msg: str) -> None:
        self.errors.append(msg)

    def note(self, msg: str) -> None:
        self.notes.append(msg)

    def finish(self, status_na: str | None = None) -> int:
        for n in self.notes:
            print(f"  note: {n}")
        if status_na and not self.errors:
            print(f"{NA}: {self.name}: {status_na}")
            return 0
        if self.errors:
            for e in self.errors:
                print(f"  - {e}")
            print(f"{FAIL}: {self.name} ({len(self.errors)} problem(s))")
            return 1
        print(f"{PASS}: {self.name}")
        return 0


SEMVER_RE = re.compile(
    r"^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)"
    r"(?:-((?:0|[1-9]\d*|\d*[A-Za-z-][0-9A-Za-z-]*)(?:\.(?:0|[1-9]\d*|\d*[A-Za-z-][0-9A-Za-z-]*))*))?"
    r"(?:\+([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?$"
)


def die(msg: str, code: int = 1) -> "None":
    print(f"error: {msg}", file=sys.stderr)
    raise SystemExit(code)
