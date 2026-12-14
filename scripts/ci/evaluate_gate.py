#!/usr/bin/env python3
"""Aggregate evaluation for the "Candidate gate" (default) and "Promotion gate" (--profile promotion) jobs.

Input: NEEDS_JSON = toJSON(needs) from the gate job; EVENT = github.event_name; DRAFT = pull request draft flag.
Rules (fail closed):
  - the `mode` job must be `success` and report valid == "true"
  - a needed job passes only with result `success`
  - result `skipped` passes only for a declared reason, each backed by evidence the `mode` job produced:
      not applicable  the mode resolver declared kotlin/rust/android = not_applicable (bootstrap)
      reuse           push event, `reuse == true` and a 40-hex `reuse_source`: the pushed tree is identical to a merged
                      pull request head whose full battery passed (scripts/ci/provenance.py candidate-push)
      docs            pull_request event, `scope == docs` and a 40-hex `scope_base`: only documentation differs from
                      a candidate tip with a green gate; only the code jobs (not infra-checks) may be skipped
      tree            promotion profile: `tree_identical == true`, the merge result is the candidate head tree that
                      already passed the Candidate gate; only infra-checks may be skipped
  - `failure`, `cancelled`, a missing job, or an unknown result always fail
  - a draft pull request never passes: CI is intentionally not run for drafts, so the gate reports it and fails
Prints a PASS/FAIL/NOT APPLICABLE table to the step summary and exits 1 on any failure.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.common import FAIL, NA, PASS, annotate, write_summary  # noqa: E402

SHA_RE = re.compile(r"^[0-9a-f]{40}$")

# job id -> (mode-output key that declares applicability or None, extra skip reasons allowed for this job)
RULES = {
    "mode": (None, ()),
    "infra-checks": (None, ("reuse",)),
    "kotlin-checks": ("kotlin", ("reuse", "docs")),
    "rust-checks": ("rust", ("reuse", "docs")),
    "android-package": ("android", ("reuse", "docs")),
    "android-smoke": ("android", ("reuse", "docs")),
}

PROMOTION_RULES = {"mode": (None, ()), "infra-checks": (None, ("tree",)), "policy": (None, ())}
PROFILES = {"candidate": RULES, "promotion": PROMOTION_RULES}


def skip_reason(reason: str, mode_out: dict, event: str) -> str | None:
    """Return a human explanation when the evidence for this skip reason is present and well formed."""
    if reason == "reuse" and event == "push" and mode_out.get("reuse") == "true" \
            and SHA_RE.match(str(mode_out.get("reuse_source", ""))):
        return f"reused: identical to PR head {mode_out['reuse_source'][:12]} (gate green)"
    if reason == "docs" and event == "pull_request" and mode_out.get("scope") == "docs" \
            and SHA_RE.match(str(mode_out.get("scope_base", ""))):
        return f"docs-only change on validated tip {mode_out['scope_base'][:12]}"
    if reason == "tree" and mode_out.get("tree_identical") == "true":
        return "merge result identical to the candidate head that passed the Candidate gate"
    return None


def evaluate(needs: dict, event: str, rules: dict | None = None, draft: bool = False) -> tuple[list, list]:
    rules = rules or RULES
    rows: list = []
    problems: list = []
    if draft:
        msg = "draft pull request: CI is not run for drafts; mark it ready for review"
        return [("draft", FAIL, msg)], [msg]
    mode_out = (needs.get("mode") or {}).get("outputs") or {}
    for job, (key, extra) in rules.items():
        info = needs.get(job)
        if info is None:
            rows.append((job, FAIL, "job missing from gate dependencies"))
            problems.append(f"{job}: missing from gate dependencies")
            continue
        result = info.get("result")
        declared_na = key is not None and mode_out.get(key) == "not_applicable"
        why = next((w for w in (skip_reason(r, mode_out, event) for r in extra) if w), None)
        if result == "success":
            rows.append((job, PASS, ""))
        elif result == "skipped" and declared_na:
            rows.append((job, NA, f"mode={mode_out.get('mode')}"))
        elif result == "skipped" and why:
            rows.append((job, NA, why))
        else:
            rows.append((job, FAIL, f"result={result}"))
            problems.append(f"{job}: result={result}")
    if (needs.get("mode") or {}).get("result") == "success" and mode_out.get("valid") != "true":
        problems.append("mode: project mode invariants violated (valid != true)")
        rows.append(("mode validity", FAIL, f"valid={mode_out.get('valid')}"))
    extra_jobs = sorted(set(needs) - set(rules))
    for job in extra_jobs:  # unknown dependencies must still be green
        res = needs[job].get("result")
        rows.append((job, PASS if res == "success" else FAIL, f"unregistered job, result={res}"))
        if res != "success":
            problems.append(f"{job}: result={res} (unregistered)")
    return rows, problems


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--event", default=os.environ.get("EVENT", ""))
    ap.add_argument("--profile", choices=sorted(PROFILES), default="candidate")
    ap.add_argument("--draft", default=os.environ.get("DRAFT", ""), help="'true' for a draft pull request")
    ns = ap.parse_args(argv)
    try:
        needs = json.loads(os.environ["NEEDS_JSON"])
    except (KeyError, json.JSONDecodeError) as exc:
        annotate("error", f"NEEDS_JSON missing or invalid: {exc}")
        return 1
    rows, problems = evaluate(needs, ns.event, PROFILES[ns.profile], draft=ns.draft.lower() == "true")
    table = f"### {'Promotion' if ns.profile == 'promotion' else 'Candidate'} gate\n\n| Job | Result | Detail |\n|---|---|---|\n" + \
        "\n".join(f"| {j} | {s} | {d} |" for j, s, d in rows)
    print(table)
    write_summary(table)
    for p in problems:
        annotate("error", p)
    return 1 if problems else 0


if __name__ == "__main__":
    raise SystemExit(main())
