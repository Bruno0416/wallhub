#!/usr/bin/env python3
"""Prepare a release: bump project.toml [android] (version_name + version_code) and move changelog entries
into `## [X.Y.Z] - date`. Refuses in bootstrap mode. Does not commit or push (the workflow does)."""
from __future__ import annotations

import argparse
import datetime
import subprocess
import sys
import tomllib
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.common import die  # noqa: E402
import changelog  # noqa: E402
import version as ver  # noqa: E402


def prepare(root: Path, new_version: str, date: str, commits: list, latest_released: str | None) -> dict:
    cfg = tomllib.loads((root / "project.toml").read_text(encoding="utf-8"))
    mode = cfg.get("project", {}).get("mode")
    if mode != "app":
        raise ValueError(f"release preparation is only allowed in mode 'app' (project.toml mode={mode!r})")
    new = ver.SemVer.parse(new_version)
    if new.build:
        raise ValueError("release version must not contain build metadata")
    project_file = root / "project.toml"
    cur, cur_code = ver.read_project_version(project_file)
    prev = ver.SemVer.parse(latest_released.lstrip("v")) if latest_released else None
    floor = max([v for v in (prev, cur) if v is not None], default=None)
    if floor is not None and not new > floor:
        raise ValueError(f"version {new} must be greater than {floor} (latest released / current project.toml)")
    new_code = cur_code + 1
    ver.check_version_code(new_code, [cur_code])
    clog = root / cfg.get("paths", {}).get("changelog", "CHANGELOG.md")
    new_text = changelog.release_section(clog.read_text(encoding="utf-8"), new.release_str(), date, commits)
    problems = changelog.validate(new_text, new.release_str())
    if problems:
        raise ValueError("generated changelog is invalid: " + "; ".join(problems))
    project_file.write_text(ver.write_project_version(project_file.read_text(encoding="utf-8"), new, new_code), encoding="utf-8")
    clog.write_text(new_text, encoding="utf-8")
    return {"version": new.release_str(), "version_code": new_code, "tag": ver.tag_for(new)}


def latest_tag(root: Path) -> str | None:
    res = subprocess.run(["git", "-C", str(root), "tag", "--list", "v*"], capture_output=True, text=True)
    vs = [t for t in res.stdout.split() if ver.parse_tag(t) and not ver.parse_tag(t).is_prerelease]
    return max(vs, key=lambda t: ver.parse_tag(t)) if vs else None


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--version", required=True)
    ap.add_argument("--date", default=datetime.date.today().isoformat())
    ap.add_argument("--root", default=str(Path(__file__).resolve().parents[2]))
    ap.add_argument("--since", help="tag/ref to generate from (default: latest vX.Y.Z tag, else full history)")
    ns = ap.parse_args(argv)
    root = Path(ns.root)
    try:
        since = ns.since or latest_tag(root)
        commits = changelog.git_commits(root, f"{since}..HEAD" if since else "HEAD")
        out = prepare(root, ns.version, ns.date, commits, since)
    except (ValueError, subprocess.CalledProcessError) as exc:
        die(str(exc))
    for k, v in out.items():
        print(f"{k}={v}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
