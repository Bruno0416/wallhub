#!/usr/bin/env python3
"""candidate -> main promotion: single-PR reuse, policy verification ("Promotion gate") and
auto-merge enablement. All GitHub access goes through PromotionClient (fakeable).

Policy (verify), all must hold:
  - PR head repository == base repository (no forks)
  - base == main, head == candidate
  - head SHA == current candidate tip (no stale PR head)
  - the "Candidate gate" check-run on that exact SHA, created by the GitHub Actions app (slug
    `github-actions`; a same-named check from any other app is ignored), completed with conclusion
    `success` (skipped/neutral/cancelled/missing/in-progress all fail)
  - candidate is ahead of main (otherwise there is nothing to promote)
"""
from __future__ import annotations

import argparse
import os
import sys
import time
from dataclasses import dataclass, field
from pathlib import Path
from typing import Optional

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.common import annotate, die, set_output, write_summary  # noqa: E402
from lib.gh import Gh, GhError  # noqa: E402

GATE_CHECK = "Candidate gate"
GATE_APP_SLUG = "github-actions"
MAIN, CANDIDATE = "main", "candidate"


class PromotionClient:
    """Real client (gh api). Methods are the complete surface used by this module."""

    def __init__(self, repo: str, gh: Optional[Gh] = None):
        self.repo = repo
        self.gh = gh or Gh(repo)

    def branch_tip(self, branch: str) -> str:
        return self.gh.api("GET", f"repos/{{repo}}/git/ref/heads/{branch}")["object"]["sha"]

    def ahead_by(self, base: str, head: str) -> int:
        return int(self.gh.api("GET", f"repos/{{repo}}/compare/{base}...{head}")["ahead_by"])

    def check_runs(self, sha: str) -> list:
        data = self.gh.api("GET", f"repos/{{repo}}/commits/{sha}/check-runs?per_page=100", paginate=True)
        runs: list = []
        for page in data or []:
            runs.extend(page.get("check_runs", []) if isinstance(page, dict) else [])
        return runs

    def open_prs(self, base: str, head: str) -> list:
        owner = self.repo.split("/")[0]
        return self.gh.api("GET", f"repos/{{repo}}/pulls?state=open&base={base}&head={owner}:{head}&per_page=100") or []

    def get_pr(self, number: int) -> dict:
        return self.gh.api("GET", f"repos/{{repo}}/pulls/{number}")

    def create_pr(self, base: str, head: str, title: str, body: str) -> dict:
        return self.gh.api("POST", "repos/{repo}/pulls", {"base": base, "head": head, "title": title, "body": body})

    def update_pr(self, number: int, title: str, body: str) -> dict:
        return self.gh.api("PATCH", f"repos/{{repo}}/pulls/{number}", {"title": title, "body": body})

    def enable_auto_merge(self, node_id: str, head_sha: str) -> str:
        """Returns `enabled`, `already-enabled` or `clean` (nothing left to wait for: the PR is mergeable
        right now, so GitHub refuses to arm auto-merge). Any other failure raises."""
        q = ("mutation($id:ID!,$sha:GitObjectID!){enablePullRequestAutoMerge(input:{pullRequestId:$id,"
             "mergeMethod:MERGE,expectedHeadOid:$sha}){pullRequest{autoMergeRequest{enabledAt}}}}")
        try:
            self.gh.graphql(q, id=node_id, sha=head_sha)
        except GhError as exc:
            msg = str(exc).lower()
            if "already enabled" in msg or "auto merge is already" in msg:
                return "already-enabled"
            if "clean status" in msg:
                return "clean"
            raise
        return "enabled"

    def merge_pull_request(self, node_id: str, head_sha: str) -> None:
        """Merge commit, pinned to the verified head (GitHub rejects it if the head moved)."""
        q = ("mutation($id:ID!,$sha:GitObjectID!){mergePullRequest(input:{pullRequestId:$id,"
             "mergeMethod:MERGE,expectedHeadOid:$sha}){pullRequest{merged}}}")
        self.gh.graphql(q, id=node_id, sha=head_sha)


@dataclass
class Verdict:
    ok: bool
    problems: list = field(default_factory=list)
    checks: list = field(default_factory=list)  # (name, passed, detail)


def gate_state(check_runs: list, name: str = GATE_CHECK) -> tuple[bool, str]:
    """Latest run of the named check must be completed/success; any failure among same-name runs
    on the same SHA that is newer than the last success also fails."""
    runs = [r for r in check_runs
            if r.get("name") == name and (r.get("app") or {}).get("slug") == GATE_APP_SLUG]
    if not runs:
        return False, f"no '{name}' check-run from the {GATE_APP_SLUG} app on this SHA"
    runs.sort(key=lambda r: (r.get("completed_at") or r.get("started_at") or ""))
    last = runs[-1]
    if last.get("status") != "completed":
        return False, f"'{name}' is {last.get('status')}"
    if last.get("conclusion") != "success":
        return False, f"'{name}' conclusion is {last.get('conclusion')!r} (only 'success' passes; skipped does not)"
    return True, f"'{name}' succeeded"


def evaluate(pr: dict, *, repo: str, candidate_tip: str, check_runs: list, ahead_by: int) -> Verdict:
    v = Verdict(True)

    def rule(name: str, passed: bool, detail: str) -> None:
        v.checks.append((name, passed, detail))
        if not passed:
            v.ok = False
            v.problems.append(f"{name}: {detail}")

    head, base = pr.get("head", {}), pr.get("base", {})
    head_repo = (head.get("repo") or {}).get("full_name")
    rule("same repository", head_repo == repo == (base.get("repo") or {}).get("full_name"),
         f"head repo {head_repo!r} vs base repo {(base.get('repo') or {}).get('full_name')!r}")
    rule("base is main", base.get("ref") == MAIN, f"base is {base.get('ref')!r}")
    rule("head is candidate", head.get("ref") == CANDIDATE, f"head is {head.get('ref')!r}")
    rule("head SHA is current candidate tip", head.get("sha") == candidate_tip,
         f"PR head {str(head.get('sha'))[:12]} != candidate tip {candidate_tip[:12]}")
    ok, detail = gate_state(check_runs)
    rule("Candidate gate green on head SHA", ok, detail)
    rule("candidate ahead of main", ahead_by > 0, f"ahead_by={ahead_by}")
    return v


def _pending(detail: str) -> bool:
    return detail.startswith("no '") or detail.endswith(("queued", "in_progress", "pending"))


def verify(client, pr_number: int, wait: int = 0, interval: int = 30, sleep=time.sleep) -> Verdict:
    """Evaluate policy. While the Candidate gate on the head SHA is still pending (CI running or not
    yet reported) keep polling up to `wait` seconds; terminal failures return immediately."""
    deadline = time.monotonic() + wait
    while True:
        pr = client.get_pr(pr_number)
        tip = client.branch_tip(CANDIDATE)
        sha = pr.get("head", {}).get("sha", "")
        v = evaluate(pr, repo=client.repo, candidate_tip=tip,
                     check_runs=client.check_runs(sha) if sha else [], ahead_by=client.ahead_by(MAIN, CANDIDATE))
        gate = next((c for c in v.checks if c[0].startswith("Candidate gate")), None)
        only_gate_pending = (not v.ok and gate is not None and not gate[1] and _pending(gate[2])
                             and all(p.startswith("Candidate gate") for p in v.problems))
        if not only_gate_pending or time.monotonic() >= deadline:
            return v
        sleep(interval)


def arm_or_merge(client, res: dict) -> str:
    """Enable auto-merge for the promotion PR. Reuse edge cases are not errors: auto-merge already
    enabled is fine; a PR that is already clean (all required checks satisfied, e.g. the Promotion gate
    finished before we got here) is merged directly with a merge commit, but only after the policy is
    re-verified on the exact head. Returns `enabled`, `already-enabled` or `merged`."""
    outcome = client.enable_auto_merge(res["node_id"], res["sha"])
    if outcome != "clean":
        return outcome
    verdict = verify(client, res["number"])
    if not verdict.ok:
        raise RuntimeError("PR is clean but promotion policy is violated, not merging: " + "; ".join(verdict.problems))
    client.merge_pull_request(res["node_id"], res["sha"])
    return "merged"


def pr_text(candidate_sha: str, ahead: int) -> tuple[str, str]:
    title = "chore(release): promote candidate to main"
    body = (f"Automated promotion of `candidate` (`{candidate_sha[:12]}`, {ahead} commit(s) ahead of `main`).\n\n"
            "This single PR is reused for every promotion. It is merged with a merge commit by auto-merge "
            "once the `Promotion gate` check passes on the exact head SHA.\n\n"
            "Policy: docs/release/branching.md.")
    return title, body


def ensure_pr(client, candidate_sha: Optional[str] = None) -> dict:
    """Find/create/reuse the single candidate->main PR. Returns {action, number?, node_id?, sha}."""
    tip = client.branch_tip(CANDIDATE)
    if candidate_sha and candidate_sha != tip:
        return {"action": "skip-stale", "sha": tip,
                "reason": f"candidate moved ({candidate_sha[:12]} -> {tip[:12]}); a newer run owns promotion"}
    ahead = client.ahead_by(MAIN, CANDIDATE)
    if ahead <= 0:
        return {"action": "skip-up-to-date", "sha": tip, "reason": "candidate is not ahead of main"}
    ok, detail = gate_state(client.check_runs(tip))
    if not ok:
        return {"action": "blocked-gate", "sha": tip, "reason": detail}
    existing = client.open_prs(MAIN, CANDIDATE)
    title, body = pr_text(tip, ahead)
    if len(existing) > 1:
        raise RuntimeError(f"{len(existing)} open candidate->main PRs; expected at most one: "
                           f"{[p['number'] for p in existing]}")
    if existing:
        pr = existing[0]
        client.update_pr(pr["number"], title, body)
        action = "reused"
    else:
        pr = client.create_pr(MAIN, CANDIDATE, title, body)
        action = "created"
    return {"action": action, "number": pr["number"], "node_id": pr["node_id"], "sha": tip}


def main(argv: Optional[list] = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", default=os.environ.get("GITHUB_REPOSITORY", ""))
    sub = ap.add_subparsers(dest="cmd", required=True)
    e = sub.add_parser("ensure", help="create/reuse the promotion PR and enable auto-merge")
    e.add_argument("--sha", help="candidate SHA that passed the gate (must still be the tip)")
    v = sub.add_parser("verify", help="Promotion gate policy check (read-only)")
    v.add_argument("--pr", type=int, required=True)
    v.add_argument("--wait", type=int, default=0, help="seconds to wait for a pending Candidate gate")
    ns = ap.parse_args(argv)
    if not ns.repo:
        die("--repo or GITHUB_REPOSITORY required")
    client = PromotionClient(ns.repo)
    try:
        if ns.cmd == "verify":
            verdict = verify(client, ns.pr, wait=ns.wait)
            rows = "\n".join(f"| {n} | {'PASS' if ok else 'FAIL'} | {d if not ok else ''} |" for n, ok, d in verdict.checks)
            write_summary(f"### Promotion gate\n\n| Rule | Result | Detail |\n|---|---|---|\n{rows}")
            for p in verdict.problems:
                annotate("error", p)
            print("Promotion policy satisfied" if verdict.ok else "Promotion policy VIOLATED")
            return 0 if verdict.ok else 1
        res = ensure_pr(client, ns.sha)
        for k, val in res.items():
            if isinstance(val, (str, int)):
                set_output(f"pr_{k}" if k != "action" else "action", str(val))
        if res["action"] in ("created", "reused"):
            how = arm_or_merge(client, res)
            res["merge"] = how
            print(f"promotion PR #{res['number']} {res['action']}; merge commit via {how} for {res['sha'][:12]}")
        else:
            print(f"{res['action']}: {res.get('reason', '')}")
        write_summary(f"### Promotion\n\n- action: `{res['action']}`\n- merge: `{res.get('merge', 'n/a')}`\n- {res.get('reason', '')}")
        return 0 if res["action"] != "blocked-gate" else 1
    except (GhError, RuntimeError) as exc:
        annotate("error", str(exc))
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
