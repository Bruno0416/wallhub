#!/usr/bin/env python3
"""Policy checks for GitHub workflows and composite actions (requires PyYAML).

Rules (see .agents/rules/ci-cd.md):
- third-party `uses:` pinned to a 40-hex SHA with a `# vX` comment (local ./ and docker:// exempt)
- top-level `permissions:` present in every workflow
- every job has `timeout-minutes` (reusable-workflow caller jobs exempt)
- no untrusted expression interpolation in `run:` / github-script `script:`
- no `pull_request_target`
- actions/checkout uses `persist-credentials: false`
- exactly one job named "Candidate gate" and one named "Promotion gate" across workflows,
  both with `if: always()`
- job display names are unique across workflows (required-check ambiguity)
"""
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

try:
    import yaml
except ImportError:  # pragma: no cover
    print("BLOCKED: PyYAML missing (pip install -r scripts/requirements-ci.txt)")
    raise SystemExit(2)

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.common import Findings, repo_root  # noqa: E402

REQUIRED_GATES = {"Candidate gate": "ci.yml", "Promotion gate": "promotion.yml"}
USES_LINE = re.compile(r"^\s*-?\s*uses:\s*(\S+)(.*)$")
SHA_RE = re.compile(r"^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+(?:/[^@\s]+)?@[0-9a-f]{40}$")
VERSION_COMMENT = re.compile(r"#\s*v\d+")
EXPR_RE = re.compile(r"\$\{\{(.*?)\}\}", re.S)
UNTRUSTED = re.compile(
    r"github\.event\b|github\.head_ref|github\.ref_name|github\.base_ref|\binputs\.|"
    r"\.title\b|\.body\b|\.head\.ref|\.message\b|github\.actor\b|"
    r"pull_request\.|head_commit|commits\[")


def load(path: Path):
    with open(path, encoding="utf-8") as fh:
        return yaml.safe_load(fh)


def on_block(doc: dict):
    return doc.get("on", doc.get(True))  # YAML 1.1 parses bare `on` as True


def check_uses(path: Path, rel: str, f: Findings) -> None:
    for n, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        m = USES_LINE.match(line)
        if not m:
            continue
        target, rest = m.group(1).strip("'\""), m.group(2)
        if target.startswith("./") or target.startswith("docker://"):
            continue
        if not SHA_RE.match(target):
            f.error(f"{rel}:{n}: `uses: {target}` must be pinned to a full 40-hex commit SHA")
        elif not VERSION_COMMENT.search(rest):
            f.error(f"{rel}:{n}: pinned `uses: {target}` lacks a `# vX.Y.Z` version comment")


def iter_steps(doc: dict):
    if "jobs" in doc:
        for jname, job in (doc["jobs"] or {}).items():
            for step in (job or {}).get("steps", []) or []:
                yield jname, step
    runs = doc.get("runs")
    if isinstance(runs, dict):
        for step in runs.get("steps", []) or []:
            yield "(composite)", step


def check_steps(doc: dict, rel: str, f: Findings) -> None:
    for jname, step in iter_steps(doc):
        scripts = []
        if isinstance(step.get("run"), str):
            scripts.append(("run", step["run"]))
        if isinstance(step.get("with"), dict) and isinstance(step["with"].get("script"), str):
            scripts.append(("script", step["with"]["script"]))
        for kind, body in scripts:
            for expr in EXPR_RE.findall(body):
                if UNTRUSTED.search(expr):
                    f.error(f"{rel}: job '{jname}': untrusted expression `${{{{{expr.strip()}}}}}` interpolated in {kind}: "
                            "(pass it through env: and quote it)")
        uses = step.get("uses", "") or ""
        if uses.startswith("actions/checkout@"):
            pc = (step.get("with") or {}).get("persist-credentials")
            if pc is not False and str(pc).lower() != "false":
                f.error(f"{rel}: job '{jname}': actions/checkout must set persist-credentials: false")


def check(root: Path, f: Findings) -> None:
    wf_dir = root / ".github" / "workflows"
    files = sorted(wf_dir.glob("*.yml")) + sorted(wf_dir.glob("*.yaml"))
    actions = sorted((root / ".github" / "actions").glob("**/action.y*ml"))
    if not files:
        f.error(".github/workflows has no workflows")
    names: dict[str, str] = {}
    gates: dict[str, list[str]] = {g: [] for g in REQUIRED_GATES}
    for p in files + actions:
        rel = str(p.relative_to(root))
        try:
            doc = load(p)
        except yaml.YAMLError as exc:
            f.error(f"{rel}: invalid YAML: {exc}")
            continue
        if not isinstance(doc, dict):
            f.error(f"{rel}: not a mapping")
            continue
        check_uses(p, rel, f)
        check_steps(doc, rel, f)
        if p in actions:
            continue
        trig = on_block(doc)
        if trig is None:
            f.error(f"{rel}: missing `on:`")
        elif "pull_request_target" in (trig if isinstance(trig, (dict, list, str)) else []):
            f.error(f"{rel}: pull_request_target is forbidden")
        if "permissions" not in doc:
            f.error(f"{rel}: top-level `permissions:` missing (use `permissions: {{}}`)")
        for jid, job in (doc.get("jobs") or {}).items():
            job = job or {}
            if "uses" not in job and "timeout-minutes" not in job:
                f.error(f"{rel}: job '{jid}' has no timeout-minutes")
            display = str(job.get("name", jid))
            if "${{" not in display:
                other = names.get(display)
                if other and other != f"{rel}:{jid}":
                    f.error(f"{rel}: job display name '{display}' duplicates {other}")
                names[display] = f"{rel}:{jid}"
            cond_all = str(job.get("if", ""))
            if re.search(r"needs\.[A-Za-z0-9_-]+\.result", cond_all) and "always()" not in cond_all:
                f.error(f"{rel}: job '{jid}' tests needs.<job>.result without `always()`; the implicit "
                        "success() also requires every transitive dependency to succeed, so a skipped "
                        "not-applicable job would silently skip this job")
            if display in gates:
                gates[display].append(rel)
                cond = str(job.get("if", ""))
                if "always()" not in cond:
                    f.error(f"{rel}: gate job '{display}' must use `if: always()`")
                if "uses" in job:
                    f.error(f"{rel}: gate job '{display}' must not be a reusable-workflow call "
                            "(check name would become 'caller / callee')")
    for gate, expected in REQUIRED_GATES.items():
        where = gates[gate]
        if len(where) != 1:
            f.error(f"required gate job named exactly '{gate}' must exist once, found {len(where)}")
        elif not where[0].endswith(expected):
            f.error(f"gate '{gate}' expected in {expected}, found in {where[0]}")


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=str(repo_root()))
    ns = ap.parse_args(argv)
    f = Findings("workflow policy")
    check(Path(ns.root).resolve(), f)
    return f.finish()


if __name__ == "__main__":
    raise SystemExit(main())
