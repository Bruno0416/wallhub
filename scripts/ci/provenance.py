#!/usr/bin/env python3
"""Tree-provenance decisions that let CI skip work that was already validated (stdlib + `gh`).

Every decision FAILS CLOSED: any missing evidence, API error or surprise returns the expensive answer
(`reuse=false`, `scope=full`, `tree_identical=false`) and never raises. The exit code is 0 unless the
command line is wrong; the decision travels as step outputs.

  candidate-push --sha X      push to candidate. `reuse=true` + `reuse_source=<PR head sha>` only when X is the
                              squash commit of a merged same-repository PR into candidate whose head tree equals
                              the tree of X and whose head carries a green "Candidate gate" (github-actions app).
                              Equal tree = the exact content that passed the full battery.
  pr-scope --head H           pull request into candidate. `scope=docs` + `scope_base=<tip>` only when the current
                              candidate tip has a green "Candidate gate" and H differs from it exclusively in
                              documentation paths, so the code was already validated at the tip.
  promotion-tree --head H     pull request into main. `tree_identical=true` only when the checked-out merge result
                              has the same tree as the candidate head H (what verify_main.py asserts after merge).

Environment: GH_TOKEN (read-only token is enough), GITHUB_REPOSITORY.
"""
from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys
import time
from dataclasses import dataclass, field
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(SCRIPTS))
sys.path.insert(0, str(SCRIPTS / "release"))
from lib.common import annotate, set_output, write_summary  # noqa: E402
from lib.gh import Gh  # noqa: E402
from promotion import gate_state  # noqa: E402

CANDIDATE = "candidate"
SHA_RE = re.compile(r"^[0-9a-f]{40}$")

# Paths that can never change the built app or the checks that guard it. Documentation only: scripts/, .github/
# workflows, design/ (tokens feed generated sources) and anything under android/ or rust/ always take the full path.
DOCS_PREFIXES = ("docs/", ".agents/", ".github/ISSUE_TEMPLATE/")
DOCS_FILES = frozenset({".github/PULL_REQUEST_TEMPLATE.md"})


@dataclass
class Decision:
    fields: dict
    reason: str
    notes: list = field(default_factory=list)


class GitHubReader:
    """The only GitHub reads provenance needs (all GET)."""

    def __init__(self, repo: str, gh: Gh | None = None):
        self.repo = repo
        self.gh = gh or Gh(repo)

    def pulls_for_commit(self, sha: str) -> list:
        return self.gh.api("GET", f"repos/{{repo}}/commits/{sha}/pulls?per_page=100", paginate=True) or []

    def commit_tree(self, sha: str) -> str:
        return self.gh.api("GET", f"repos/{{repo}}/git/commits/{sha}")["tree"]["sha"]

    def check_runs(self, sha: str) -> list:
        data = self.gh.api("GET", f"repos/{{repo}}/commits/{sha}/check-runs?per_page=100", paginate=True)
        runs: list = []
        for page in data or []:
            runs.extend(page.get("check_runs", []) if isinstance(page, dict) else [])
        return runs


def git(root: Path, *args: str) -> str:
    res = subprocess.run(["git", "-C", str(root), *args], capture_output=True, text=True)
    if res.returncode != 0:
        raise ValueError(f"git {' '.join(args)} failed: {res.stderr.strip()[:200]}")
    return res.stdout.strip()


def is_docs_path(path: str) -> bool:
    if "/" not in path:
        return path.endswith(".md")  # root-level Markdown (README, AGENTS, CHANGELOG, ...)
    return path.startswith(DOCS_PREFIXES) or path in DOCS_FILES


def decide_reuse(root: Path, sha: str, client, repo: str, *, attempts: int = 4, delay: float = 5.0,
                 sleep=time.sleep) -> Decision:
    def no(reason: str) -> Decision:
        return Decision({"reuse": "false", "reuse_source": ""}, reason)

    if not SHA_RE.match(sha):
        return no(f"not a full commit SHA: {sha!r}")
    try:
        tree = git(root, "rev-parse", f"{sha}^{{tree}}")
        pulls = client.pulls_for_commit(sha)
        for _ in range(attempts - 1):  # the commit/PR association is eventually consistent right after a merge
            if pulls:
                break
            sleep(delay)
            pulls = client.pulls_for_commit(sha)
        if not pulls:
            return no("no pull request is associated with this commit (direct push or unknown origin)")
        why: list = []
        for pr in pulls:
            label = f"PR #{pr.get('number')}"
            head, base = pr.get("head") or {}, pr.get("base") or {}
            head_sha = str(head.get("sha") or "")
            if not pr.get("merged_at"):
                why.append(f"{label}: not merged")
            elif base.get("ref") != CANDIDATE:
                why.append(f"{label}: base is {base.get('ref')!r}, not {CANDIDATE!r}")
            elif pr.get("merge_commit_sha") != sha:
                why.append(f"{label}: merge commit is not this commit")
            elif (head.get("repo") or {}).get("full_name") != repo:
                why.append(f"{label}: head repository is not {repo}")
            elif not SHA_RE.match(head_sha):
                why.append(f"{label}: head SHA unknown")
            else:
                head_tree = client.commit_tree(head_sha)
                if head_tree != tree:
                    why.append(f"{label}: head tree {head_tree[:12]} differs from pushed tree {tree[:12]} "
                               "(base moved or squash changed content)")
                    continue
                ok, detail = gate_state(client.check_runs(head_sha))
                if not ok:
                    why.append(f"{label}: head {head_sha[:12]}: {detail}")
                    continue
                return Decision({"reuse": "true", "reuse_source": head_sha},
                                f"tree {tree[:12]} is identical to the head {head_sha[:12]} of {label}, "
                                "whose Candidate gate is green")
        return no("; ".join(why))
    except Exception as exc:  # noqa: BLE001 - fail closed on anything, including API errors
        return no(f"cannot prove provenance, running the full battery: {type(exc).__name__}: {exc}")


def decide_scope(root: Path, head: str, base_ref: str, client) -> Decision:
    def full(reason: str) -> Decision:
        return Decision({"scope": "full", "scope_base": ""}, reason)

    if not SHA_RE.match(head):
        return full(f"not a full commit SHA: {head!r}")
    try:
        tip = git(root, "rev-parse", "--verify", f"{base_ref}^{{commit}}")
        ok, detail = gate_state(client.check_runs(tip))
        if not ok:
            return full(f"candidate tip {tip[:12]} is not proven green ({detail})")
        raw = subprocess.run(["git", "-C", str(root), "diff", "--name-only", "--no-renames", "-z", tip, head],
                             capture_output=True, text=True)
        if raw.returncode != 0:
            return full(f"cannot diff {tip[:12]}..{head[:12]}: {raw.stderr.strip()[:200]}")
        changed = [p for p in raw.stdout.split("\0") if p]
        code = [p for p in changed if not is_docs_path(p)]
        if code:
            more = f" (+{len(code) - 3} more)" if len(code) > 3 else ""
            return full(f"{len(code)} non-documentation path(s) differ from the candidate tip: "
                        f"{', '.join(code[:3])}{more}")
        return Decision({"scope": "docs", "scope_base": tip},
                        f"{len(changed)} documentation-only change(s) on top of the validated candidate tip {tip[:12]}")
    except Exception as exc:  # noqa: BLE001
        return full(f"cannot prove a documentation-only change, running everything: {type(exc).__name__}: {exc}")


def decide_promotion_tree(root: Path, head: str) -> Decision:
    def no(reason: str) -> Decision:
        return Decision({"tree_identical": "false"}, reason)

    if not SHA_RE.match(head):
        return no(f"not a full commit SHA: {head!r}")
    try:
        merged = git(root, "rev-parse", "HEAD^{tree}")
        candidate = git(root, "rev-parse", f"{head}^{{tree}}")
    except ValueError as exc:
        return no(f"cannot compare trees: {exc}")
    if merged != candidate:
        return no(f"merge result tree {merged[:12]} differs from candidate head tree {candidate[:12]}")
    return Decision({"tree_identical": "true"},
                    f"merge result is tree-identical to candidate head {head[:12]} (tree {candidate[:12]})")


def emit(title: str, decision: Decision) -> None:
    print(f"{title}: {decision.reason}")
    for key, value in decision.fields.items():
        print(f"  {key}={value}")
        set_output(key, value)
    write_summary(f"### {title}\n\n" + "\n".join(f"- `{k}` = `{v}`" for k, v in decision.fields.items())
                  + f"\n- {decision.reason}")
    if decision.fields.get("reuse") == "false" or decision.fields.get("scope") == "full":
        annotate("notice", f"{title}: {decision.reason}")


def main(argv: list | None = None, client=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--root", default=".")
    ap.add_argument("--repo", default=os.environ.get("GITHUB_REPOSITORY", ""))
    sub = ap.add_subparsers(dest="cmd", required=True)
    sub.add_parser("candidate-push").add_argument("--sha", required=True)
    p = sub.add_parser("pr-scope")
    p.add_argument("--head", required=True)
    p.add_argument("--base-ref", default="origin/candidate")
    sub.add_parser("promotion-tree").add_argument("--head", required=True)
    ns = ap.parse_args(argv)
    root = Path(ns.root).resolve()
    if ns.cmd == "promotion-tree":
        emit("Promotion tree provenance", decide_promotion_tree(root, ns.head))
        return 0
    if client is None:
        if not ns.repo:
            ap.error("--repo or GITHUB_REPOSITORY required")
        client = GitHubReader(ns.repo)
    if ns.cmd == "candidate-push":
        emit("Candidate push provenance", decide_reuse(root, ns.sha, client, ns.repo))
    else:
        emit("Pull request scope", decide_scope(root, ns.head, ns.base_ref, client))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
