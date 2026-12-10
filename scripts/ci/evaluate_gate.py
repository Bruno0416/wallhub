#!/usr/bin/env python3
"""Aggregate evaluation for the "Candidate gate" (default) and "Promotion gate" (--profile promotion) jobs.

Input: NEEDS_JSON = toJSON(needs) from the gate job; EVENT = github.event_name.
Rules (fail closed):
  - the `mode` job must be `success` and report valid == "true"
  - a needed job passes only with result `success`
  - result `skipped` passes only when the job is *declared not applicable* by the mode resolver
    (flutter/rust/android = not_applicable) or is push-only and the event is not a push
  - `failure`, `cancelled`, a missing job, or an unknown result always fail
Prints a PASS/FAIL/NOT APPLICABLE table to the step summary and exits 1 on any failure.
"""
from __future__ import annotations

import argparse
import json
import os
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.common import FAIL, NA, PASS, annotate, write_summary  # noqa: E402

# job id -> (mode-output key that declares applicability or None, push_only)
RULES = {
    "mode": (None, False),
    "infra-checks": (None, False),
    "flutter-checks": ("flutter", False),
    "rust-checks": ("rust", False),
    "android-lint": ("android", False),
    "android-package": ("android", False),
    "android-smoke": ("android", True),
}


PROMOTION_RULES = {"mode": (None, False), "infra-checks": (None, False), "policy": (None, False)}
PROFILES = {"candidate": RULES, "promotion": PROMOTION_RULES}


def evaluate(needs: dict, event: str, rules: dict | None = None) -> tuple[list, list]:
    rules = rules or RULES
    rows: list = []
    problems: list = []
    mode_out = (needs.get("mode") or {}).get("outputs") or {}
    for job, (key, push_only) in rules.items():
        info = needs.get(job)
        if info is None:
            rows.append((job, FAIL, "job missing from gate dependencies"))
            problems.append(f"{job}: missing from gate dependencies")
            continue
        result = info.get("result")
        declared_na = key is not None and mode_out.get(key) == "not_applicable"
        if result == "success":
            rows.append((job, PASS, ""))
        elif result == "skipped" and declared_na:
            rows.append((job, NA, f"mode={mode_out.get('mode')}"))
        elif result == "skipped" and push_only and event != "push":
            rows.append((job, NA, f"runs on push only (event={event})"))
        else:
            rows.append((job, FAIL, f"result={result}"))
            problems.append(f"{job}: result={result}")
    if (needs.get("mode") or {}).get("result") == "success" and mode_out.get("valid") != "true":
        problems.append("mode: project mode invariants violated (valid != true)")
        rows.append(("mode validity", FAIL, f"valid={mode_out.get('valid')}"))
    extra = sorted(set(needs) - set(rules))
    for job in extra:  # unknown dependencies must still be green
        res = needs[job].get("result")
        rows.append((job, PASS if res == "success" else FAIL, f"unregistered job, result={res}"))
        if res != "success":
            problems.append(f"{job}: result={res} (unregistered)")
    return rows, problems


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--event", default=os.environ.get("EVENT", ""))
    ap.add_argument("--profile", choices=sorted(PROFILES), default="candidate")
    ns = ap.parse_args(argv)
    try:
        needs = json.loads(os.environ["NEEDS_JSON"])
    except (KeyError, json.JSONDecodeError) as exc:
        annotate("error", f"NEEDS_JSON missing or invalid: {exc}")
        return 1
    rows, problems = evaluate(needs, ns.event, PROFILES[ns.profile])
    table = f"### {'Promotion' if ns.profile == 'promotion' else 'Candidate'} gate\n\n| Job | Result | Detail |\n|---|---|---|\n" + \
        "\n".join(f"| {j} | {s} | {d} |" for j, s, d in rows)
    print(table)
    write_summary(table)
    for p in problems:
        annotate("error", p)
    return 1 if problems else 0


if __name__ == "__main__":
    raise SystemExit(main())
