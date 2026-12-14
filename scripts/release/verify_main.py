#!/usr/bin/env python3
"""Verify that a `main` commit is a legitimate promotion of `candidate`.

A promotion merge commit M has two parents: the previous main tip and the promoted candidate head C.
Because candidate is never back-synced from main and main only ever receives promotion merges,
M must be tree-identical to C (`git diff --quiet C M`). Optionally the "Candidate gate" check-run
on C must be green. C must be reachable from `candidate` (a commit nobody pushed to candidate cannot be
promoted). The single bootstrap root commit (no parents) is accepted only when its full SHA is given
explicitly (`--allow-root-sha`), never "any root".
"""
from __future__ import annotations

import argparse
import os
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.common import annotate, die, set_output, write_summary  # noqa: E402


def git(root: Path, *args: str) -> str:
    res = subprocess.run(["git", "-C", str(root), *args], capture_output=True, text=True)
    if res.returncode != 0:
        raise ValueError(f"git {' '.join(args)} failed: {res.stderr.strip()[:200]}")
    return res.stdout.strip()


def verify(root: Path, sha: str, *, allow_root_sha: str | None = None, client=None,
           candidate_ref: str | None = None) -> tuple[bool, str, str]:
    """Return (ok, reason, promoted_candidate_sha)."""
    full = git(root, "rev-parse", "--verify", f"{sha}^{{commit}}")
    parents = git(root, "rev-list", "--parents", "-n", "1", full).split()[1:]
    if not parents:
        if allow_root_sha and full == allow_root_sha.lower():
            return True, "bootstrap root commit (explicitly allowed SHA)", ""
        return False, "root commit not allowed (only the explicitly allowed bootstrap root SHA is accepted)", ""
    if len(parents) != 2:
        return False, f"main commit has {len(parents)} parent(s); only promotion merge commits (2 parents) are allowed", ""
    cand = parents[1]
    if git(root, "rev-parse", f"{full}^{{tree}}") != git(root, "rev-parse", f"{cand}^{{tree}}"):
        return False, f"tree of {full[:12]} differs from promoted candidate head {cand[:12]}", cand
    if candidate_ref is not None:
        probe = subprocess.run(["git", "-C", str(root), "merge-base", "--is-ancestor", cand, candidate_ref],
                               capture_output=True, text=True)
        if probe.returncode != 0:
            return False, f"promoted head {cand[:12]} is not an ancestor of {candidate_ref}", cand
    if client is not None:
        from promotion import gate_state
        ok, detail = gate_state(client.check_runs(cand))
        if not ok:
            return False, f"Candidate gate not green on promoted head {cand[:12]}: {detail}", cand
    return True, f"tree-identical to promoted candidate head {cand[:12]}", cand


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--sha", required=True)
    ap.add_argument("--root", default=".")
    ap.add_argument("--allow-root-sha", default="", help="full SHA of the one bootstrap root commit to accept")
    ap.add_argument("--candidate-ref", default="origin/candidate",
                    help="ref the promoted head must be an ancestor of (default origin/candidate)")
    ap.add_argument("--check-gate", action="store_true", help="also require Candidate gate success on the promoted head")
    ap.add_argument("--repo", default=os.environ.get("GITHUB_REPOSITORY", ""))
    ns = ap.parse_args(argv)
    client = None
    if ns.check_gate:
        if not ns.repo:
            die("--repo required with --check-gate")
        sys.path.insert(0, str(Path(__file__).resolve().parent))
        from promotion import PromotionClient
        client = PromotionClient(ns.repo)
    try:
        ok, reason, cand = verify(Path(ns.root), ns.sha, allow_root_sha=ns.allow_root_sha or None, client=client,
                                 candidate_ref=ns.candidate_ref or None)
    except ValueError as exc:
        annotate("error", str(exc))
        return 1
    set_output("promoted_candidate", cand)
    write_summary(f"### Main SHA verification\n\n- `{ns.sha[:12]}`: {'OK' if ok else 'FAILED'}: {reason}")
    print(("OK: " if ok else "FAILED: ") + reason)
    if not ok:
        annotate("error", reason)
    return 0 if ok else 1


if __name__ == "__main__":
    raise SystemExit(main())
