"""Thin GitHub client built on the `gh` CLI. All network access goes through a runner
callable so tests can inject a fake. Uses GH_TOKEN from the environment."""
from __future__ import annotations

import json
import re
import subprocess
from typing import Callable, Optional


class GhError(RuntimeError):
    def __init__(self, msg: str, status: Optional[int] = None, transient: bool = False):
        super().__init__(msg)
        self.status = status
        self.transient = transient


# runner(args, stdin) -> CompletedProcess
Runner = Callable[[list, Optional[str]], "subprocess.CompletedProcess[str]"]


def default_runner(args: list, stdin: Optional[str] = None) -> "subprocess.CompletedProcess[str]":
    return subprocess.run(["gh", *args], input=stdin, capture_output=True, text=True)


class Gh:
    def __init__(self, repo: str, runner: Optional[Runner] = None):
        self.repo = repo
        self._run = runner or default_runner

    def api(self, method: str, path: str, body: Optional[dict] = None, paginate: bool = False):
        path = path.replace("{repo}", self.repo)
        args = ["api", "--method", method, path]
        if paginate:
            args += ["--paginate", "--slurp"]
        stdin = None
        if body is not None:
            args += ["--input", "-"]
            stdin = json.dumps(body)
        res = self._run(args, stdin)
        if res.returncode != 0:
            err = (res.stderr or res.stdout or "").strip()
            m = re.search(r"\(HTTP (\d{3})\)|\bHTTP (\d{3})\b", err)
            status = int(next(g for g in m.groups() if g)) if m else None
            raise GhError(f"gh api {method} {path} failed: {err[:500]}", status,
                          transient=status is None or status >= 500)
        text = (res.stdout or "").strip()
        if not text:
            return None
        data = json.loads(text)
        if paginate and isinstance(data, list):  # --slurp yields a list of pages
            flat: list = []
            for page in data:
                flat.extend(page if isinstance(page, list) else [page])
            return flat
        return data

    def graphql(self, query: str, **variables):
        args = ["api", "graphql", "-f", f"query={query}"]
        for k, v in variables.items():
            args += ["-f", f"{k}={v}"]
        res = self._run(args, None)
        if res.returncode != 0:
            raise GhError(f"graphql failed: {(res.stderr or res.stdout).strip()[:500]}")
        data = json.loads(res.stdout)
        if data.get("errors"):
            raise GhError(f"graphql errors: {data['errors']}")
        return data["data"]

    def raw(self, args: list):
        """Run an arbitrary gh command (uploads/downloads); returns CompletedProcess."""
        return self._run(args, None)
