#!/usr/bin/env python3
"""Local-first preflight: run, on this machine, every CI check that can be reproduced locally.

    scripts/ci/preflight.sh                      quick mode: change-relevant, fast (daily development)
    scripts/ci/preflight.sh full                 full mode: mandatory before pushing a candidate
    scripts/ci/preflight.sh --list               stages, steps and the REMOTE ONLY rows
    scripts/ci/preflight.sh full --only build,verify

Statuses: PASS, FAIL, BLOCKED (could not run: missing tool/device), SKIPPED (always with a reason) and
REMOTE ONLY (needs GitHub infrastructure; never run locally). Exit 0 only when every selected stage is PASS or
SKIPPED-with-reason (result READY in full mode, OK in quick mode); exit 1 on any FAIL/BLOCKED (NOT READY);
exit 2 on a usage error. The report goes to build/preflight/<short-sha>/report.{txt,json}; per-step logs to
build/preflight/<short-sha>/logs/. Python stdlib only; see docs/release/local-validation.md.
"""
from __future__ import annotations

import sys

if sys.version_info < (3, 11):  # tomllib; checked before anything else is imported
    print("BLOCKED: Python 3.11+ is required (found %s). Install a newer python3." % sys.version.split()[0],
          file=sys.stderr)
    raise SystemExit(1)

import argparse
import concurrent.futures
import dataclasses
import datetime
import hashlib
import json
import os
import re
import shlex
import shutil
import signal
import subprocess
import threading
import time
import tomllib
from pathlib import Path
from typing import Callable, Optional

ROOT = Path(__file__).resolve().parents[2]

PASS, FAIL, BLOCKED, SKIPPED, REMOTE = "PASS", "FAIL", "BLOCKED", "SKIPPED", "REMOTE ONLY"
SEVERITY = {FAIL: 3, BLOCKED: 2, SKIPPED: 1, PASS: 0}

REVIEW_SUFFIX = ".review"
ABIS = "arm64-v8a,x86_64"
SIGNING_ENV = ("ANDROID_KEYSTORE_PATH", "ANDROID_KEYSTORE_PASSWORD", "ANDROID_KEY_ALIAS",
               "ANDROID_KEY_PASSWORD", "ANDROID_KEYSTORE_BASE64")
SIGNING_MODE = "debug-signed, local verification only, NOT distributable (no signing secrets are read)"

STAGES = [  # id, title, in quick mode
    ("git", "Git integrity", True),
    ("env", "Environment", True),
    ("format", "Formatting", True),
    ("static", "Static analysis", True),
    ("codegen", "Library pins and generated sources", False),
    ("tests", "Unit and integration tests", True),
    ("infra", "Workflow and scripts", True),
    ("android-lint", "Android lint", False),
    ("build", "Production build", False),
    ("verify", "Artifact verification", False),
    ("smoke", "Functional smoke", False),
    ("release", "Release metadata", False),
]
STAGE_TITLE = {s[0]: s[1] for s in STAGES}
STAGE_ORDER = [s[0] for s in STAGES]

REMOTE_ROWS = [
    ("rulesets", "Required status checks and rulesets on candidate and main",
     "GitHub repository rulesets (required checks `Candidate gate` and `Promotion gate`); verify read-only "
     "with scripts/ci/check_github_settings.py using an admin token"),
    ("candidate-gate", "Candidate gate on the exact head SHA",
     "GitHub Actions workflow `CI` on the pull request into candidate"),
    ("prod-signing", "Production signing with repository secrets",
     "environment `release-signing` (ANDROID_KEYSTORE_*, ANDROID_SIGNING_CERT_SHA256); never available locally"),
    ("promotion", "GitHub App promotion candidate -> main",
     "workflow `promotion` with the automation GitHub App token"),
    ("release", "Tag creation and release publication",
     "workflow `release` (draft, re-download, re-verify, publish); tags are never created locally"),
    ("runner-smoke", "Emulator smoke on the GitHub runner (API 35, google_apis)",
     "workflow `android-smoke`; the local smoke uses your emulator instead"),
]

# Tracked files that must never be committed (path regex, reason).
FORBIDDEN_TRACKED = [
    (r"\.(apk|aab|so|dylib|dll)$", "binary build output"),
    (r"\.(jks|keystore|p12|pfx|pem|key)$", "key material"),
    (r"(^|/)(local|key)\.properties$", "local/signing configuration"),
    (r"(^|/)\.env(\.(?!example$|sample$)[^/]*)?$", "environment file"),
    (r"(^|/)google-services\.json$", "service credentials"),
    (r"(^|/)(build|\.dart_tool|\.gradle|\.kotlin|\.tools)/", "build output or local tool cache"),
    (r"(^|/)rust/target/", "cargo build output"),
]
# Third-party files kept byte-for-byte.
VENDORED = ("android/app/src/main/res/font", "android/licenses")
CONFLICT_OPEN = re.compile(r"^<{7}( |$)")
CONFLICT_MID = re.compile(r"^={7}$")
CONFLICT_CLOSE = re.compile(r"^>{7}( |$)")
ANSI = re.compile(r"\x1b\[[0-9;?]*[A-Za-z]")


# ------------------------------------------------------------------------------------------------
# data model
# ------------------------------------------------------------------------------------------------

@dataclasses.dataclass
class Result:
    status: str
    detail: str = ""
    hints: list = dataclasses.field(default_factory=list)


@dataclasses.dataclass
class Step:
    id: str
    stage: str
    title: str
    lane: str
    cmd: Optional[Callable] = None       # ctx -> argv (a command run with logs)
    fn: Optional[Callable] = None        # (ctx, step) -> Result (python step)
    judge: Optional[Callable] = None     # (ctx, step, rc, log_text) -> Result for cmd steps
    cwd: str = "."
    areas: Optional[frozenset] = None    # quick mode: run only when one of these areas changed (None = always)
    full_only: bool = False
    tools: tuple = ()
    needs: tuple = ()                    # must be PASS (when part of the plan) else this step is SKIPPED
    waits: tuple = ()                    # run after these steps finished (any status, when part of the plan)
    timeout: int = 3600
    what: str = ""                       # human description of the local command (for --list and the report)
    env: Optional[Callable] = None       # ctx -> extra env


@dataclasses.dataclass
class Done:
    step: Step
    result: Result
    seconds: float
    log: Optional[str] = None
    start: float = 0.0   # monotonic timestamps, for stage wall-clock time
    end: float = 0.0


class Runner:
    """Tracks child process groups so Ctrl-C / SIGTERM can kill everything that was started."""

    def __init__(self):
        self.procs: set = set()
        self.lock = threading.Lock()
        self.cancelled = threading.Event()

    def add(self, p):
        with self.lock:
            self.procs.add(p)

    def remove(self, p):
        with self.lock:
            self.procs.discard(p)

    def kill_all(self, grace: float = 4.0):
        with self.lock:
            procs = list(self.procs)
        for sig in (signal.SIGTERM, signal.SIGKILL):
            for p in procs:
                if p.poll() is None:
                    try:
                        os.killpg(os.getpgid(p.pid), sig)
                    except (ProcessLookupError, PermissionError):
                        pass
            deadline = time.monotonic() + (grace if sig == signal.SIGTERM else 1.0)
            while time.monotonic() < deadline and any(p.poll() is None for p in procs):
                time.sleep(0.05)


@dataclasses.dataclass
class Ctx:
    root: Path
    mode: str = "quick"
    sha: str = ""
    short: str = ""
    branch: str = ""
    base: Optional[str] = None
    areas: set = dataclasses.field(default_factory=set)
    areas_note: str = ""
    dirty_tracked: int = 0
    untracked: int = 0
    behind: int = 0                      # commits of origin/candidate that HEAD does not contain
    allow_dirty: bool = False
    out: Path = dataclasses.field(default_factory=lambda: Path("."))
    logs: Path = dataclasses.field(default_factory=lambda: Path("."))
    py: str = "python3"
    simulated_missing: frozenset = frozenset()
    emulator_serial: Optional[str] = None
    facts: dict = dataclasses.field(default_factory=dict)
    runner: Runner = dataclasses.field(default_factory=Runner)
    quiet: bool = False
    baseline: dict = dataclasses.field(default_factory=dict)
    path_dirs: list = dataclasses.field(default_factory=list)
    plan_tools: set = dataclasses.field(default_factory=set)
    plan_ids: set = dataclasses.field(default_factory=set)

    # -- helpers -----------------------------------------------------------------------------
    @property
    def full(self) -> bool:
        return self.mode == "full"

    def child_env(self, extra: Optional[dict] = None) -> dict:
        env = dict(os.environ)
        for name in SIGNING_ENV:  # a local release key must never leak into a verification build
            env.pop(name, None)
        env["PATH"] = os.pathsep.join([str(p) for p in self.path_dirs] + [env.get("PATH", "")])
        env["INFRA_PYTHON"] = self.py
        sdk = self.facts.get("sdk")
        if sdk:
            env["ANDROID_HOME"] = str(sdk)
            env.setdefault("ANDROID_SDK_ROOT", str(sdk))
        if extra:
            env.update(extra)
        return env

    def which(self, name: str) -> Optional[str]:
        if name in self.simulated_missing:
            return None
        return shutil.which(name, path=os.pathsep.join([str(p) for p in self.path_dirs] + [os.environ.get("PATH", "")]))

    def log_path(self, step: Step) -> Path:
        return self.logs / f"{step.stage}.{step.id}.log"

    def git(self, *args: str, check: bool = False) -> tuple:
        p = subprocess.run(["git", *args], cwd=self.root, capture_output=True, text=True)
        return p.returncode, p.stdout


def run_logged(ctx: Ctx, log: Path, argv: list, *, cwd=None, env=None, timeout: Optional[int] = None) -> int:
    """Run argv with stdout+stderr appended to log; the child gets its own process group."""
    log.parent.mkdir(parents=True, exist_ok=True)
    with open(log, "ab") as fh:
        fh.write(f"$ {shlex.join(argv)}   (cwd: {cwd or ctx.root})\n".encode())
        fh.flush()
        if ctx.runner.cancelled.is_set():
            fh.write(b"[cancelled]\n")
            return 130
        try:
            p = subprocess.Popen(argv, cwd=cwd or ctx.root, env=env or ctx.child_env(), stdout=fh,
                                 stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL, start_new_session=True)
        except FileNotFoundError as exc:
            fh.write(f"command not found: {exc}\n".encode())
            return 127
        ctx.runner.add(p)
        try:
            rc = p.wait(timeout=timeout)
        except subprocess.TimeoutExpired:
            try:
                os.killpg(os.getpgid(p.pid), signal.SIGKILL)
            except (ProcessLookupError, PermissionError):
                pass
            p.wait()
            fh.write(f"[timeout after {timeout}s]\n".encode())
            rc = 124
        finally:
            ctx.runner.remove(p)
        fh.write(f"[exit {rc}]\n".encode())
    return rc


def tail_line(text: str) -> str:
    """Last informative line of a log (ANSI stripped), for the one-line failure detail."""
    lines = ANSI.sub("", text).splitlines()
    for i, line in enumerate(lines):  # Gradle: the cause is the first line after "What went wrong:"
        if line.strip() == "* What went wrong:":
            for nxt in lines[i + 1:]:
                if nxt.strip():
                    return nxt.strip()[:180]
    for line in reversed(lines):
        s = line.strip()
        if s and not s.startswith("[exit") and not s.startswith("$ ") and "actionable task" not in s \
                and not s.startswith("Consider enabling configuration cache"):
            return s[:180]
    return ""


def read_log(path: Path) -> str:
    try:
        return path.read_text(encoding="utf-8", errors="replace")
    except OSError:
        return ""


# ------------------------------------------------------------------------------------------------
# status aggregation
# ------------------------------------------------------------------------------------------------

def aggregate(statuses: list) -> str:
    """Stage status from step statuses: any FAIL -> FAIL, else any BLOCKED -> BLOCKED, else all-SKIPPED -> SKIPPED."""
    if not statuses:
        return SKIPPED
    if FAIL in statuses:
        return FAIL
    if BLOCKED in statuses:
        return BLOCKED
    if all(s == SKIPPED for s in statuses):
        return SKIPPED
    return PASS


def overall(stage_statuses: dict, *, mode: str, dirty_tracked: int, allow_dirty: bool, partial: bool,
            behind: int = 0) -> tuple:
    """(exit_code, result label). A dirty tree makes a full run NOT A CANDIDATE (never READY) unless --allow-dirty."""
    failing = [s for s in stage_statuses.values() if s in (FAIL, BLOCKED)]
    if failing:
        return 1, "NOT READY"
    if mode == "full" and behind:
        return 1, f"NOT READY: NOT A CANDIDATE: HEAD is {behind} commit(s) behind origin/candidate"
    if mode == "full" and dirty_tracked and not allow_dirty:
        return 1, "NOT READY: NOT A CANDIDATE: uncommitted changes"
    if mode == "full" and dirty_tracked:
        return 0, "CHECKS PASSED, NOT A CANDIDATE: uncommitted changes (--allow-dirty)"
    if partial:
        return 0, "PARTIAL (selected stages passed; not a complete run)"
    return 0, "READY" if mode == "full" else "OK"


# ------------------------------------------------------------------------------------------------
# change detection (quick mode)
# ------------------------------------------------------------------------------------------------

def classify_path(p: str) -> set:
    areas: set = set()
    if p.startswith("android/"):
        areas.add("kotlin")
        if p.startswith("android/app/src/main/java/io/github/bruno0416/app/core/bridge/") \
                or p.startswith("android/app/src/main/java/io/github/bruno0416/app/core/model/"):
            areas |= {"bridge", "rust"}  # the Kotlin side of the JNI contract is judged against the Rust fixtures
    if p.startswith("rust/"):
        areas.add("rust")
        if p.startswith("rust/crates/engine_jni/"):
            areas |= {"bridge", "kotlin"}
    if p.startswith(("scripts/", ".github/")) or p in ("project.toml", "CHANGELOG.md"):
        areas.add("infra")
    if p.startswith("external/") or p == ".gitmodules":
        areas.add("kotlin")  # the pinned library submodules are built into :app (ADR-0028)
    if p.startswith("design/"):
        areas |= {"design", "kotlin"}
    if p.startswith(("docs/", ".agents/")) or p.endswith(".md"):
        areas.add("docs")
    return areas


def detect_areas(paths: list) -> set:
    areas: set = set()
    for p in paths:
        areas |= classify_path(p)
    if "bridge" in areas:
        areas |= {"rust", "kotlin"}
    return areas


ALL_AREAS = {"rust", "kotlin", "bridge", "infra", "docs", "design"}


# ------------------------------------------------------------------------------------------------
# pure helpers (unit-tested)
# ------------------------------------------------------------------------------------------------

def forbidden_tracked(files: list) -> list:
    out = []
    for f in files:
        for rx, why in FORBIDDEN_TRACKED:
            if re.search(rx, f):
                out.append((f, why))
                break
    return out


def conflict_files(text_by_file: dict) -> list:
    """Files holding an unresolved conflict block: an opening marker, a separator and a closing marker."""
    bad = []
    for name, text in text_by_file.items():
        opened = mid = False
        for line in text.splitlines():
            if CONFLICT_OPEN.match(line):
                opened, mid = True, False
            elif opened and CONFLICT_MID.match(line):
                mid = True
            elif opened and mid and CONFLICT_CLOSE.match(line):
                bad.append(name)
                break
    return bad


def parse_infra_table(out: str) -> list:
    """Rows (name, status) of the table printed by scripts/ci/run_infra_checks.sh."""
    rows = []
    for line in out.splitlines():
        m = re.match(r"^(.{34}) (PASS|FAIL|BLOCKED|NOT APPLICABLE)\b", line)
        if m:
            rows.append((m.group(1).strip(), m.group(2)))
    return rows


def valid_emulator_serial(serial: str) -> bool:
    return bool(re.fullmatch(r"emulator-\d+", serial or ""))


def parse_porcelain(out: str) -> tuple:
    """(tracked changes, untracked) counts from `git status --porcelain`."""
    tracked = untracked = 0
    for line in out.splitlines():
        if line.startswith("??"):
            untracked += 1
        elif line.strip():
            tracked += 1
    return tracked, untracked


def parse_adb_devices(out: str) -> list:
    """[(serial, state)] from `adb devices`."""
    rows = []
    for line in out.splitlines()[1:]:
        parts = line.split()
        if len(parts) >= 2:
            rows.append((parts[0], parts[1]))
    return rows


def pick_emulator(devices: list, wanted: Optional[str] = None) -> tuple:
    """(serial|None, reason). Only `emulator-*` serials in state `device` are ever eligible."""
    if wanted:
        if not valid_emulator_serial(wanted):
            return None, f"{wanted!r} is not an emulator serial (emulator-<port>); physical devices are never used"
        if (wanted, "device") in devices:
            return wanted, ""
        return None, f"emulator {wanted} is not online"
    emus = [s for s, st in devices if valid_emulator_serial(s) and st == "device"]
    if emus:
        return emus[0], ""
    other = [f"{s} ({st})" for s, st in devices]
    return None, "no booted emulator" + (f"; ignoring non-emulator/offline: {', '.join(other)}" if other else "")


def pins(root: Path) -> dict:
    """Toolchain pins read from the repository (the same sources CI uses)."""
    out = {"gradle": None, "rust": None, "ndk": None, "java": None, "build_tools": None}

    def grab(path: str, rx: str):
        try:
            m = re.search(rx, (root / path).read_text(encoding="utf-8"), re.M)
            return m.group(1) if m else None
        except OSError:
            return None
    out["gradle"] = grab("android/gradle/wrapper/gradle-wrapper.properties", r"^distributionUrl=.*gradle-([0-9.]+)-bin\.zip")
    out["rust"] = grab("rust/rust-toolchain.toml", r'^channel\s*=\s*"([^"]+)"')
    out["ndk"] = grab("android/app/build.gradle.kts", r'pinnedNdkVersion\s*=\s*"([^"]+)"')
    act = ".github/actions/setup-toolchain/action.yml"
    out["java"] = grab(act, r'^\s{2}java-version:\n\s+description:[^\n]*\n\s+default:\s*"(\d+)"')
    out["build_tools"] = grab(act, r'^\s{2}build-tools-version:\n\s+description:[^\n]*\n\s+default:\s*"([^"]+)"')
    return out


# ------------------------------------------------------------------------------------------------
# environment stage
# ------------------------------------------------------------------------------------------------

def sdk_root(root: Path) -> Optional[Path]:
    cands = [os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT")]
    lp = root / "android/local.properties"
    try:
        m = re.search(r"^sdk\.dir=(.+)$", lp.read_text(encoding="utf-8"), re.M)
        if m:
            cands.append(m.group(1).strip())
    except OSError:
        pass
    cands += [str(Path.home() / "Android/Sdk"), str(Path.home() / "Library/Android/sdk")]
    for c in cands:
        if c and (Path(c) / "platform-tools").is_dir():
            return Path(c)
    return None


def build_tools_dir(sdk: Optional[Path], pinned: Optional[str]) -> Optional[Path]:
    if not sdk or not (sdk / "build-tools").is_dir():
        return None
    def ok(d: Path) -> bool:
        return all((d / t).is_file() for t in ("apksigner", "aapt2", "zipalign"))
    if pinned and ok(sdk / "build-tools" / pinned):
        return sdk / "build-tools" / pinned
    def key(d: Path):
        return tuple(int(x) if x.isdigit() else 0 for x in re.split(r"[.\-]", d.name))
    cands = sorted((d for d in (sdk / "build-tools").iterdir() if d.is_dir() and ok(d)), key=key, reverse=True)
    return cands[0] if cands else None


def _probe(ctx: Ctx, argv: list, cwd=None, timeout: int = 60) -> tuple:
    try:
        p = subprocess.run(argv, cwd=cwd or ctx.root, env=ctx.child_env(), capture_output=True, text=True,
                           timeout=timeout, stdin=subprocess.DEVNULL)
        return p.returncode, (p.stdout or "") + (p.stderr or "")
    except (OSError, subprocess.TimeoutExpired) as exc:
        return 127, str(exc)


def _tool_check(ctx: Ctx, tool: str, pin: dict) -> tuple:
    """-> (ok, detail, hint). Each check is independent so they can run in parallel."""
    if tool == "git":
        if not ctx.which("git"):
            return False, "git not found", "install git"
        return True, _probe(ctx, ["git", "--version"])[1].strip(), ""
    if tool == "python":
        if not ctx.which(ctx.py) and not Path(ctx.py).exists():
            return False, "python3 not found", "install Python 3.11+"
        return True, f"python {sys.version.split()[0]}", ""
    if tool == "pyyaml":
        rc, _ = _probe(ctx, [ctx.py, "-c", "import yaml"])
        if rc != 0 or "pyyaml" in ctx.simulated_missing:
            return False, "PyYAML not importable by " + ctx.py, (
                "python3 -m venv .tools/venv && .tools/venv/bin/python -m pip install --require-hashes "
                "-r scripts/requirements-ci.txt")
        return True, "PyYAML importable", ""
    if tool == "gradle":
        wrapper = ctx.root / "android/gradlew"
        if not wrapper.is_file() or not os.access(wrapper, os.X_OK) or "gradle" in ctx.simulated_missing:
            return False, "android/gradlew missing or not executable", "git checkout android/gradlew; chmod +x android/gradlew"
        if not (ctx.root / "android/gradle/wrapper/gradle-wrapper.jar").is_file():
            return False, "android/gradle/wrapper/gradle-wrapper.jar missing", "restore the Gradle wrapper from Git"
        return True, f"gradle wrapper {pin['gradle'] or 'unpinned'}", ""
    if tool in ("cargo", "rustfmt", "clippy"):
        if not ctx.which("cargo"):
            return False, "cargo not found", "install rustup (https://rustup.rs); rust/rust-toolchain.toml pins the toolchain"
        if tool == "cargo":
            rc, out = _probe(ctx, ["rustc", "--version"], cwd=ctx.root / "rust")
            m = re.search(r"rustc (\d+\.\d+\.\d+)", out)
            ver = m.group(1) if m else "unknown"
            if pin["rust"] and ver != pin["rust"]:
                return False, f"rustc {ver}, CI pins {pin['rust']}", f"rustup toolchain install {pin['rust']}"
            return True, f"rustc {ver}", ""
        sub = "fmt" if tool == "rustfmt" else "clippy"
        rc, out = _probe(ctx, ["cargo", sub, "--version"], cwd=ctx.root / "rust")
        if rc != 0:
            return False, f"cargo {sub} unavailable", "rustup component add rustfmt clippy"
        return True, out.strip().splitlines()[0][:60], ""
    if tool == "rust-targets":
        rc, out = _probe(ctx, ["rustup", "target", "list", "--installed"], cwd=ctx.root / "rust")
        want = {"aarch64-linux-android", "x86_64-linux-android"}
        missing = sorted(want - set(out.split()))
        if rc != 0 or missing:
            return False, "missing rust targets: " + (", ".join(missing) or "rustup unavailable"), (
                f"rustup target add {' '.join(sorted(want))} --toolchain {pin['rust'] or 'stable'}")
        return True, "aarch64-linux-android, x86_64-linux-android", ""
    if tool == "jdk":
        java = Path(os.environ.get("JAVA_HOME", "")) / "bin/java"
        exe = str(java) if os.environ.get("JAVA_HOME") and java.is_file() else ctx.which("java")
        if not exe or "java" in ctx.simulated_missing:
            return False, "java not found", f"install JDK {pin['java'] or '21'} and set JAVA_HOME (sdkman: `sdk install java 21.0.12-tem`)"
        rc, out = _probe(ctx, [exe, "-version"])
        m = re.search(r'version "(\d+)', out)
        major = m.group(1) if m else "?"
        if pin["java"] and major != pin["java"]:
            return False, f"JDK {major}, CI uses {pin['java']}", f"use JDK {pin['java']}: set JAVA_HOME to a {pin['java']} install"
        return True, f"JDK {major}", ""
    if tool == "sdk":
        if ctx.facts.get("sdk") is None or "android-sdk" in ctx.simulated_missing:
            return False, "Android SDK not found", "install the Android SDK and set ANDROID_HOME (or sdk.dir in android/local.properties)"
        return True, str(ctx.facts["sdk"]), ""
    if tool == "ndk":
        sdk = ctx.facts.get("sdk")
        ndk = pin["ndk"]
        if not sdk or not ndk or not (sdk / "ndk" / ndk / "source.properties").is_file():
            return False, f"NDK {ndk} not installed", f'sdkmanager "ndk;{ndk}"'
        return True, f"NDK {ndk}", ""
    if tool == "build-tools":
        bt = ctx.facts.get("build_tools")
        if not bt:
            return False, "Android build-tools (apksigner, aapt2, zipalign) not found", (
                f'sdkmanager "build-tools;{pin["build_tools"] or "37.0.0"}"')
        return True, f"build-tools {bt.name}", ""
    if tool in ("actionlint", "shellcheck"):
        if not ctx.which(tool):
            return False, f"{tool} not found", "bash scripts/ci/install_tools.sh (pinned, checksum-verified, installs into .tools/bin)"
        return True, tool, ""
    if tool == "adb":
        if not ctx.which("adb"):
            return False, "adb not found", "install Android platform-tools and put $ANDROID_HOME/platform-tools on PATH"
        return True, "adb", ""
    if tool == "emulator":
        return _emulator_check(ctx)
    if tool == "disk":
        return _disk_check(ctx)
    return False, f"unknown tool {tool}", ""


def emulator_start_hint(ctx: Ctx) -> str:
    sdk = ctx.facts.get("sdk") or (Path.home() / "Android/Sdk")
    emu = sdk / "emulator" / "emulator"
    avd = "<avd-name>"
    if emu.is_file():
        rc, out = _probe(ctx, [str(emu), "-list-avds"], timeout=20)
        names = [n for n in out.split() if n and not n.startswith("INFO")]
        if names:
            avd = next((n for n in names if "37" in n), names[0])
    return (f"start an emulator, e.g. `{emu} -avd {avd} -no-snapshot-save -no-boot-anim &` then "
            "`adb wait-for-device` and wait for boot to finish")


def _emulator_check(ctx: Ctx) -> tuple:
    adb = ctx.which("adb")
    if not adb or "emulator" in ctx.simulated_missing:
        return False, "no emulator available (adb missing)", emulator_start_hint(ctx)
    rc, out = _probe(ctx, [adb, "devices"], timeout=30)
    serial, why = pick_emulator(parse_adb_devices(out), ctx.emulator_serial)
    if not serial:
        return False, why, emulator_start_hint(ctx)
    rc, out = _probe(ctx, [adb, "-s", serial, "shell", "getprop", "sys.boot_completed"], timeout=30)
    if out.strip() != "1":
        return False, f"{serial} is still booting", "wait for the emulator to finish booting, then re-run"
    ctx.facts["serial"] = serial
    return True, serial, ""


TARGET_WARN_GIB = 15


def _tree_gib(path: Path) -> float:
    """Allocated size of a directory tree in GiB (0 when absent); symlinks are not followed."""
    total = 0
    for dirpath, _dirs, files in os.walk(path):
        for name in files:
            try:
                total += os.lstat(os.path.join(dirpath, name)).st_blocks * 512
            except OSError:
                pass
    return total / 2**30


def _disk_check(ctx: Ctx) -> tuple:
    need_build, need_tmp = (8, 1) if ctx.full else (1, 0.25)
    problems, parts = [], []
    for label, path, need in (("build/", ctx.root, need_build), ("/tmp", Path("/tmp"), need_tmp)):
        try:
            free = shutil.disk_usage(path).free / 2**30
        except OSError:
            continue
        parts.append(f"{label} {free:.1f} GiB free")
        if free < need:
            problems.append(f"{label} has {free:.1f} GiB free, needs {need} GiB")
    cte = os.environ.get("CARGO_TARGET_DIR")
    if cte and Path(cte).resolve() != (ctx.root / "rust/target").resolve():
        problems.append(f"CARGO_TARGET_DIR={cte} (must be unset or {ctx.root}/rust/target; /tmp is a small tmpfs)")
    # Cargo never prunes stale artefacts: every code change leaves another copy of each test binary behind.
    target_gib = _tree_gib(ctx.root / "rust/target")
    if target_gib > TARGET_WARN_GIB:
        parts.append(f"rust/target {target_gib:.0f} GiB (over {TARGET_WARN_GIB}; run "
                     "scripts/maintenance/clean-build-artifacts.sh --apply --only rust)")
    if problems:
        return False, "; ".join(problems), (
            "free space: scripts/maintenance/clean-build-artifacts.sh (dry run first, then --apply); "
            "unset CARGO_TARGET_DIR")
    return True, ", ".join(parts), ""


def step_env(ctx: Ctx, step: Step) -> Result:
    needed = ["git", "python", "disk"] + sorted(ctx.plan_tools)
    seen, order = set(), []
    for t in needed:
        if t not in seen:
            seen.add(t)
            order.append(t)
    pin = pins(ctx.root)
    ctx.facts["sdk"] = sdk_root(ctx.root)
    ctx.facts["build_tools"] = build_tools_dir(ctx.facts["sdk"], pin["build_tools"])
    ctx.facts["pins"] = pin
    results = {}
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as ex:
        futs = {t: ex.submit(_tool_check, ctx, t, pin) for t in order}
        for t, f in futs.items():
            try:
                results[t] = f.result()
            except Exception as exc:  # a probe crashed: report it as a missing tool, never as a pass
                results[t] = (False, f"probe error: {exc!r}", "check the tool installation")
    log = ctx.log_path(step)
    lines = []
    hints = []
    for t in order:
        ok, detail, hint = results[t]
        lines.append(f"{'ok     ' if ok else 'MISSING'} {t:<13} {detail}")
        if not ok:
            hints.append(f"{t}: {hint}")
    ctx.facts["versions"] = {t: results[t][1] for t in order if results[t][0]}
    log.write_text("\n".join(lines) + "\n", encoding="utf-8")
    missing = [t for t in order if not results[t][0]]
    if missing:
        return Result(BLOCKED, "missing/unsuitable: " + ", ".join(missing), hints)
    return Result(PASS, f"{len(order)} checks ok ({', '.join(order)})")


# ------------------------------------------------------------------------------------------------
# git integrity steps
# ------------------------------------------------------------------------------------------------

def step_git_status(ctx: Ctx, step: Step) -> Result:
    rc, out = ctx.git("status", "--porcelain")
    tracked, untracked = parse_porcelain(out)
    ctx.dirty_tracked, ctx.untracked = tracked, untracked
    note = []
    if ctx.full:
        try:  # best effort: a stale origin/candidate only affects the merge base, never the verdict
            subprocess.run(["git", "fetch", "--quiet", "origin", "candidate"], cwd=ctx.root, capture_output=True,
                           timeout=60, check=False)
        except (OSError, subprocess.TimeoutExpired):
            note.append("git fetch origin candidate failed (offline?)")
    rc, behind = ctx.git("rev-list", "--count", "HEAD..origin/candidate")
    if rc == 0 and behind.strip().isdigit():
        ctx.behind = int(behind.strip())
        if ctx.behind:
            note.append(f"{ctx.behind} commit(s) behind origin/candidate")
    rc, age = ctx.git("log", "-1", "--format=%cr (%h)", "origin/candidate")
    if rc == 0 and age.strip():
        note.append(f"origin/candidate tip: {age.strip()}")
    ctx.log_path(step).write_text(out or "(clean)\n", encoding="utf-8")
    detail = f"{tracked} tracked change(s), {untracked} untracked" + ("; " + "; ".join(note) if note else "")
    if ctx.full and ctx.behind:
        return Result(FAIL, "NOT A CANDIDATE: HEAD does not contain origin/candidate; " + detail,
                      ["rebase or merge origin/candidate into your branch (git fetch origin candidate && "
                       "git rebase origin/candidate): the post-merge reuse path only works when the PR is up to date"])
    if ctx.full and tracked and not ctx.allow_dirty:
        return Result(FAIL, "NOT A CANDIDATE: uncommitted changes; " + detail,
                      ["commit or stash your work (the candidate is the committed HEAD), or pass --allow-dirty to "
                       "validate work in progress (the result then stays NOT A CANDIDATE)"])
    if ctx.full and tracked:
        detail = "NOT A CANDIDATE (--allow-dirty): " + detail
    return Result(PASS, detail)


def _tracked_and_untracked(ctx: Ctx) -> list:
    rc, out = ctx.git("ls-files", "-z", "--cached", "--others", "--exclude-standard")
    return [f for f in out.split("\0") if f]


def step_conflicts(ctx: Ctx, step: Step) -> Result:
    texts = {}
    for f in _tracked_and_untracked(ctx):
        p = ctx.root / f
        try:
            if p.is_file() and p.stat().st_size < 2_000_000:
                data = p.read_bytes()
                if b"\0" not in data[:4096] and b"<<<<<<<" in data:
                    texts[f] = data.decode("utf-8", "replace")
        except OSError:
            continue
    bad = conflict_files(texts)
    ctx.log_path(step).write_text("\n".join(bad) + "\n" if bad else "none\n", encoding="utf-8")
    if bad:
        return Result(FAIL, f"unresolved conflict markers in {len(bad)} file(s): {', '.join(bad[:3])}")
    return Result(PASS, "no unresolved conflict markers")


def step_diff_check(ctx: Ctx, step: Step) -> Result:
    if not ctx.base:
        return Result(BLOCKED, "no merge base with origin/candidate", ["git fetch origin candidate"])
    log = ctx.log_path(step)
    # Vendored third-party files (font licences) legitimately carry trailing whitespace.
    rc = run_logged(ctx, log, ["git", "diff", "--check", ctx.base, "--", ".", *[f":(exclude){v}" for v in VENDORED]])
    if rc == 0:
        return Result(PASS, f"no whitespace errors vs merge base {ctx.base[:9]}")
    return Result(FAIL, "git diff --check: " + (tail_line(read_log(log)) or f"exit {rc}"))


def step_forbidden(ctx: Ctx, step: Step) -> Result:
    rc, out = ctx.git("ls-files", "-z")
    bad = forbidden_tracked([f for f in out.split("\0") if f])
    ctx.log_path(step).write_text("\n".join(f"{f}  ({w})" for f, w in bad) + "\n" if bad else "none\n", encoding="utf-8")
    if bad:
        return Result(FAIL, "tracked files that must not be committed: " + ", ".join(f"{f} ({w})" for f, w in bad[:3]))
    return Result(PASS, "no APK/.so/keystore/local.properties/.env/build outputs tracked")


def fingerprint(ctx: Ctx) -> dict:
    """path -> content hash for every modified or untracked file (plus the porcelain status line)."""
    rc, status = ctx.git("status", "--porcelain=v1", "-uall", "-z")
    snap = {}
    for entry in status.split("\0"):
        if len(entry) > 3:
            path = entry[3:]
            f = ctx.root / path
            try:
                snap[path] = entry[:2] + hashlib.sha256(f.read_bytes()).hexdigest() if f.is_file() else entry[:2] + "-"
            except OSError:
                snap[path] = entry[:2] + "?"
    return snap


def step_tree_unchanged(ctx: Ctx, step: Step) -> Result:
    now = fingerprint(ctx)
    if now == ctx.baseline:
        return Result(PASS, "git status and the content of every modified file identical before and after the run")
    changed = sorted(k for k in set(now) | set(ctx.baseline) if now.get(k) != ctx.baseline.get(k))
    ctx.log_path(step).write_text("\n".join(changed) + "\n", encoding="utf-8")
    return Result(FAIL, f"{len(changed)} file(s) changed during the run: {', '.join(changed[:4])}"
                  + (" ..." if len(changed) > 4 else ""),
                  ["a generator or check that rewrites tracked files means the committed output is out of date; "
                   "otherwise someone edited files while the preflight ran"])


# ------------------------------------------------------------------------------------------------
# static analysis helpers
# ------------------------------------------------------------------------------------------------

VALIDATORS = [
    ("architecture", "scripts/validation/check_architecture.py"),
    ("docs", "scripts/validation/check_docs.py"),
    ("agents", "scripts/validation/check_agents.py"),
    ("roadmap", "scripts/validation/check_roadmap.py"),
    ("design-assets", "scripts/validation/check_design_assets.py"),
    ("licences", "scripts/release/licence_inventory.py"),
]


def step_validators(ctx: Ctx, step: Step) -> Result:
    log = ctx.log_path(step)
    failed = []
    for name, script in VALIDATORS:
        args = [ctx.py, script] + (["check"] if name == "licences" else [])
        if run_logged(ctx, log, args) != 0:
            failed.append(name)
    if failed:
        return Result(FAIL, "failed: " + ", ".join(failed) + f"; see {log.name}")
    return Result(PASS, f"{len(VALIDATORS)} validators: " + ", ".join(n for n, _ in VALIDATORS))


def judge_infra(ctx: Ctx, step: Step, rc: int, text: str) -> Result:
    rows = parse_infra_table(text)
    fails = [n for n, s in rows if s == "FAIL"]
    blocked = [n for n, s in rows if s == "BLOCKED"]
    summary = re.search(r"Ran (\d+) tests", text)
    ran = f"; python tests: {summary.group(1)}" if summary else ""
    if fails:
        return Result(FAIL, "failed: " + ", ".join(fails))
    if blocked:
        return Result(BLOCKED, "could not run: " + ", ".join(blocked),
                      ["install the missing tool: bash scripts/ci/install_tools.sh, or for PyYAML: "
                       "python3 -m venv .tools/venv && .tools/venv/bin/python -m pip install --require-hashes "
                       "-r scripts/requirements-ci.txt"])
    if "BLOCKED subset" in text:  # some unit tests were skipped: the gate must not pass on a reduced suite
        return Result(BLOCKED, "python unit tests were skipped (reduced suite)", ["see the infra log for the skipped tests"])
    if rc != 0:
        return Result(FAIL, f"exit {rc}: {tail_line(text)}")
    if not rows:
        return Result(FAIL, "run_infra_checks.sh printed no result table")
    return Result(PASS, f"{len(rows)} infra checks PASS{ran}")


# ------------------------------------------------------------------------------------------------
# release metadata steps (read-only)
# ------------------------------------------------------------------------------------------------

def _release_imports(ctx: Ctx):
    for sub in ("scripts", "scripts/lib", "scripts/release"):
        p = str(ctx.root / sub)
        if p not in sys.path:
            sys.path.insert(0, p)
    import changelog as changelog_mod  # noqa: E402
    import manifest as manifest_mod  # noqa: E402
    import version as ver_mod  # noqa: E402
    return changelog_mod, manifest_mod, ver_mod


def _project(ctx: Ctx) -> dict:
    return tomllib.loads((ctx.root / "project.toml").read_text(encoding="utf-8"))


def step_release_version(ctx: Ctx, step: Step) -> Result:
    _, manifest_mod, ver_mod = _release_imports(ctx)
    cfg = _project(ctx)
    try:
        v, code = ver_mod.read_project_version(ctx.root / "project.toml")
    except (ValueError, OSError) as exc:
        return Result(FAIL, f"project.toml [android] version: {exc}")
    problems = []
    if cfg.get("project", {}).get("mode") != "app":
        problems.append(f"project.toml mode is {cfg.get('project', {}).get('mode')!r}, not 'app'")
    app_id = cfg.get("android", {}).get("application_id", "")
    if not re.fullmatch(r"[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+", app_id) or app_id.endswith(REVIEW_SUFFIX):
        problems.append(f"project.toml android.application_id {app_id!r} is not a valid stable id")
    slug = cfg.get("project", {}).get("name", "")
    name = manifest_mod.artifact_name(v.release_str())
    if not name.startswith(f"{slug}-") or not name.endswith(".apk"):
        problems.append(f"artifact name {name!r} does not follow {slug}-<version>.apk")
    ctx.facts["release"] = {"version": v.release_str(), "code": code, "tag": ver_mod.tag_for(v),
                            "app_id": app_id, "artifact": name}
    if problems:
        return Result(FAIL, "; ".join(problems))
    return Result(PASS, f"version {v.release_str()}+{code}, tag {ver_mod.tag_for(v)}, id {app_id}, artifact {name}")


def release_notes_text(ctx: Ctx, changelog_mod, version: str) -> tuple:
    """-> (changelog text to validate, notes, source). Dry-run of `prepare_release` when [Unreleased] has entries."""
    clog = ctx.root / _project(ctx).get("paths", {}).get("changelog", "CHANGELOG.md")
    text = clog.read_text(encoding="utf-8")
    if any(s[0] == version for s in changelog_mod.sections(text)):
        problems = changelog_mod.validate(text, version)
        if problems:
            raise ValueError("; ".join(problems))
        return text, changelog_mod.extract(text, version), f"section [{version}]"
    unrel, end = changelog_mod._split_unreleased(text)
    entries = changelog_mod.parse_entries(text[unrel.end():end])
    if not any(entries.values()):
        raise ValueError(f"CHANGELOG.md has neither a [{version}] section nor entries under [Unreleased]")
    import prepare_release  # noqa: E402
    since = prepare_release.latest_tag(ctx.root)
    commits = changelog_mod.git_commits(ctx.root, f"{since}..HEAD" if since else "HEAD")
    new_text = changelog_mod.release_section(text, version, datetime.date.today().isoformat(), commits)
    problems = changelog_mod.validate(new_text, version)
    if problems:
        raise ValueError("generated section invalid: " + "; ".join(problems))
    return new_text, changelog_mod.extract(new_text, version), f"[Unreleased] ({sum(map(len, entries.values()))} entries, dry run in memory)"


def step_release_notes(ctx: Ctx, step: Step) -> Result:
    changelog_mod, _, _ = _release_imports(ctx)
    rel = ensure_release(ctx)
    try:
        text, notes, src = release_notes_text(ctx, changelog_mod, rel["version"])
    except (ValueError, OSError, subprocess.CalledProcessError, KeyError) as exc:
        return Result(FAIL, f"changelog: {exc}")
    ctx.facts["release_changelog"] = text
    (ctx.out / "release-notes-preview.md").write_text(notes, encoding="utf-8")
    return Result(PASS, f"release notes for {rel['version']} from {src}: {len(notes.splitlines())} lines "
                  "(preview in release-notes-preview.md)")


def repo_slug(ctx: Ctx) -> Optional[str]:
    rc, out = ctx.git("remote", "get-url", "origin")
    m = re.search(r"github\.com[:/]([^/\s]+/[^/\s]+?)(?:\.git)?\s*$", out)
    return m.group(1) if m else None


def step_release_tags(ctx: Ctx, step: Step) -> Result:
    rel = ensure_release(ctx)
    tag = rel.get("tag", "")
    rc, local = ctx.git("tag", "--list", tag)
    local_note = f"local tag {tag} exists" if local.strip() else f"no local tag {tag}"
    slug = repo_slug(ctx)
    if not ctx.which("gh") or "gh" in ctx.simulated_missing:
        return Result(SKIPPED, f"gh not available, remote releases not checked ({local_note})")
    if not slug:
        return Result(SKIPPED, "origin is not a GitHub remote, remote releases not checked")
    for sub in ("scripts", "scripts/lib", "scripts/release"):
        p = str(ctx.root / sub)
        if p not in sys.path:
            sys.path.insert(0, p)
    try:
        import publish_release as pr  # noqa: E402
        from lib.gh import GhError  # noqa: E402
    except ImportError as exc:  # pragma: no cover
        return Result(FAIL, f"cannot import release scripts: {exc}")
    project_text = (ctx.root / "project.toml").read_text(encoding="utf-8")
    text = ctx.facts.get("release_changelog")
    if text is None:
        r = step_release_notes(ctx, step)
        if r.status != PASS:
            return Result(SKIPPED, "release notes check failed first: " + r.detail)
        text = ctx.facts["release_changelog"]
    client = pr.GhReleaseClient(slug)
    try:
        d = pr.decide(client, mode="app", project_text=project_text, changelog_text=text)
    except pr.PublishError as exc:
        return Result(FAIL, f"publish status (read-only dry run): {exc}")
    except (GhError, pr.TransientError, OSError, ValueError, KeyError) as exc:
        return Result(SKIPPED, f"GitHub not reachable or not authenticated ({str(exc)[:90]}); {local_note}")
    verdict = f"{tag} would be published" if d.release else d.reason
    return Result(PASS, f"read-only `publish_release decide` on {slug}: {verdict}; {local_note}; no remote collision. "
                  "publish itself has no dry run and is REMOTE ONLY")


# ------------------------------------------------------------------------------------------------
# build / verify / manifest / smoke
# ------------------------------------------------------------------------------------------------

def apk_dir(ctx: Ctx) -> Path:
    return ctx.out / "apk"


def ensure_release(ctx: Ctx) -> dict:
    if not ctx.facts.get("release"):
        step_release_version(ctx, Step("release-version", "release", "", "py"))
    return ctx.facts["release"]


def apk_path(ctx: Ctx) -> Path:
    return apk_dir(ctx) / ensure_release(ctx)["artifact"]


def judge_build(ctx: Ctx, step: Step, rc: int, text: str) -> Result:
    apk = apk_path(ctx)
    if rc != 0:
        return Result(FAIL, f"build_apk.sh exit {rc}: {tail_line(text)}")
    if not apk.is_file():
        return Result(FAIL, f"build succeeded but {apk.name} is missing")
    return Result(PASS, f"{apk.name} {apk.stat().st_size / 2**20:.1f} MiB, {SIGNING_MODE}")


def step_verify_apk(ctx: Ctx, step: Step) -> Result:
    apk = apk_path(ctx)
    bt = ctx.facts.get("build_tools")
    rel = ensure_release(ctx)
    if not apk.is_file():
        return Result(BLOCKED, f"{apk.name} not built", [f"run: scripts/ci/preflight.sh full --only build,verify"])
    if not bt:
        return Result(BLOCKED, "Android build-tools not found", ['sdkmanager "build-tools;37.0.0"'])
    log = ctx.log_path(step)
    rc = run_logged(ctx, log, [ctx.py, "scripts/release/verify_apk.py", str(apk), "--build-tools", str(bt),
                               "--package", rel["app_id"], "--version-name", rel["version"],
                               "--version-code", str(rel["code"]), "--abis", ABIS, "--allow-debug-cert",
                               "--json-out", str(ctx.out / "verify-facts.json")])
    if rc != 0:
        return Result(FAIL, "verify_apk.py: " + tail_line(read_log(log)))
    return Result(PASS, f"package {rel['app_id']}, version {rel['version']}+{rel['code']}, ABIs {ABIS}, "
                  "16 KB alignment, debug certificate allowed (local build)")


def step_manifest(ctx: Ctx, step: Step) -> Result:
    rel = ensure_release(ctx)
    facts_file = ctx.out / "verify-facts.json"
    if not facts_file.is_file():
        return Result(BLOCKED, "verify-facts.json missing (verify step did not produce facts)",
                      ["run: scripts/ci/preflight.sh full --only build,verify"])
    cert = json.loads(facts_file.read_text(encoding="utf-8")).get("certSha256", "")
    d = apk_dir(ctx)
    for name in ("release-manifest.json", "SHA256SUMS"):
        (d / name).unlink(missing_ok=True)
    log = ctx.log_path(step)
    versions = ctx.facts.get("versions", {})
    pin = ctx.facts.get("pins", {})
    tool = [f"gradle={pin.get('gradle') or 'unknown'}",
            f"rust={versions.get('cargo', 'unknown').replace('rustc ', '')}"]
    if pin.get("ndk"):
        tool.append(f"ndk={pin['ndk']}")
    argv = [ctx.py, "scripts/release/manifest.py", "generate", "--dir", str(d), "--version", rel["version"],
            "--version-code", str(rel["code"]), "--commit", ctx.sha, "--application-id", rel["app_id"],
            "--artifact", rel["artifact"], "--abis", ABIS, "--cert-sha256", cert, "--run-url", "local-preflight"]
    for t in tool:
        argv += ["--toolchain", t]
    if run_logged(ctx, log, argv) != 0:
        return Result(FAIL, "manifest.py generate: " + tail_line(read_log(log)))
    if run_logged(ctx, log, [ctx.py, "scripts/release/manifest.py", "verify", "--dir", str(d), "--version",
                             rel["version"], "--commit", ctx.sha]) != 0:
        return Result(FAIL, "manifest.py verify: " + tail_line(read_log(log)))
    return Result(PASS, "release-manifest.json and SHA256SUMS generated and verified (debug certificate, "
                  "local only, never publish these)")


def _adb(ctx: Ctx, serial: str, *args: str, timeout: int = 60) -> tuple:
    return _probe(ctx, [ctx.which("adb") or "adb", "-s", serial, *args], timeout=timeout)


def step_smoke(ctx: Ctx, step: Step) -> Result:
    rel = ensure_release(ctx)
    app_id = rel["app_id"]
    serial = ctx.facts.get("serial")
    log = ctx.log_path(step)
    if app_id.endswith(REVIEW_SUFFIX):
        return Result(FAIL, "refusing to smoke-test a .review application id")
    if not serial or not valid_emulator_serial(serial):
        return Result(BLOCKED, "no emulator selected (physical devices are never used)", [emulator_start_hint(ctx)])
    apk = apk_path(ctx)
    if not apk.is_file():
        return Result(BLOCKED, f"{apk.name} not built", ["run: scripts/ci/preflight.sh full --only build,verify,smoke"])
    rc, out = _adb(ctx, serial, "shell", "pm", "list", "packages")
    installed = {line.strip().removeprefix("package:") for line in out.splitlines()}
    if app_id in installed:
        return Result(BLOCKED, f"{app_id} is already installed on {serial}; preflight never replaces or removes "
                      "an existing install", [f"uninstall it yourself if it is disposable: adb -s {serial} uninstall {app_id}"])
    settings = {}
    for key in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        rc, out = _adb(ctx, serial, "shell", "settings", "get", "global", key)
        settings[key] = out.strip()
    report = ctx.out / "smoke"
    shutil.rmtree(report, ignore_errors=True)
    env = ctx.child_env({"ANDROID_SERIAL": serial, "SMOKE_SETTLE_SECONDS": "3", "SMOKE_LAUNCH_WAIT_SECONDS": "20"})
    try:
        rc = run_logged(ctx, log, ["bash", "scripts/ci/smoke_run.sh", str(apk), app_id, str(report)], env=env, timeout=900)
    finally:
        # Cleanup only what this test created: the package verified absent above (never the .review app) and
        # the three animation settings smoke_run.sh changes, restored to their previous values.
        _adb(ctx, serial, "uninstall", app_id)
        for key, val in settings.items():
            if val in ("", "null"):
                _adb(ctx, serial, "shell", "settings", "delete", "global", key)
            else:
                _adb(ctx, serial, "shell", "settings", "put", "global", key, val)
    if rc != 0:
        fail = (report / "failure.txt")
        return Result(FAIL, (fail.read_text(encoding="utf-8").strip() if fail.is_file() else tail_line(read_log(log)))[:200])
    rc, out = _adb(ctx, serial, "shell", "pm", "list", "packages")
    left = any(line.strip() == f"package:{app_id}" for line in out.splitlines())
    return Result(PASS, f"{app_id} launched and stayed alive on {serial}; no fatal crash in logcat; "
                  + ("CLEANUP INCOMPLETE" if left else "test install removed") + f"; report in smoke/")


# ------------------------------------------------------------------------------------------------
# plan
# ------------------------------------------------------------------------------------------------

def _sh(script: str, *args: str) -> Callable:
    return lambda ctx: ["bash", script, *args]


def _py(script: str, *args: str) -> Callable:
    return lambda ctx: [ctx.py, script, *args]


def build_steps() -> list:
    S = Step
    R, K, I = frozenset({"rust"}), frozenset({"kotlin"}), frozenset({"infra"})
    steps = [
        # lane pre: environment first (fail-fast), then git integrity
        S("env", "env", "toolchain, targets, SDK/NDK/JDK, tools, disk", "pre", fn=step_env,
          what="versions of the Gradle wrapper, cargo/rustc, rust targets, NDK, JDK, python, actionlint, shellcheck, "
               "adb, emulator; free disk for build/ and /tmp"),
        S("git-status", "git", "working tree state", "pre", fn=step_git_status, what="git status --porcelain (+ git fetch origin candidate in full)"),
        S("conflict-markers", "git", "unresolved conflict markers", "pre", fn=step_conflicts, what="scan tracked and untracked files"),
        S("diff-check", "git", "git diff --check vs merge base", "pre", fn=step_diff_check, what="git diff --check $(git merge-base HEAD origin/candidate)"),
        S("forbidden-files", "git", "tracked files that must not be tracked", "pre", fn=step_forbidden, what="git ls-files vs APK/.so/keystore/local.properties/.env/build outputs"),
        # lane py: python-only, no cargo/gradle
        S("validators", "static", "architecture, docs, agents, roadmap, design assets", "py", fn=step_validators, what="scripts/validation/check_{architecture,docs,agents,roadmap,design_assets}.py"),
        S("infra", "infra", "actionlint, shellcheck, workflow policy, secret scan, python tests", "py", cmd=_sh("scripts/ci/run_infra_checks.sh"), judge=judge_infra, areas=I, tools=("actionlint", "shellcheck", "pyyaml"), what="bash scripts/ci/run_infra_checks.sh"),
        S("release-version", "release", "project.toml version and application id, artifact name", "py", fn=step_release_version, full_only=True, what="version.py read, project.toml, manifest.artifact_name"),
        S("release-notes", "release", "CHANGELOG notes extraction (dry run)", "py", fn=step_release_notes, full_only=True, what="changelog.py validate/extract, release_section dry run in memory"),
        S("release-tags", "release", "tag collisions, publish status (read-only)", "py", fn=step_release_tags, full_only=True, what="git tag -l; publish_release.decide via read-only gh api"),
        # lane rust
        S("lock-cargo", "git", "Cargo.lock coherent", "rust", cmd=lambda c: ["cargo", "metadata", "--locked", "--format-version", "1"], cwd="rust", areas=R, tools=("cargo",), what="cargo metadata --locked (rust/)"),
        S("cargo-fmt", "format", "cargo fmt --check", "rust", cmd=lambda c: ["cargo", "fmt", "--all", "--", "--check"], cwd="rust", areas=R, tools=("rustfmt",), what="cargo fmt --all -- --check"),
        S("clippy", "static", "clippy -D warnings", "rust", cmd=lambda c: ["cargo", "clippy", "--locked", "--workspace", "--all-targets", "--", "-D", "warnings"], cwd="rust", areas=R, tools=("clippy",), what="cargo clippy --locked --workspace --all-targets -- -D warnings"),
        S("cargo-test", "tests", "cargo test --workspace", "rust", cmd=lambda c: ["cargo", "test", "--locked", "--workspace"], cwd="rust", areas=R, tools=("cargo",), what="cargo test --locked --workspace"),
        # lane kotlin (Gradle JVM unit tests; the native build is skipped: the Rust crates are judged by the rust lane)
        S("kotlin-tests", "tests", "Gradle unit tests (:app, pinned libraries)", "kotlin", cmd=_sh("scripts/ci/run_checks.sh", "kotlin"), areas=K, tools=("gradle", "jdk", "sdk"), timeout=2400, what="bash scripts/ci/run_checks.sh kotlin  (submodule pins, :app:testDebugUnitTest, included-library unit tests; -PskipNative=true)"),
        # lane codegen (after the cargo and kotlin lanes)
        S("library-pins", "codegen", "library submodules at their recorded commits; Fluent sources equal a fresh generator run", "codegen", cmd=_sh("scripts/ci/run_checks.sh", "libraries"), waits=("cargo-test", "kotlin-tests"), full_only=True, what="bash scripts/ci/run_checks.sh libraries  (git submodule status; python3 -I external/fluent-icons-compose/scripts/generate.py --check)"),
        # lane android (gradle; after codegen and the kotlin lane)
        S("android-lint", "android-lint", "Gradle lintRelease (:app)", "android", cmd=_sh("scripts/ci/run_checks.sh", "android-lint"), waits=("library-pins", "kotlin-tests", "cargo-test"), full_only=True, tools=("gradle", "jdk", "sdk", "ndk"), timeout=2400, what="bash scripts/ci/run_checks.sh android-lint"),
        S("build-apk", "build", "release APK, debug-signed", "android", cmd=lambda c: ["bash", "scripts/ci/build_apk.sh", str(apk_dir(c)), ABIS], judge=judge_build, waits=("android-lint",), full_only=True, tools=("gradle", "jdk", "sdk", "ndk", "rust-targets", "build-tools"), timeout=3000, what="bash scripts/ci/build_apk.sh build/preflight/<sha>/apk " + ABIS + " (" + SIGNING_MODE + ")"),
        S("verify-apk", "verify", "verify_apk.py", "android", fn=step_verify_apk, needs=("build-apk",), full_only=True, tools=("build-tools",), what="python3 scripts/release/verify_apk.py <apk> --package --version-name --version-code --abis --allow-debug-cert"),
        S("manifest", "verify", "manifest and SHA256SUMS", "android", fn=step_manifest, needs=("verify-apk",), full_only=True, what="python3 scripts/release/manifest.py generate + verify"),
        S("smoke", "smoke", "install, launch, logcat on an emulator", "android", fn=step_smoke, needs=("verify-apk",), full_only=True, tools=("adb", "emulator"), timeout=1200, what="bash scripts/ci/smoke_run.sh <apk> <app id> <report> on emulator-* only"),
        # lane final
        S("tree-unchanged", "git", "no tracked file modified by the run", "final", fn=step_tree_unchanged, what="git status/diff fingerprint before vs after"),
    ]
    return steps


def select_plan(steps: list, ctx: Ctx, only: Optional[list] = None) -> list:
    chosen = []
    for s in steps:
        if only:
            if s.stage not in only and s.id not in only and s.id not in ("env", "tree-unchanged"):
                continue
        else:
            if s.full_only and not ctx.full:
                continue
            if not ctx.full and s.areas is not None and not (s.areas & ctx.areas):
                continue
        chosen.append(s)
    plan_ids = {s.id for s in chosen}
    out = []
    for s in chosen:
        needs = tuple(s.needs)
        if s.lane != "pre" and s.id != "tree-unchanged":
            needs = ("env",) + needs
        if s.id == "tree-unchanged":
            waits = tuple(x.id for x in chosen if x.id != s.id)
        else:
            waits = tuple(s.waits)
        out.append(dataclasses.replace(s, needs=tuple(n for n in needs if n in plan_ids and n != s.id),
                                       waits=tuple(w for w in waits if w in plan_ids)))
    return out


# ------------------------------------------------------------------------------------------------
# scheduler
# ------------------------------------------------------------------------------------------------

class Scheduler:
    LANE_ORDER = ["pre", "py", "rust", "kotlin", "codegen", "android", "final"]

    def __init__(self, ctx: Ctx, plan: list, *, parallel: bool = True, on_done: Optional[Callable] = None):
        self.ctx, self.plan, self.parallel, self.on_done = ctx, plan, parallel, on_done
        self.events = {s.id: threading.Event() for s in plan}
        self.done: dict = {}
        self.lock = threading.Lock()

    def execute(self, step: Step) -> Done:
        ctx = self.ctx
        for w in step.waits:
            self.events[w].wait()
        t0 = time.monotonic()
        for n in step.needs:
            self.events[n].wait()
            st = self.done[n].result.status
            if st != PASS:
                why = "environment not ready (fail-fast)" if n == "env" else f"requires {n}"
                return Done(step, Result(SKIPPED, f"{why}: {n} is {st}"), 0.0, None, t0, t0)
        if ctx.runner.cancelled.is_set():
            return Done(step, Result(SKIPPED, "interrupted"), 0.0, None, t0, t0)
        log = ctx.log_path(step)
        log.parent.mkdir(parents=True, exist_ok=True)
        try:
            if step.fn is not None:
                res = step.fn(ctx, step)
                if not log.exists():
                    log.write_text(f"{res.status}: {res.detail}\n", encoding="utf-8")
            else:
                argv = step.cmd(ctx)
                env = ctx.child_env(step.env(ctx) if step.env else None)
                log.write_bytes(b"")
                rc = run_logged(ctx, log, argv, cwd=ctx.root / step.cwd, env=env, timeout=step.timeout)
                text = read_log(log)
                if ctx.runner.cancelled.is_set():
                    res = Result(SKIPPED, "interrupted")
                elif step.judge:
                    res = step.judge(ctx, step, rc, text)
                elif rc == 0:
                    res = Result(PASS, "")
                elif rc == 127:
                    res = Result(BLOCKED, f"command not found: {argv[0]}", [f"install {argv[0]}"])
                elif rc == 124:
                    res = Result(FAIL, f"timed out after {step.timeout}s")
                elif rc == 130:
                    res = Result(SKIPPED, "interrupted")
                else:
                    res = Result(FAIL, f"exit {rc}: {tail_line(text)}")
        except Exception as exc:  # never let a step crash the run silently
            import traceback
            log.write_text(traceback.format_exc(), encoding="utf-8")
            res = Result(FAIL, f"internal error in step {step.id}: {exc!r}")
        end = time.monotonic()
        return Done(step, res, end - t0, str(log), t0, end)

    def run_lane(self, steps: list):
        for s in steps:
            d = self.execute(s)
            with self.lock:
                self.done[s.id] = d
            self.events[s.id].set()
            if self.on_done:
                self.on_done(d)

    def run(self) -> dict:
        lanes: dict = {}
        for s in self.plan:
            lanes.setdefault(s.lane, []).append(s)
        ordered = [lanes[k] for k in self.LANE_ORDER if k in lanes] + [v for k, v in lanes.items() if k not in self.LANE_ORDER]
        if not self.parallel:
            # dependencies always point to an earlier lane, so running lanes one after the other cannot deadlock
            for lane in ordered:
                self.run_lane(lane)
            return self.done
        threads = [threading.Thread(target=self.run_lane, args=(lane,), daemon=True) for lane in ordered]
        for t in threads:
            t.start()
        while any(t.is_alive() for t in threads):
            for t in threads:
                t.join(timeout=0.2)
        return self.done


# ------------------------------------------------------------------------------------------------
# report
# ------------------------------------------------------------------------------------------------

def fmt_time(sec: float) -> str:
    sec = int(round(sec))
    return f"{sec // 60}m{sec % 60:02d}s" if sec >= 60 else f"{sec}s"


def build_report(ctx: Ctx, plan: list, done: dict, total: float, partial: bool) -> dict:
    stages = []
    for sid in STAGE_ORDER:
        steps = [s for s in plan if s.stage == sid]
        if not steps:
            continue
        rows = []
        for s in steps:
            d = done.get(s.id)
            if d is None:
                rows.append({"id": s.id, "title": s.title, "status": SKIPPED, "detail": "not run", "seconds": 0.0,
                             "command": s.what})
                continue
            rows.append({"id": s.id, "title": s.title, "status": d.result.status, "detail": d.result.detail,
                         "seconds": round(d.seconds, 1), "command": s.what,
                         "log": os.path.relpath(d.log, ctx.root) if d.log else None, "hints": d.result.hints})
        status = aggregate([r["status"] for r in rows])
        reason = next((r["detail"] for r in rows if r["status"] == status and status != PASS), "")
        ran = [done[s.id] for s in steps if s.id in done and done[s.id].end > done[s.id].start]
        wall = (max(d.end for d in ran) - min(d.start for d in ran)) if ran else 0.0
        stages.append({"id": sid, "name": STAGE_TITLE[sid], "status": status, "reason": reason,
                       "seconds": round(wall, 1), "steps": rows})
    code, label = overall({s["id"]: s["status"] for s in stages}, mode=ctx.mode, dirty_tracked=ctx.dirty_tracked,
                          allow_dirty=ctx.allow_dirty, partial=partial, behind=ctx.behind)
    return {
        "commit": ctx.sha, "shortCommit": ctx.short, "branch": ctx.branch, "mode": ctx.mode,
        "areas": sorted(ctx.areas) if not ctx.full else ["all (full mode)"], "areasNote": ctx.areas_note,
        "mergeBase": ctx.base, "dirtyTrackedFiles": ctx.dirty_tracked, "untrackedFiles": ctx.untracked,
        "candidate": bool(ctx.full and ctx.dirty_tracked == 0 and code == 0 and not partial),
        "partial": partial, "signingMode": SIGNING_MODE if ctx.full else None,
        "result": label, "exitCode": code, "startedAt": ctx.facts.get("started"),
        "totalSeconds": round(total, 1), "stages": stages,
        "remoteOnly": [{"id": i, "check": c, "where": w, "status": REMOTE} for i, c, w in REMOTE_ROWS],
        "logsDir": os.path.relpath(ctx.logs, ctx.root),
    }


def render_text(rep: dict, *, color: bool = False) -> str:
    def paint(status: str) -> str:
        if not color:
            return status
        code = {PASS: "32", FAIL: "31;1", BLOCKED: "33;1", SKIPPED: "36", REMOTE: "35"}.get(status, "0")
        return f"\x1b[{code}m{status}\x1b[0m"

    def pad(status: str, width: int) -> str:
        return paint(status) + " " * max(0, width - len(status))

    lines = []
    lines.append(f"preflight  mode={rep['mode']}  commit={rep['shortCommit']} ({rep['branch']})  "
                 f"areas={','.join(rep['areas']) or 'none'}")
    if rep["mode"] == "full":
        lines.append(f"signing: {rep['signingMode']}")
    if rep["dirtyTrackedFiles"] and rep["mode"] == "full":
        lines.append(f"NOT A CANDIDATE: uncommitted changes ({rep['dirtyTrackedFiles']} tracked file(s))")
    lines.append("")
    lines.append(f"{'STAGE / STEP':<44} {'STATUS':<12} {'TIME':>7}  DETAIL")
    lines.append("-" * 110)
    for st in rep["stages"]:
        lines.append(f"{st['name']:<44} {pad(st['status'], 12)} {fmt_time(st['seconds']):>7}  "
                     f"{st['reason'] if st['status'] != PASS else ''}"[:200])
        for s in st["steps"]:
            lines.append(f"  {s['id']:<42} {pad(s['status'], 12)} {fmt_time(s['seconds']):>7}  {s['detail']}"[:240])
    lines.append("")
    lines.append("REMOTE ONLY (never run locally; enforced on GitHub)")
    for r in rep["remoteOnly"]:
        lines.append(f"  {r['check']:<62} {pad(REMOTE, 12)}  {r['where']}")
    hints = [(s["id"], h) for st in rep["stages"] for s in st["steps"] for h in s.get("hints", [])]
    if hints:
        lines.append("")
        lines.append("HOW TO FIX")
        for sid, h in hints:
            lines.append(f"  [{sid}] {h}")
    lines.append("")
    lines.append(f"RESULT: {rep['result']}   total {fmt_time(rep['totalSeconds'])}   exit {rep['exitCode']}")
    lines.append(f"report: build/preflight/{rep['shortCommit']}/report.txt   logs: {rep['logsDir']}/")
    return "\n".join(lines) + "\n"


def write_reports(ctx: Ctx, rep: dict) -> None:
    ctx.out.mkdir(parents=True, exist_ok=True)
    (ctx.out / "report.json").write_text(json.dumps(rep, indent=2) + "\n", encoding="utf-8")
    (ctx.out / "report.txt").write_text(render_text(rep, color=False), encoding="utf-8")


# ------------------------------------------------------------------------------------------------
# CLI
# ------------------------------------------------------------------------------------------------

def parse_args(argv: list) -> argparse.Namespace:
    ap = argparse.ArgumentParser(
        prog="preflight.sh",
        description="Local-first preflight: run every CI check that can be reproduced on this machine.",
        epilog="quick (default): git integrity, environment, formatting, static analysis and unit tests for the "
               "areas changed since `git merge-base HEAD origin/candidate`. full: everything, including library "
               "pins and generated-source drift, Android lint, production build, artifact verification, emulator smoke and release metadata; "
               "mandatory before pushing a candidate. Exit 0 = ready/ok, 1 = a stage FAILED or is BLOCKED, 2 = usage.")
    ap.add_argument("mode", nargs="?", default="quick", choices=["quick", "full"])
    ap.add_argument("--list", action="store_true", help="list stages, steps and REMOTE ONLY rows, then exit")
    ap.add_argument("--only", action="append", default=[], metavar="STAGE[,STAGE]",
                    help="run only these stage or step ids (environment always runs); the result is PARTIAL")
    ap.add_argument("--areas", metavar="LIST", help="quick mode: override change detection (rust,kotlin,bridge,infra,docs,design,all)")
    ap.add_argument("--allow-dirty", action="store_true", help="full mode: validate work in progress; stays NOT A CANDIDATE")
    ap.add_argument("--emulator", metavar="SERIAL", default=os.environ.get("PREFLIGHT_EMULATOR_SERIAL"),
                    help="emulator serial for the smoke test (emulator-<port>); physical devices are refused")
    ap.add_argument("--sequential", action="store_true", help="do not run independent lanes in parallel")
    ap.add_argument("--no-color", action="store_true")
    ns = ap.parse_args(argv)
    valid = set(STAGE_ORDER) | {s.id for s in build_steps()}
    only: list = []
    for item in ns.only:
        for tok in item.split(","):
            tok = tok.strip()
            if tok:
                if tok not in valid:
                    ap.error(f"unknown stage/step {tok!r}; run --list")
                only.append(tok)
    ns.only = only
    if ns.areas:
        toks = {t.strip() for t in ns.areas.split(",") if t.strip()}
        bad = toks - ALL_AREAS - {"all"}
        if bad:
            ap.error(f"unknown area(s): {', '.join(sorted(bad))}")
        ns.areas = ALL_AREAS if "all" in toks else toks
    if ns.emulator and not valid_emulator_serial(ns.emulator):
        ap.error("--emulator must look like emulator-5554; physical devices are never used")
    return ns


def list_plan() -> str:
    lines = [f"{'STAGE':<28} {'STEP':<18} {'QUICK':<24} {'FULL':<5} LOCAL COMMAND", "-" * 130]
    for sid in STAGE_ORDER:
        for s in [s for s in build_steps() if s.stage == sid]:
            if s.full_only:
                quick = "no"
            elif s.areas is None:
                quick = "always"
            else:
                quick = "if " + "/".join(sorted(s.areas)) + " changed"
            lines.append(f"{STAGE_TITLE[sid]:<28} {s.id:<18} {quick:<24} {'yes':<5} {s.what}")
    lines.append("")
    lines.append("REMOTE ONLY (listed in every report, never run locally)")
    for i, c, w in REMOTE_ROWS:
        lines.append(f"  {c}: {w}")
    return "\n".join(lines) + "\n"


def make_ctx(ns: argparse.Namespace, root: Path = ROOT) -> Ctx:
    ctx = Ctx(root=root, mode=ns.mode, allow_dirty=ns.allow_dirty, emulator_serial=ns.emulator)
    sim = os.environ.get("PREFLIGHT_SIMULATE_MISSING", "")
    ctx.simulated_missing = frozenset(t.strip() for t in sim.split(",") if t.strip())
    rc, sha = ctx.git("rev-parse", "HEAD")
    if rc != 0:
        raise SystemExit("not a git repository: " + str(root))
    ctx.sha = sha.strip()
    ctx.short = ctx.git("rev-parse", "--short=12", "HEAD")[1].strip()
    ctx.branch = ctx.git("rev-parse", "--abbrev-ref", "HEAD")[1].strip()
    ctx.out = root / "build" / "preflight" / ctx.short
    ctx.logs = ctx.out / "logs"
    venv = root / ".tools/venv/bin/python"
    ctx.py = str(venv) if venv.is_file() else "python3"
    ctx.path_dirs = [root / ".tools/bin", Path.home() / ".cargo/bin"]
    for base in ("origin/candidate", "candidate"):
        rc, mb = ctx.git("merge-base", "HEAD", base)
        if rc == 0 and mb.strip():
            ctx.base = mb.strip()
            break
    return ctx


def detect_changes(ctx: Ctx, ns: argparse.Namespace) -> None:
    if ns.areas:
        ctx.areas, ctx.areas_note = set(ns.areas), "from --areas"
        return
    if not ctx.base:
        ctx.areas, ctx.areas_note = set(ALL_AREAS), "no merge base with origin/candidate: assuming everything changed (git fetch origin candidate)"
        return
    rc, tracked = ctx.git("diff", "--name-only", "--no-renames", ctx.base)
    rc, untracked = ctx.git("ls-files", "--others", "--exclude-standard")
    paths = [p for p in (tracked + "\n" + untracked).splitlines() if p]
    ctx.areas = detect_areas(paths)
    ctx.areas_note = f"{len(paths)} changed path(s) vs merge base {ctx.base[:9]} plus the working tree"


def main(argv: Optional[list] = None, root: Path = ROOT, steps: Optional[list] = None) -> int:
    """`root` and `steps` are test seams: a scratch repository and a hand-made step list."""
    ns = parse_args(sys.argv[1:] if argv is None else argv)
    if ns.list:
        sys.stdout.write(list_plan())
        return 0
    ctx = make_ctx(ns, root)
    color = sys.stdout.isatty() and not ns.no_color and "NO_COLOR" not in os.environ
    detect_changes(ctx, ns)
    plan = select_plan(steps if steps is not None else build_steps(), ctx, ns.only or None)
    ctx.plan_tools = {t for s in plan for t in s.tools}
    ctx.plan_ids = {s.id for s in plan}
    shutil.rmtree(ctx.logs, ignore_errors=True)
    ctx.logs.mkdir(parents=True, exist_ok=True)
    ctx.baseline = fingerprint(ctx)
    ctx.facts["started"] = datetime.datetime.now().astimezone().isoformat(timespec="seconds")
    partial = bool(ns.only)
    t0 = time.monotonic()
    print(f"preflight {ctx.mode}: {len(plan)} steps, commit {ctx.short} ({ctx.branch}), "
          f"areas: {', '.join(sorted(ctx.areas)) if not ctx.full else 'all'}; logs in {os.path.relpath(ctx.logs, os.getcwd())}/",
          flush=True)
    if ctx.areas_note and not ctx.full:
        print(f"  ({ctx.areas_note})", flush=True)
    printlock = threading.Lock()

    def on_done(d: Done) -> None:
        with printlock:
            r = d.result
            if r.status == SKIPPED and d.seconds == 0:
                return  # cascaded skips are listed in the final table
            print(f"[{time.monotonic() - t0:6.1f}s] {r.status:<8} {d.step.stage}/{d.step.id} ({d.seconds:.1f}s) {r.detail}"[:230],
                  flush=True)

    sched = Scheduler(ctx, plan, parallel=not ns.sequential, on_done=on_done)

    def interrupt(signum, frame):  # noqa: ARG001
        if ctx.runner.cancelled.is_set():
            ctx.runner.kill_all(grace=0.2)
            os._exit(130)  # second signal: leave immediately
        ctx.runner.cancelled.set()
        print("\ninterrupted: killing child processes (Ctrl-C again to leave immediately) ...", file=sys.stderr, flush=True)
        ctx.runner.kill_all()

    if threading.current_thread() is threading.main_thread():
        signal.signal(signal.SIGINT, interrupt)
        signal.signal(signal.SIGTERM, interrupt)
    try:
        done = sched.run()
    finally:
        ctx.runner.kill_all(grace=1.0)
    total = time.monotonic() - t0
    rep = build_report(ctx, plan, done, total, partial)
    if ctx.runner.cancelled.is_set():
        rep["result"], rep["exitCode"] = "INTERRUPTED", 130
    write_reports(ctx, rep)
    sys.stdout.write("\n" + render_text(rep, color=color))
    return rep["exitCode"]


if __name__ == "__main__":
    raise SystemExit(main())
