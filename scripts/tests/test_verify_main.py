import os
import subprocess
import tempfile
import unittest
from pathlib import Path

import helpers  # noqa: F401
import verify_main as vm


class TestVerifyMain(unittest.TestCase):
    def setUp(self):
        td = tempfile.TemporaryDirectory()
        self.addCleanup(td.cleanup)
        self.r = Path(td.name)
        self.env = {"GIT_AUTHOR_NAME": "t", "GIT_AUTHOR_EMAIL": "t@example.invalid", "GIT_COMMITTER_NAME": "t",
                    "GIT_COMMITTER_EMAIL": "t@example.invalid", "PATH": os.environ["PATH"], "HOME": td.name}
        self.g("init", "-q", "-b", "main")
        self.commit("a", "1")  # bootstrap root

    def g(self, *a):
        return subprocess.run(["git", "-C", str(self.r), "-c", "commit.gpgsign=false", *a], check=True,
                              capture_output=True, text=True, env=self.env).stdout.strip()

    def commit(self, name, content, msg=None):
        (self.r / name).write_text(content)
        self.g("add", name)
        self.g("commit", "-q", "-m", msg or f"feat: {name}")
        return self.g("rev-parse", "HEAD")

    def promote(self):
        main = self.g("rev-parse", "main")
        self.g("checkout", "-q", "-b", "candidate", main) if "candidate" not in self.g("branch", "--list", "candidate") else self.g("checkout", "-q", "candidate")
        cand = self.commit("f", str(os.urandom(4)))
        self.g("checkout", "-q", "main")
        self.g("merge", "--no-ff", "-q", "-m", "promote", "candidate")
        return self.g("rev-parse", "HEAD"), cand

    def test_promotion_merge_is_tree_identical(self):
        m, cand = self.promote()
        ok, reason, got = vm.verify(self.r, m)
        self.assertTrue(ok, reason)
        self.assertEqual(got, cand)

    def test_direct_commit_on_main_rejected(self):
        self.promote()
        bad = self.commit("sneaky", "x")
        ok, reason, _ = vm.verify(self.r, bad)
        self.assertFalse(ok)
        self.assertIn("parent", reason)

    def test_merge_with_extra_changes_rejected(self):
        main = self.g("rev-parse", "main")
        self.g("checkout", "-q", "-b", "candidate", main)
        self.commit("f", "1")
        self.g("checkout", "-q", "main")
        self.commit("only-on-main", "x")  # main diverges -> merge tree != candidate tree
        self.g("merge", "--no-ff", "-q", "-m", "promote", "candidate")
        ok, reason, _ = vm.verify(self.r, self.g("rev-parse", "HEAD"))
        self.assertFalse(ok)
        self.assertIn("differs", reason)

    def test_root_commit_only_when_allowed(self):
        root = self.g("rev-list", "--max-parents=0", "HEAD")
        self.assertFalse(vm.verify(self.r, root)[0])
        self.assertTrue(vm.verify(self.r, root, allow_root_sha=root)[0])
        self.assertFalse(vm.verify(self.r, root, allow_root_sha="f" * 40)[0])  # any other root SHA is refused

    def test_promoted_head_must_be_ancestor_of_candidate(self):
        m, cand = self.promote()
        self.assertTrue(vm.verify(self.r, m, candidate_ref="candidate")[0])
        # candidate rewound/force-pushed away from the promoted head
        self.g("branch", "-f", "candidate", self.g("rev-parse", f"{cand}~1"))
        ok, reason, _ = vm.verify(self.r, m, candidate_ref="candidate")
        self.assertFalse(ok)
        self.assertIn("not an ancestor", reason)

    def test_gate_check_with_client(self):
        m, cand = self.promote()

        class C:
            def __init__(s, conclusion): s.c = conclusion
            def check_runs(s, sha): return [{"name": "Candidate gate", "status": "completed", "conclusion": s.c, "completed_at": "1",
                                                      "app": {"slug": "github-actions"}}]

        self.assertTrue(vm.verify(self.r, m, client=C("success"))[0])
        self.assertFalse(vm.verify(self.r, m, client=C("failure"))[0])


if __name__ == "__main__":
    unittest.main()
