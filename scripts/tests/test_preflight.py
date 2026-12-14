"""Tests for scripts/ci/preflight.py: argument parsing, status aggregation, exit codes, change detection,
REMOTE ONLY rows, simulated missing tools and the scheduler. Fakes only: no heavy builds, no emulator."""
from __future__ import annotations

import io
import json
import os
import shlex
import subprocess
import tempfile
import unittest
from contextlib import redirect_stderr, redirect_stdout
from pathlib import Path
from unittest import mock

import helpers  # noqa: F401  (puts scripts/ci on sys.path)
import preflight as pf

REPO = Path(__file__).resolve().parents[2]


def git_repo() -> Path:
    root = Path(tempfile.mkdtemp())
    run = lambda *a: subprocess.run(["git", *a], cwd=root, check=True, capture_output=True)  # noqa: E731
    run("init", "-q", "-b", "main")
    run("config", "user.email", "t@example.invalid")
    run("config", "user.name", "t")
    (root / "a.txt").write_text("one\n")
    run("add", "a.txt")
    run("commit", "-q", "-m", "init")
    return root


def fake_ctx(root: Path | None = None, mode: str = "quick", **kw) -> pf.Ctx:
    root = root or Path(tempfile.mkdtemp())
    ctx = pf.Ctx(root=root, mode=mode, **kw)
    ctx.out = root / "build/preflight/x"
    ctx.logs = ctx.out / "logs"
    ctx.logs.mkdir(parents=True)
    return ctx


def cmd_step(sid: str, argv: list, lane: str = "py", stage: str = "tests", **kw) -> pf.Step:
    return pf.Step(sid, stage, sid, lane, cmd=lambda c: argv, **kw)


class ArgumentParsing(unittest.TestCase):
    def test_defaults_to_quick(self):
        ns = pf.parse_args([])
        self.assertEqual((ns.mode, ns.list, ns.only, ns.allow_dirty), ("quick", False, [], False))

    def test_full_and_flags(self):
        ns = pf.parse_args(["full", "--only", "build,verify", "--only", "smoke", "--allow-dirty", "--sequential"])
        self.assertEqual(ns.mode, "full")
        self.assertEqual(ns.only, ["build", "verify", "smoke"])
        self.assertTrue(ns.allow_dirty and ns.sequential)

    def test_only_accepts_step_ids(self):
        self.assertEqual(pf.parse_args(["--only", "clippy"]).only, ["clippy"])

    def test_usage_errors_exit_2(self):
        for argv in (["bogus"], ["--only", "nope"], ["--areas", "mars"], ["--emulator", "R5CT1234"], ["--wat"]):
            with self.subTest(argv=argv), redirect_stderr(io.StringIO()):
                with self.assertRaises(SystemExit) as cm:
                    pf.parse_args(argv)
                self.assertEqual(cm.exception.code, 2)

    def test_areas_all_expands(self):
        self.assertEqual(pf.parse_args(["--areas", "all"]).areas, pf.ALL_AREAS)
        self.assertEqual(pf.parse_args(["--areas", "rust,docs"]).areas, {"rust", "docs"})

    def test_emulator_serial_must_be_an_emulator(self):
        self.assertTrue(pf.valid_emulator_serial("emulator-5554"))
        for bad in ("", "R5CT1234", "192.168.1.5:5555", "emulator-", "emulator-55a4", "xemulator-5554"):
            self.assertFalse(pf.valid_emulator_serial(bad), bad)


class Aggregation(unittest.TestCase):
    def test_stage_status(self):
        self.assertEqual(pf.aggregate([pf.PASS, pf.PASS]), pf.PASS)
        self.assertEqual(pf.aggregate([pf.PASS, pf.SKIPPED]), pf.PASS)
        self.assertEqual(pf.aggregate([pf.SKIPPED, pf.SKIPPED]), pf.SKIPPED)
        self.assertEqual(pf.aggregate([pf.PASS, pf.BLOCKED]), pf.BLOCKED)
        self.assertEqual(pf.aggregate([pf.BLOCKED, pf.FAIL, pf.PASS]), pf.FAIL)
        self.assertEqual(pf.aggregate([]), pf.SKIPPED)

    def ov(self, statuses, **kw):
        base = dict(mode="full", dirty_tracked=0, allow_dirty=False, partial=False)
        base.update(kw)
        return pf.overall(statuses, **base)

    def test_exit_codes(self):
        self.assertEqual(self.ov({"a": pf.PASS, "b": pf.SKIPPED}), (0, "READY"))
        self.assertEqual(self.ov({"a": pf.PASS}, mode="quick"), (0, "OK"))
        self.assertEqual(self.ov({"a": pf.FAIL}), (1, "NOT READY"))
        self.assertEqual(self.ov({"a": pf.BLOCKED}, mode="quick"), (1, "NOT READY"))

    def test_dirty_tree_is_never_a_ready_candidate(self):
        code, label = self.ov({"a": pf.PASS}, dirty_tracked=3)
        self.assertEqual(code, 1)
        self.assertIn("NOT A CANDIDATE: uncommitted changes", label)
        code, label = self.ov({"a": pf.PASS}, dirty_tracked=3, allow_dirty=True)
        self.assertEqual(code, 0)
        self.assertNotIn("READY", label.replace("NOT A CANDIDATE", ""))
        self.assertIn("NOT A CANDIDATE", label)

    def test_dirty_tree_does_not_block_quick(self):
        self.assertEqual(self.ov({"a": pf.PASS}, mode="quick", dirty_tracked=9), (0, "OK"))

    def test_behind_candidate_is_not_a_candidate(self):
        code, label = self.ov({"a": pf.PASS}, behind=2)
        self.assertEqual(code, 1)
        self.assertIn("behind origin/candidate", label)
        self.assertEqual(self.ov({"a": pf.PASS}, mode="quick", behind=2), (0, "OK"))

    def test_partial_run_is_not_ready(self):
        code, label = self.ov({"a": pf.PASS}, partial=True)
        self.assertEqual(code, 0)
        self.assertTrue(label.startswith("PARTIAL"))


class GradleFailureDetail(unittest.TestCase):
    def test_tail_line_reports_what_went_wrong_not_the_task_summary(self):
        log = ("$ ./gradlew\n> Task :app:compileDebugKotlin FAILED\n* What went wrong:\nExecution failed for task ':app:x'.\n"
               "> boom\nBUILD FAILED in 3s\n108 actionable tasks: 1 executed\nConsider enabling configuration cache\n[exit 1]\n")
        self.assertEqual(pf.tail_line(log), "Execution failed for task ':app:x'.")
        self.assertEqual(pf.tail_line("a\n12 actionable tasks: 1 executed\nConsider enabling configuration cache to speed\n"), "a")


class ChangeDetection(unittest.TestCase):
    def test_areas(self):
        self.assertEqual(pf.detect_areas(["android/app/src/main/java/io/github/bruno0416/app/features/explore/X.kt"]), {"kotlin"})
        self.assertEqual(pf.detect_areas(["rust/crates/engine/src/lib.rs"]), {"rust"})
        self.assertEqual(pf.detect_areas(["docs/a.md"]), {"docs"})
        self.assertEqual(pf.detect_areas(["scripts/ci/x.sh"]), {"infra"})
        self.assertEqual(pf.detect_areas([".github/workflows/ci.yml"]), {"infra"})

    def test_bridge_change_pulls_in_both_sides(self):
        for path in ("rust/crates/engine_jni/src/lib.rs",
                     "android/app/src/main/java/io/github/bruno0416/app/core/bridge/NativeEngine.kt",
                     "android/app/src/main/java/io/github/bruno0416/app/core/model/Wallpaper.kt"):
            self.assertTrue({"rust", "kotlin", "bridge"} <= pf.detect_areas([path]), path)

    def test_generators_map_to_their_side(self):
        self.assertIn("kotlin", pf.detect_areas(["external/fluent-icons-compose"]))

    def test_unrelated_paths_select_nothing(self):
        self.assertEqual(pf.detect_areas(["LICENSE", ".gitignore"]), set())

    def test_detect_changes_uses_merge_base_and_working_tree(self):
        root = git_repo()
        subprocess.run(["git", "branch", "candidate"], cwd=root, check=True)
        subprocess.run(["git", "update-ref", "refs/remotes/origin/candidate", "HEAD"], cwd=root, check=True)
        (root / "android").mkdir()
        (root / "android/x.kt").write_text("//\n")  # untracked file counts
        (root / "a.txt").write_text("two\n")
        ns = pf.parse_args([])
        ctx = pf.make_ctx(ns, root)
        pf.detect_changes(ctx, ns)
        self.assertEqual(ctx.areas, {"kotlin"})
        self.assertIsNotNone(ctx.base)

    def test_no_merge_base_assumes_everything(self):
        root = git_repo()
        ns = pf.parse_args([])
        ctx = pf.make_ctx(ns, root)
        pf.detect_changes(ctx, ns)
        self.assertEqual(ctx.areas, pf.ALL_AREAS)
        self.assertIn("no merge base", ctx.areas_note)


class PlanSelection(unittest.TestCase):
    def ids(self, mode="quick", areas=(), only=None):
        ctx = fake_ctx(mode=mode, areas=set(areas))
        return {s.id for s in pf.select_plan(pf.build_steps(), ctx, only)}

    def test_quick_runs_only_changed_areas(self):
        ids = self.ids(areas={"kotlin"})
        self.assertTrue({"kotlin-tests", "validators"} <= ids)
        self.assertFalse({"cargo-test", "clippy", "build-apk", "smoke", "library-pins", "infra"} & ids)

    def test_quick_without_changes_still_checks_git_and_validators(self):
        ids = self.ids()
        self.assertEqual(ids, {"env", "git-status", "conflict-markers", "diff-check", "forbidden-files",
                               "validators", "tree-unchanged"})

    def test_full_includes_everything(self):
        ids = self.ids("full")
        self.assertTrue({"build-apk", "verify-apk", "manifest", "smoke", "android-lint", "library-pins",
                         "release-tags", "cargo-test", "kotlin-tests", "infra"} <= ids)

    def test_only_selects_stage_and_always_keeps_env(self):
        self.assertEqual(self.ids("full", only=["smoke"]), {"env", "smoke", "tree-unchanged"})

    def test_dependencies_are_pruned_to_the_plan(self):
        ctx = fake_ctx(mode="full")
        plan = {s.id: s for s in pf.select_plan(pf.build_steps(), ctx, ["verify"])}
        self.assertNotIn("build-apk", plan["verify-apk"].needs)  # build is not selected
        self.assertIn("env", plan["verify-apk"].needs)
        self.assertEqual(plan["env"].needs, ())

    def test_every_dependency_points_to_an_earlier_lane_or_step(self):
        ctx = fake_ctx(mode="full")
        plan = pf.select_plan(pf.build_steps(), ctx)
        by = {s.id: s for s in plan}
        order = pf.Scheduler.LANE_ORDER
        for s in plan:
            for d in s.needs + s.waits:
                self.assertLessEqual(order.index(by[d].lane), order.index(s.lane), f"{s.id} -> {d}")

    def test_build_is_unsigned_and_android_steps_are_serialised(self):
        by = {s.id: s for s in pf.build_steps()}
        self.assertIn("debug-signed", by["build-apk"].what)
        self.assertEqual({by[i].lane for i in ("android-lint", "build-apk", "verify-apk", "smoke")}, {"android"})

    def test_commands_stay_in_sync_with_run_checks(self):
        text = (REPO / "scripts/ci/run_checks.sh").read_text(encoding="utf-8")
        ctx = fake_ctx()
        for sid in ("cargo-fmt", "clippy", "cargo-test"):
            step = next(s for s in pf.build_steps() if s.id == sid)
            self.assertIn(shlex.join(step.cmd(ctx)), text, f"{sid} drifted from scripts/ci/run_checks.sh")
        for sid, scope in (("kotlin-tests", "kotlin"), ("library-pins", "libraries"), ("android-lint", "android-lint")):
            step = next(s for s in pf.build_steps() if s.id == sid)
            self.assertEqual(step.cmd(ctx), ["bash", "scripts/ci/run_checks.sh", scope])
            self.assertRegex(text, rf"(?m)^  {scope}\)", f"run_checks.sh has no scope {scope}")


class RemoteRows(unittest.TestCase):
    def test_rows_cover_the_github_only_checks(self):
        text = " ".join(c for _, c, _ in pf.REMOTE_ROWS).lower()
        for needle in ("rulesets", "signing", "promotion", "tag creation", "release publication"):
            self.assertIn(needle, text)

    def test_listed_by_list_and_present_in_every_report(self):
        listing = pf.list_plan()
        self.assertIn("REMOTE ONLY", listing)
        ctx = fake_ctx()
        rep = pf.build_report(ctx, [], {}, 0.0, False)
        self.assertEqual(len(rep["remoteOnly"]), len(pf.REMOTE_ROWS))
        self.assertTrue(all(r["status"] == pf.REMOTE for r in rep["remoteOnly"]))
        text = pf.render_text(rep)
        self.assertEqual(text.count("REMOTE ONLY  "), len(pf.REMOTE_ROWS))
        self.assertIn("RESULT:", text)


class Scheduler(unittest.TestCase):
    def run_plan(self, steps, **kw):
        ctx = fake_ctx(**kw)
        done = pf.Scheduler(ctx, steps, parallel=True).run()
        return ctx, done

    def test_pass_and_fail_come_from_the_exit_code(self):
        _, done = self.run_plan([cmd_step("ok", ["true"]), cmd_step("bad", ["false"], lane="rust")])
        self.assertEqual(done["ok"].result.status, pf.PASS)
        self.assertEqual(done["bad"].result.status, pf.FAIL)
        self.assertIn("exit 1", done["bad"].result.detail)

    def test_missing_command_is_blocked_not_failed(self):
        _, done = self.run_plan([cmd_step("x", ["definitely-not-installed-tool-xyz"])])
        self.assertEqual(done["x"].result.status, pf.BLOCKED)

    def test_needs_skips_dependents_with_a_reason(self):
        steps = [cmd_step("a", ["false"]), cmd_step("b", ["true"], lane="rust", needs=("a",))]
        _, done = self.run_plan(steps)
        self.assertEqual(done["b"].result.status, pf.SKIPPED)
        self.assertIn("a is FAIL", done["b"].result.detail)

    def test_no_fail_fast_between_independent_steps(self):
        steps = [cmd_step("a", ["false"]), cmd_step("b", ["true"], lane="rust"), cmd_step("c", ["true"], lane="kotlin")]
        _, done = self.run_plan(steps)
        self.assertEqual([done[i].result.status for i in "abc"], [pf.FAIL, pf.PASS, pf.PASS])

    def test_waits_orders_lanes(self):
        slow = cmd_step("slow", ["bash", "-c", "sleep 0.4; echo done"], lane="rust")
        after = cmd_step("after", ["true"], lane="codegen", waits=("slow",))
        _, done = self.run_plan([slow, after])
        self.assertGreaterEqual(done["after"].start, done["slow"].end)

    def test_environment_failure_skips_everything_else(self):
        env = pf.Step("env", "env", "env", "pre", fn=lambda c, s: pf.Result(pf.BLOCKED, "missing x", ["fix x"]))
        other = cmd_step("t", ["true"], lane="rust", needs=("env",))
        _, done = self.run_plan([env, other])
        self.assertEqual(done["t"].result.status, pf.SKIPPED)
        self.assertIn("fail-fast", done["t"].result.detail)

    def test_crashing_step_is_a_failure(self):
        def boom(ctx, step):
            raise RuntimeError("kaput")
        _, done = self.run_plan([pf.Step("boom", "tests", "boom", "py", fn=boom)])
        self.assertEqual(done["boom"].result.status, pf.FAIL)
        self.assertIn("kaput", done["boom"].result.detail)

    def test_sequential_mode_gives_the_same_result(self):
        ctx = fake_ctx()
        steps = [cmd_step("a", ["true"]), cmd_step("b", ["false"], lane="rust", waits=("a",))]
        done = pf.Scheduler(ctx, steps, parallel=False).run()
        self.assertEqual((done["a"].result.status, done["b"].result.status), (pf.PASS, pf.FAIL))

    def test_signing_secrets_never_reach_children(self):
        ctx = fake_ctx()
        with mock.patch.dict(os.environ, {"ANDROID_KEYSTORE_PASSWORD": "x", "ANDROID_KEY_ALIAS": "y"}):
            env = ctx.child_env()
        self.assertFalse(set(pf.SIGNING_ENV) & set(env))

    def test_child_processes_are_killed(self):
        ctx = fake_ctx()
        marker = ctx.logs / "ran"
        p = subprocess.Popen(["bash", "-c", f"sleep 30; touch {marker}"], start_new_session=True)
        ctx.runner.add(p)
        ctx.runner.cancelled.set()
        ctx.runner.kill_all(grace=1.0)
        self.assertIsNotNone(p.poll())
        self.assertFalse(marker.exists())


class MainEndToEnd(unittest.TestCase):
    def run_main(self, argv, steps, env=None):
        root = git_repo()
        out = io.StringIO()
        with mock.patch.dict(os.environ, env or {}), redirect_stdout(out), redirect_stderr(io.StringIO()):
            code = pf.main(argv, root=root, steps=steps)
        reports = list((root / "build/preflight").glob("*/report.json"))
        self.assertEqual(len(reports), 1)
        return code, json.loads(reports[0].read_text()), reports[0].parent, out.getvalue()

    def passing(self):
        return [pf.Step("env", "env", "env", "pre", fn=lambda c, s: pf.Result(pf.PASS, "ok")),
                cmd_step("t", ["true"], lane="rust")]

    def test_success_writes_reports_and_exits_0(self):
        code, rep, d, out = self.run_main(["--only", "tests"], self.passing())
        self.assertEqual(code, 0)
        self.assertEqual(rep["exitCode"], 0)
        self.assertTrue((d / "report.txt").is_file() and (d / "logs/tests.t.log").is_file())
        self.assertEqual(len(rep["remoteOnly"]), len(pf.REMOTE_ROWS))
        self.assertEqual(len(rep["commit"]), 40)

    def test_failing_check_propagates_exit_1(self):
        steps = self.passing() + [cmd_step("lint", ["bash", "-c", "echo formatting error >&2; exit 3"], lane="kotlin", stage="format")]
        code, rep, _, out = self.run_main(["--only", "tests,format"], steps)
        self.assertEqual(code, 1)
        self.assertEqual(rep["result"], "NOT READY")
        stage = next(s for s in rep["stages"] if s["id"] == "format")
        self.assertEqual(stage["status"], pf.FAIL)
        self.assertIn("formatting error", stage["steps"][0]["detail"])

    def test_simulated_missing_tool_is_blocked_with_a_hint_and_exit_1(self):
        steps = [pf.Step("env", "env", "env", "pre", fn=pf.step_env), cmd_step("t", ["true"], lane="rust")]
        code, rep, _, out = self.run_main(["--only", "tests"], steps, env={"PREFLIGHT_SIMULATE_MISSING": "git"})
        self.assertEqual(code, 1)
        env_stage = next(s for s in rep["stages"] if s["id"] == "env")
        self.assertEqual(env_stage["status"], pf.BLOCKED)
        self.assertTrue(env_stage["steps"][0]["hints"])
        self.assertIn("HOW TO FIX", out)

    def test_simulated_missing_actionlint_hint(self):
        ctx = fake_ctx(simulated_missing=frozenset({"actionlint"}))
        ok, detail, hint = pf._tool_check(ctx, "actionlint", pf.pins(REPO))
        self.assertFalse(ok)
        self.assertIn("install_tools.sh", hint)

    def test_dirty_full_run_is_not_a_candidate(self):
        root = git_repo()
        (root / "a.txt").write_text("changed\n")
        steps = [pf.Step("env", "env", "env", "pre", fn=lambda c, s: pf.Result(pf.PASS, "ok")),
                 pf.Step("git-status", "git", "status", "pre", fn=pf.step_git_status)]
        out = io.StringIO()
        with redirect_stdout(out), redirect_stderr(io.StringIO()):
            code = pf.main(["full", "--only", "git"], root=root, steps=steps)
        self.assertEqual(code, 1)
        self.assertIn("NOT A CANDIDATE", out.getvalue())

    def test_full_run_behind_origin_candidate_fails(self):
        root = git_repo()
        run = lambda *a: subprocess.run(["git", *a], cwd=root, check=True, capture_output=True)  # noqa: E731
        run("checkout", "-q", "-b", "side")
        (root / "b.txt").write_text("x\n")
        run("add", "b.txt")
        run("commit", "-q", "-m", "ahead")
        run("update-ref", "refs/remotes/origin/candidate", "side")
        run("checkout", "-q", "main")  # HEAD no longer contains origin/candidate
        steps = [pf.Step("env", "env", "env", "pre", fn=lambda c, s: pf.Result(pf.PASS, "ok")),
                 pf.Step("git-status", "git", "status", "pre", fn=pf.step_git_status)]
        out = io.StringIO()
        with redirect_stdout(out), redirect_stderr(io.StringIO()):
            code = pf.main(["full", "--only", "git"], root=root, steps=steps)
        self.assertEqual(code, 1)
        self.assertIn("behind origin/candidate", out.getvalue())

    def test_unusual_cwd_and_list_via_the_wrapper(self):
        with tempfile.TemporaryDirectory() as td:
            p = subprocess.run([str(REPO / "scripts/ci/preflight.sh"), "--list"], cwd=td, capture_output=True, text=True)
        self.assertEqual(p.returncode, 0, p.stderr)
        self.assertIn("REMOTE ONLY", p.stdout)
        self.assertIn("Functional smoke", p.stdout)

    def test_usage_error_through_the_wrapper_exits_2(self):
        p = subprocess.run([str(REPO / "scripts/ci/preflight.sh"), "--nope"], capture_output=True, text=True)
        self.assertEqual(p.returncode, 2)


class GitIntegrityHelpers(unittest.TestCase):
    def test_forbidden_tracked_files(self):
        bad = dict(pf.forbidden_tracked([
            "app/build/app/outputs/app-release.apk", "x/libfoo.so", "release.keystore", "android/local.properties",
            ".env", "app/.env.production", "rust/target/debug/x", "app/.dart_tool/package_config.json",
            "app/lib/main.dart", ".env.example", "app/android/gradle.properties", "docs/build-notes.md"]))
        self.assertEqual(sorted(bad), sorted([
            "app/build/app/outputs/app-release.apk", "x/libfoo.so", "release.keystore", "android/local.properties",
            ".env", "app/.env.production", "rust/target/debug/x", "app/.dart_tool/package_config.json"]))

    def test_conflict_markers_need_a_full_block(self):
        block = "a\n<<<<<<< HEAD\nx\n=======\ny\n>>>>>>> branch\n"
        self.assertEqual(pf.conflict_files({"f": block, "g": "Title\n=======\ntext\n", "h": "<<<<<<< only\n"}), ["f"])

    def test_porcelain_counts(self):
        self.assertEqual(pf.parse_porcelain(" M a\n?? b\nA  c\n?? d\n"), (2, 2))
        self.assertEqual(pf.parse_porcelain(""), (0, 0))

    def test_tree_fingerprint_detects_changes(self):
        root = git_repo()
        ctx = fake_ctx(root)
        ctx.baseline = pf.fingerprint(ctx)
        step = pf.Step("tree-unchanged", "git", "t", "final", fn=pf.step_tree_unchanged)
        self.assertEqual(pf.step_tree_unchanged(ctx, step).status, pf.PASS)
        (root / "a.txt").write_text("changed\n")
        self.assertEqual(pf.step_tree_unchanged(ctx, step).status, pf.FAIL)

    def test_parse_infra_table(self):
        out = ("CHECK                              STATUS          DETAIL\n"
               "-----                              ------          ------\n"
               "actionlint                         PASS            \n"
               "workflow policy                    BLOCKED         PyYAML missing\n"
               "docs links/anchors/mermaid         FAIL            exit 1\n"
               "unit tests                         PASS            Ran 302 tests OK \n")
        self.assertEqual([s for _, s in pf.parse_infra_table(out)], ["PASS", "BLOCKED", "FAIL", "PASS"])
        ctx = fake_ctx()
        self.assertEqual(pf.judge_infra(ctx, None, 1, out).status, pf.FAIL)
        self.assertEqual(pf.judge_infra(ctx, None, 0, out.replace("FAIL   ", "PASS   ")).status, pf.BLOCKED)
        ok = out.replace("BLOCKED", "PASS   ").replace("FAIL   ", "PASS   ")
        self.assertEqual(pf.judge_infra(ctx, None, 0, ok).status, pf.PASS)


class EmulatorSafety(unittest.TestCase):
    ADB = "List of devices attached\nR5CT123ABC\tdevice\nemulator-5556\toffline\nemulator-5554\tdevice\n"

    def test_only_online_emulators_are_eligible(self):
        devs = pf.parse_adb_devices(self.ADB)
        self.assertEqual(pf.pick_emulator(devs)[0], "emulator-5554")
        self.assertIsNone(pf.pick_emulator(devs, "R5CT123ABC")[0])
        self.assertIsNone(pf.pick_emulator(devs, "emulator-5556")[0])

    def test_physical_device_alone_is_never_used(self):
        serial, why = pf.pick_emulator(pf.parse_adb_devices("List of devices attached\nR5CT123ABC\tdevice\n"))
        self.assertIsNone(serial)
        self.assertIn("no booted emulator", why)

    def test_smoke_refuses_physical_serial_and_review_package(self):
        root = git_repo()
        ctx = fake_ctx(root, mode="full")
        step = pf.Step("smoke", "smoke", "s", "android", fn=pf.step_smoke)
        ctx.facts["release"] = {"app_id": "io.example.app", "version": "1.0.0", "code": 1, "artifact": "x-1.0.0.apk"}
        ctx.facts["serial"] = "R5CT123ABC"
        res = pf.step_smoke(ctx, step)
        self.assertEqual(res.status, pf.BLOCKED)
        ctx.facts["release"]["app_id"] = "io.example.app.review"
        self.assertEqual(pf.step_smoke(ctx, step).status, pf.FAIL)

    def test_smoke_refuses_to_touch_an_existing_install(self):
        ctx = fake_ctx(mode="full")
        apk_dir = ctx.out / "apk"
        apk_dir.mkdir()
        (apk_dir / "x-1.0.0.apk").write_bytes(b"x")
        ctx.facts.update({"release": {"app_id": "io.example.app", "version": "1.0.0", "code": 1,
                                      "artifact": "x-1.0.0.apk"}, "serial": "emulator-5554"})
        step = pf.Step("smoke", "smoke", "s", "android", fn=pf.step_smoke)
        calls = []

        def fake_adb(c, serial, *args, timeout=60):
            calls.append(args)
            return 0, "package:io.example.app\npackage:io.example.app.review\n"
        with mock.patch.object(pf, "_adb", fake_adb):
            res = pf.step_smoke(ctx, step)
        self.assertEqual(res.status, pf.BLOCKED)
        self.assertIn("never replaces or removes", res.detail)
        self.assertFalse([c for c in calls if c and c[0] in ("uninstall", "install")])


class ReleaseMetadata(unittest.TestCase):
    def test_version_step_reads_the_real_repository(self):
        ctx = fake_ctx(mode="full")
        ctx.root = REPO
        res = pf.step_release_version(ctx, pf.Step("release-version", "release", "r", "py"))
        self.assertEqual(res.status, pf.PASS, res.detail)
        rel = ctx.facts["release"]
        self.assertRegex(rel["artifact"], r"^[a-z]+-\d+\.\d+\.\d+.*\.apk$")
        self.assertFalse(rel["app_id"].endswith(".review"))

    def test_pins_are_read_from_the_repository(self):
        p = pf.pins(REPO)
        self.assertRegex(p["gradle"], r"^\d+\.\d+(\.\d+)?$")
        self.assertRegex(p["rust"], r"^\d+\.\d+\.\d+$")
        self.assertRegex(p["ndk"], r"^\d+\.\d+\.\d+$")
        self.assertEqual(p["java"], "21")


if __name__ == "__main__":
    unittest.main()
