#!/usr/bin/env python3
"""Regex-based secret scan over tracked and untracked-not-ignored files (no network).

Allowlist: scripts/validation/secrets-allowlist.txt (one fnmatch path glob per line, `#` comments).
Test fixtures that need token-shaped strings must build them at runtime instead of committing them.
"""
from __future__ import annotations

import argparse
import fnmatch
import re
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.common import Findings, repo_root  # noqa: E402

PATTERNS = {
    "private key block": re.compile(r"-----BEGIN (?:RSA |EC |DSA |OPENSSH |PGP |ENCRYPTED )?PRIVATE KEY(?: BLOCK)?-----"),
    "GitHub token (gho_/ghp_/ghu_/ghs_/ghr_)": re.compile(r"\bgh[pousr]_[A-Za-z0-9]{30,}\b"),
    "GitHub fine-grained PAT": re.compile(r"\bgithub_pat_[A-Za-z0-9_]{40,}\b"),
    "AWS access key id": re.compile(r"\b(?:AKIA|ASIA)[0-9A-Z]{16}\b"),
    "Google API key": re.compile(r"\bAIza[0-9A-Za-z_-]{35}\b"),
    "Slack token": re.compile(r"\bxox[abprs]-[A-Za-z0-9-]{10,}\b"),
    "base64 JKS keystore (magic FEEDFEED)": re.compile(r"/u3\+7Q[A-Za-z0-9+/]{40,}"),
    "base64 JCEKS keystore (magic CECECECE)": re.compile(r"zs7Ozs[A-Za-z0-9+/]{40,}"),
    "keystore password assignment": re.compile(r"(?i)\b(?:store|key)Password\s*[=:]\s*(?!\$|\{|<|System\.|env|process|getenv|\"?\s*$)[^\s#]{4,}"),
}
FORBIDDEN_SUFFIXES = {".jks", ".keystore", ".p12", ".pfx", ".pem", ".key", ".der"}
FORBIDDEN_NAMES = {"key.properties", "local.properties", ".env"}
MAX_BYTES = 2_000_000


def list_files(root: Path) -> list[Path]:
    res = subprocess.run(["git", "-C", str(root), "ls-files", "-co", "--exclude-standard", "-z"],
                         capture_output=True)
    if res.returncode == 0:
        return [root / n for n in res.stdout.decode().split("\0") if n]
    skip = {".git", ".tools", "node_modules", "target", "build"}
    return [p for p in root.rglob("*") if p.is_file() and not (set(p.relative_to(root).parts) & skip)]


def load_allowlist(root: Path) -> list[str]:
    p = root / "scripts/validation/secrets-allowlist.txt"
    if not p.is_file():
        return []
    return [ln.strip() for ln in p.read_text(encoding="utf-8").splitlines()
            if ln.strip() and not ln.lstrip().startswith("#")]


def scan(root: Path, f: Findings, extra_allow: list[str] | None = None) -> int:
    allow = load_allowlist(root) + (extra_allow or [])
    scanned = 0
    for p in list_files(root):
        if not p.is_file():
            continue
        rel = str(p.relative_to(root))
        if any(fnmatch.fnmatch(rel, g) for g in allow):
            continue
        if p.suffix.lower() in FORBIDDEN_SUFFIXES or p.name in FORBIDDEN_NAMES:
            f.error(f"{rel}: forbidden file type/name (key material or local config must never be committed)")
            continue
        if p.stat().st_size > MAX_BYTES:
            continue
        data = p.read_bytes()
        if b"\0" in data[:4096]:
            if data[:4] in (b"\xfe\xed\xfe\xed", b"\xce\xce\xce\xce"):
                f.error(f"{rel}: binary Java keystore magic")
            continue
        scanned += 1
        text = data.decode("utf-8", errors="ignore")
        for label, rx in PATTERNS.items():
            for m in rx.finditer(text):
                line = text.count("\n", 0, m.start()) + 1
                f.error(f"{rel}:{line}: possible {label}")
    return scanned


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=str(repo_root()))
    ns = ap.parse_args(argv)
    f = Findings("secret scan")
    n = scan(Path(ns.root).resolve(), f)
    f.note(f"{n} text file(s) scanned")
    return f.finish()


if __name__ == "__main__":
    raise SystemExit(main())
