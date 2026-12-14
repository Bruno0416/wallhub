#!/usr/bin/env python3
"""Read-only audit of the GitHub settings the CI/CD design depends on. Run it MANUALLY (owner or
orchestrator, authenticated `gh`); it is not part of PR CI and never mutates anything (GET only).

Asserts:
  - repository: auto-merge allowed, merge commits + squash allowed, rebase merge off
  - Actions: default GITHUB_TOKEN permissions `read`, Actions cannot approve PRs
  - environments `automation` and `release-signing`: custom branch policies, restricted to EXACTLY
    the branches `candidate` and `main` (no protected-branches shortcut, no wildcard, no tags)
  - rulesets protect-main / protect-candidate / protect-release-tags exist, are active, have no bypass
    actors, and carry exactly the rules in scripts/ci/rulesets/*.json (rule types, merge methods,
    required status checks and their source app)

Usage: check_github_settings.py [--repo owner/repo]     exit 0 = all PASS, 1 = any FAIL, 2 = cannot query
"""
from __future__ import annotations

import argparse
import json
import os
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.gh import Gh, GhError  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
ENVIRONMENTS = {"automation": {"candidate", "main"}, "release-signing": {"candidate", "main"}}


class ReadOnlyGh(Gh):
    def api(self, method, path, body=None, paginate=False):
        if method != "GET" or body is not None:
            raise RuntimeError(f"check_github_settings is read-only; refusing {method} {path}")
        return super().api(method, path, None, paginate)

    def graphql(self, query, **variables):  # pragma: no cover
        raise RuntimeError("check_github_settings is read-only")

    def raw(self, args):  # pragma: no cover
        raise RuntimeError("check_github_settings is read-only")


def check_repo(repo: dict) -> list:
    want = {"allow_auto_merge": True, "allow_merge_commit": True, "allow_squash_merge": True, "allow_rebase_merge": False}
    return [(f"repo.{k}", repo.get(k) is v, f"{k}={repo.get(k)!r}, expected {v!r}") for k, v in want.items()]


def check_actions(perms: dict) -> list:
    return [("actions.default_workflow_permissions", perms.get("default_workflow_permissions") == "read",
             f"{perms.get('default_workflow_permissions')!r}, expected 'read'"),
            ("actions.can_approve_pull_request_reviews", perms.get("can_approve_pull_request_reviews") is False,
             f"{perms.get('can_approve_pull_request_reviews')!r}, expected False")]


def check_environment(name: str, env: dict | None, policies: dict | None, allowed: set) -> list:
    if env is None:
        return [(f"environment {name}", False, "does not exist")]
    dbp = env.get("deployment_branch_policy") or {}
    rows = [(f"environment {name}: custom branch policies",
             dbp.get("custom_branch_policies") is True and dbp.get("protected_branches") is False,
             f"deployment_branch_policy={dbp!r}, expected custom_branch_policies=true, protected_branches=false")]
    pols = (policies or {}).get("branch_policies", [])
    got = {(p.get("name"), p.get("type", "branch")) for p in pols}
    want = {(b, "branch") for b in allowed}
    rows.append((f"environment {name}: restricted to exactly {sorted(allowed)}", got == want,
                 f"policies={sorted(got)}"))
    return rows


def normalize_ruleset(rs: dict) -> dict:
    rules = {}
    for r in rs.get("rules", []):
        params = r.get("parameters") or {}
        if r["type"] == "pull_request":
            rules["pull_request"] = {"merge": sorted(params.get("allowed_merge_methods", [])),
                                     "approvals": params.get("required_approving_review_count")}
        elif r["type"] == "required_status_checks":
            rules["required_status_checks"] = {
                "checks": sorted((c["context"], c.get("integration_id")) for c in params.get("required_status_checks", [])),
                "strict": params.get("strict_required_status_checks_policy")}
        else:
            rules[r["type"]] = True
    return {"target": rs.get("target"), "enforcement": rs.get("enforcement"),
            "include": sorted((rs.get("conditions") or {}).get("ref_name", {}).get("include", [])),
            "exclude": sorted((rs.get("conditions") or {}).get("ref_name", {}).get("exclude", [])),
            "bypass": rs.get("bypass_actors") or [], "rules": rules}


def check_ruleset(expected: dict, actual: dict | None) -> list:
    name = expected["name"]
    if actual is None:
        return [(f"ruleset {name}", False, "missing (bash scripts/ci/apply_rulesets.sh --apply)")]
    want, got = normalize_ruleset(expected), normalize_ruleset(actual)
    rows = []
    for key in ("target", "enforcement", "include", "exclude", "bypass"):
        rows.append((f"ruleset {name}: {key}", want[key] == got[key], f"{got[key]!r}, expected {want[key]!r}"))
    rows.append((f"ruleset {name}: rules", want["rules"] == got["rules"], f"{got['rules']!r}, expected {want['rules']!r}"))
    return rows


def audit(gh: Gh, expected_rulesets: list) -> list:
    rows = check_repo(gh.api("GET", "repos/{repo}"))
    rows += check_actions(gh.api("GET", "repos/{repo}/actions/permissions/workflow"))
    for name, allowed in ENVIRONMENTS.items():
        try:
            env = gh.api("GET", f"repos/{{repo}}/environments/{name}")
        except GhError as exc:
            if exc.status != 404:
                raise
            env = None
        pols = gh.api("GET", f"repos/{{repo}}/environments/{name}/deployment-branch-policies") if env else None
        rows += check_environment(name, env, pols, allowed)
    listed = {r["name"]: r["id"] for r in gh.api("GET", "repos/{repo}/rulesets?per_page=100") or []}
    for exp in expected_rulesets:
        rid = listed.get(exp["name"])
        rows += check_ruleset(exp, gh.api("GET", f"repos/{{repo}}/rulesets/{rid}") if rid else None)
    return rows


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--repo", default=os.environ.get("GITHUB_REPOSITORY", ""))
    ns = ap.parse_args(argv)
    repo = ns.repo
    if not repo:
        import subprocess
        res = subprocess.run(["gh", "repo", "view", "--json", "nameWithOwner", "-q", ".nameWithOwner"],
                             capture_output=True, text=True)
        repo = res.stdout.strip()
    if not repo:
        print("BLOCKED: pass --repo owner/repo (or authenticate gh)", file=sys.stderr)
        return 2
    expected = [json.loads(p.read_text(encoding="utf-8")) for p in sorted((ROOT / "scripts/ci/rulesets").glob("*.json"))]
    try:
        rows = audit(ReadOnlyGh(repo), expected)
    except GhError as exc:
        print(f"BLOCKED: cannot query GitHub: {exc}", file=sys.stderr)
        return 2
    bad = 0
    for name, ok, detail in rows:
        print(f"{'PASS' if ok else 'FAIL'}  {name}" + ("" if ok else f"  -> {detail}"))
        bad += not ok
    print(f"\n{len(rows) - bad}/{len(rows)} checks passed on {repo}")
    return 1 if bad else 0


if __name__ == "__main__":
    raise SystemExit(main())
