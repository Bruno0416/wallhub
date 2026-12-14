"""provenance.py: reuse / docs-scope / promotion-tree decisions. Real git repositories, a fake GitHub reader, no network."""
import contextlib
import io
import os
import subprocess
import tempfile
import unittest
from pathlib import Path

import helpers  # noqa: F401
import provenance as pv

REPO = "Bruno0416/wallhub"


def gate(conclusion="success", status="completed", app="github-actions", name="Candidate gate", at="2026-12-10T10:00:00Z"):
    return {"name": name, "status": status, "conclusion": conclusion, "completed_at": at, "started_at": at,
            "app": {"slug": app}}


class FakeReader:
    def __init__(self):
        self.pulls: dict = {}
        self.trees: dict = {}
        self.runs: dict = {}
        self.error: Exception | None = None
        self.calls: list = []

    def _maybe_fail(self):
        if self.error:
            raise self.error

    def pulls_for_commit(self, sha):
        self.calls.append(("pulls", sha))
        self._maybe_fail()
        return self.pulls.get(sha, [])

    def commit_tree(self, sha):
        self.calls.append(("tree", sha))
        self._maybe_fail()
        return self.trees[sha]

    def check_runs(self, sha):
        self.calls.append(("checks", sha))
        self._maybe_fail()
        return self.runs.get(sha, [])


class GitCase(unittest.TestCase):
    def setUp(self):
        td = tempfile.TemporaryDirectory()
        self.addCleanup(td.cleanup)
        self.r = Path(td.name)
        self.env = {"GIT_AUTHOR_NAME": "t", "GIT_AUTHOR_EMAIL": "t@example.invalid", "GIT_COMMITTER_NAME": "t",
                    "GIT_COMMITTER_EMAIL": "t@example.invalid", "PATH": os.environ["PATH"], "HOME": td.name}
        self.g("init", "-q", "-b", "candidate")
        self.write({"app/main.dart": "v1", "docs/a.md": "a", "README.md": "r"})
        self.tip = self.commit("root")

    def g(self, *a):
        return subprocess.run(["git", "-C", str(self.r), "-c", "commit.gpgsign=false", *a], check=True,
                              capture_output=True, text=True, env=self.env).stdout.strip()

    def write(self, files):
        for name, content in files.items():
            p = self.r / name
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_text(content)

    def commit(self, msg):
        self.g("add", "-A")
        self.g("commit", "-q", "-m", msg)
        return self.g("rev-parse", "HEAD")

    def tree(self, sha):
        return self.g("rev-parse", f"{sha}^{{tree}}")

    def pr_head(self, files, parent=None):
        """A commit on a PR branch from `parent` (default: the candidate tip) with `files` written on top."""
        self.g("checkout", "-q", "-B", "feature", parent or self.tip)
        self.write(files)
        return self.commit("feat: change")

    def squash(self, head, parent=None):
        """What a squash merge produces when the PR is up to date: the PR head tree on top of the tip."""
        return self.g("commit-tree", self.tree(head), "-p", parent or self.tip, "-m", "squash")


class TestReuse(GitCase):
    def setUp(self):
        super().setUp()
        self.head = self.pr_head({"app/main.dart": "v2"})
        self.x = self.squash(self.head)
        self.c = FakeReader()
        self.c.trees[self.head] = self.tree(self.head)
        self.c.runs[self.head] = [gate()]
        self.c.pulls[self.x] = [self.pr()]

    def pr(self, **over):
        pr = {"number": 7, "merged_at": "2026-12-10T10:00:00Z", "merge_commit_sha": self.x,
              "base": {"ref": "candidate"}, "head": {"sha": self.head, "repo": {"full_name": REPO}}}
        for k, v in over.items():
            pr[k].update(v) if isinstance(v, dict) else pr.__setitem__(k, v)
        return pr

    def decide(self, sha=None):
        return pv.decide_reuse(self.r, sha or self.x, self.c, REPO, sleep=lambda _s: None)

    def assert_full(self, d, text=None):
        self.assertEqual(d.fields, {"reuse": "false", "reuse_source": ""}, d.reason)
        if text:
            self.assertIn(text, d.reason)

    def test_identical_tree_with_green_gate_is_reused(self):
        d = self.decide()
        self.assertEqual(d.fields, {"reuse": "true", "reuse_source": self.head}, d.reason)

    def test_base_moved_so_tree_differs_runs_everything(self):
        # candidate gained a commit the PR never saw; the squash result = new tip + PR change, a tree nobody validated
        self.g("checkout", "-q", "-B", "candidate", self.tip)
        self.write({"app/other.dart": "z"})
        newer = self.commit("another PR landed first")
        self.write({"app/main.dart": "v2"})
        x = self.commit("squash of the first PR")
        self.assertNotEqual(self.tree(x), self.tree(self.head))
        self.c.pulls[x] = [self.pr(merge_commit_sha=x)]
        self.assert_full(self.decide(x), "differs")
        self.assertTrue(newer)

    def test_one_byte_difference_is_a_different_tree(self):
        other = self.pr_head({"app/main.dart": "v2 "})
        x = self.squash(other)
        self.c.pulls[x] = [self.pr(merge_commit_sha=x)]
        self.assert_full(self.decide(x), "differs")

    def test_no_associated_pull_request(self):
        self.c.pulls[self.x] = []
        self.assert_full(self.decide(), "no pull request")

    def test_association_lag_is_retried_then_fails_closed(self):
        sleeps: list = []
        real = self.c.pulls_for_commit
        answers = iter([[], [], [self.pr()]])
        self.c.pulls_for_commit = lambda sha: next(answers, [])
        d = pv.decide_reuse(self.r, self.x, self.c, REPO, sleep=sleeps.append)
        self.assertEqual(d.fields["reuse"], "true")
        self.assertEqual(len(sleeps), 2)
        self.c.pulls_for_commit = lambda sha: []
        sleeps.clear()
        d = pv.decide_reuse(self.r, self.x, self.c, REPO, attempts=3, sleep=sleeps.append)
        self.assertEqual(d.fields["reuse"], "false")
        self.assertEqual(len(sleeps), 2)
        self.c.pulls_for_commit = real

    def test_unmerged_wrong_base_foreign_merge_commit_or_fork(self):
        cases = [({"merged_at": None}, "not merged"), ({"base": {"ref": "main"}}, "not 'candidate'"),
                 ({"merge_commit_sha": "f" * 40}, "merge commit is not this commit"),
                 ({"head": {"repo": {"full_name": "evil/wallhub"}}}, "head repository"),
                 ({"head": {"sha": "xyz"}}, "head SHA unknown")]
        for over, text in cases:
            self.c.pulls[self.x] = [self.pr(**over)]
            self.assert_full(self.decide(), text)

    def test_deleted_head_repository(self):
        self.c.pulls[self.x] = [self.pr(head={"repo": None})]
        self.assert_full(self.decide(), "head repository")

    def test_gate_must_be_green_from_github_actions(self):
        for runs, text in (([], "no 'Candidate gate'"), ([gate("failure")], "failure"), ([gate("skipped")], "skipped"),
                           ([gate("cancelled")], "cancelled"), ([gate(status="in_progress", conclusion=None)], "in_progress"),
                           ([gate(app="evil-app")], "no 'Candidate gate'"), ([gate(name="Other")], "no 'Candidate gate'")):
            self.c.runs[self.head] = runs
            self.assert_full(self.decide(), text)

    def test_api_failure_fails_closed(self):
        self.c.error = RuntimeError("HTTP 502")
        self.assert_full(self.decide(), "RuntimeError")

    def test_unknown_commit_fails_closed(self):
        self.assert_full(self.decide("e" * 40), "cannot prove")

    def test_malformed_sha_fails_closed(self):
        self.assert_full(pv.decide_reuse(self.r, "main", self.c, REPO), "not a full commit SHA")

    def test_second_pr_can_provide_the_proof(self):
        self.c.pulls[self.x] = [self.pr(merged_at=None, number=1), self.pr(number=2)]
        self.assertEqual(self.decide().fields["reuse"], "true")

    def test_cli_sets_outputs_and_exits_zero(self):
        out = self.r / "out.txt"
        env = dict(os.environ, GITHUB_OUTPUT=str(out))
        with contextlib.redirect_stdout(io.StringIO()) as buf:
            old = os.environ.copy()
            os.environ.update(env)
            try:
                rc = pv.main(["--root", str(self.r), "--repo", REPO, "candidate-push", "--sha", self.x], client=self.c)
            finally:
                os.environ.clear()
                os.environ.update(old)
        self.assertEqual(rc, 0)
        self.assertIn(f"reuse=true\nreuse_source={self.head}\n", out.read_text())
        self.assertIn("Candidate push provenance", buf.getvalue())


class TestScope(GitCase):
    def setUp(self):
        super().setUp()
        self.c = FakeReader()
        self.c.runs[self.tip] = [gate()]
        self.g("branch", "-f", "origin_candidate", self.tip)  # stands in for origin/candidate

    def decide(self, head):
        return pv.decide_scope(self.r, head, "origin_candidate", self.c)

    def test_documentation_only_diff_on_green_tip_is_docs_scope(self):
        head = self.pr_head({"docs/a.md": "b", "docs/new/x.md": "n", "README.md": "r2", ".agents/rules/x.md": "r"})
        d = self.decide(head)
        self.assertEqual(d.fields, {"scope": "docs", "scope_base": self.tip}, d.reason)

    def test_any_code_or_ci_path_forces_the_full_path(self):
        for path in ("app/main.dart", "rust/Cargo.lock", "scripts/ci/x.py", ".github/workflows/ci.yml", "project.toml",
                     "design/tokens.json", "docs/../app/x", "AGENTS.txt", ".github/actions/a/action.yml"):
            head = self.pr_head({"docs/a.md": "b", path: "x"})
            d = self.decide(head)
            self.assertEqual(d.fields["scope"], "full", path)
            self.assertIn("non-documentation", d.reason)

    def test_deleting_or_renaming_code_into_docs_is_not_docs(self):
        self.g("checkout", "-q", "-B", "feature", self.tip)
        self.g("mv", "app/main.dart", "docs/main.md")
        head = self.commit("move")
        self.assertEqual(self.decide(head).fields["scope"], "full")
        self.g("checkout", "-q", "-B", "feature2", self.tip)
        self.g("rm", "-q", "app/main.dart")
        self.assertEqual(self.decide(self.commit("rm")).fields["scope"], "full")

    def test_pr_behind_the_tip_is_full_because_the_diff_includes_the_tip_changes(self):
        head = self.pr_head({"docs/a.md": "b"})
        self.g("checkout", "-q", "candidate")
        self.write({"app/main.dart": "tip-change"})
        newer = self.commit("tip moves")
        self.g("branch", "-f", "origin_candidate", newer)
        self.c.runs[newer] = [gate()]
        self.assertEqual(self.decide(head).fields["scope"], "full")

    def test_tip_without_green_gate_is_full(self):
        head = self.pr_head({"docs/a.md": "b"})
        for runs in ([], [gate("failure")], [gate(status="in_progress", conclusion=None)], [gate(app="evil")]):
            self.c.runs[self.tip] = runs
            d = self.decide(head)
            self.assertEqual(d.fields["scope"], "full")
            self.assertIn("not proven green", d.reason)

    def test_api_failure_and_bad_input_fail_closed(self):
        head = self.pr_head({"docs/a.md": "b"})
        self.c.error = RuntimeError("HTTP 500")
        self.assertEqual(self.decide(head).fields["scope"], "full")
        self.c.error = None
        self.assertEqual(pv.decide_scope(self.r, "HEAD", "origin_candidate", self.c).fields["scope"], "full")
        self.assertEqual(pv.decide_scope(self.r, head, "no_such_ref", self.c).fields["scope"], "full")

    def test_docs_path_classifier(self):
        yes = ["README.md", "CHANGELOG.md", "docs/a/b.png", ".agents/x.md", ".github/PULL_REQUEST_TEMPLATE.md",
               ".github/ISSUE_TEMPLATE/bug.yml"]
        no = ["app/README.md", "rust/README.md", "scripts/x.py", "project.toml", ".github/workflows/ci.yml", "docs",
              "docs.md/../x", "README", ".agentsx/y", "design/a.md"]
        for p in yes:
            self.assertTrue(pv.is_docs_path(p), p)
        for p in no:
            self.assertFalse(pv.is_docs_path(p), p)


class TestPromotionTree(GitCase):
    def test_merge_result_identical_to_candidate_head(self):
        head = self.pr_head({"app/main.dart": "v2"})
        self.g("checkout", "-q", "--detach", head)  # a checked-out merge result with the same tree
        d = pv.decide_promotion_tree(self.r, head)
        self.assertEqual(d.fields, {"tree_identical": "true"}, d.reason)

    def test_different_tree_or_unknown_head_is_not_identical(self):
        head = self.pr_head({"app/main.dart": "v2"})
        self.g("checkout", "-q", "--detach", self.tip)
        self.assertEqual(pv.decide_promotion_tree(self.r, head).fields, {"tree_identical": "false"})
        self.assertEqual(pv.decide_promotion_tree(self.r, "d" * 40).fields, {"tree_identical": "false"})
        self.assertEqual(pv.decide_promotion_tree(self.r, "HEAD").fields, {"tree_identical": "false"})

    def test_cli_does_not_need_github_access(self):
        head = self.pr_head({"docs/a.md": "z"})
        with contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(pv.main(["--root", str(self.r), "promotion-tree", "--head", head]), 0)


if __name__ == "__main__":
    unittest.main()
