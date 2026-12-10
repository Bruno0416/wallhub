import unittest

import helpers  # noqa: F401
import promotion as p

REPO = "Bruno0416/wallhub"
TIP = "c" * 40


def pr_obj(**over):
    pr = {"number": 7, "node_id": "PR_x", "head": {"ref": "candidate", "sha": TIP, "repo": {"full_name": REPO}},
          "base": {"ref": "main", "repo": {"full_name": REPO}}}
    for k, v in over.items():
        pr[k].update(v) if isinstance(v, dict) else pr.__setitem__(k, v)
    return pr


def gate(conclusion="success", status="completed", name="Candidate gate", at="2026-12-10T10:00:00Z"):
    return {"name": name, "status": status, "conclusion": conclusion, "completed_at": at, "started_at": at}


def ev(pr=None, runs=None, tip=TIP, ahead=3):
    return p.evaluate(pr or pr_obj(), repo=REPO, candidate_tip=tip, check_runs=[gate()] if runs is None else runs, ahead_by=ahead)


class TestPolicy(unittest.TestCase):
    def test_all_good(self):
        v = ev()
        self.assertTrue(v.ok, v.problems)
        self.assertEqual(len(v.checks), 6)

    def test_fork_head_repo(self):
        v = ev(pr_obj(head={"repo": {"full_name": "evil/wallhub"}}))
        self.assertFalse(v.ok)
        self.assertTrue(any("same repository" in x for x in v.problems))

    def test_deleted_head_repo(self):
        pr = pr_obj()
        pr["head"]["repo"] = None
        self.assertFalse(ev(pr).ok)

    def test_wrong_base(self):
        self.assertFalse(ev(pr_obj(base={"ref": "candidate"})).ok)

    def test_wrong_head_branch(self):
        v = ev(pr_obj(head={"ref": "feat/x"}))
        self.assertTrue(any("head is candidate" in x for x in v.problems))

    def test_stale_head_sha(self):
        v = ev(tip="d" * 40)
        self.assertTrue(any("current candidate tip" in x for x in v.problems))

    def test_missing_gate(self):
        v = ev(runs=[gate(name="build")])
        self.assertTrue(any("no 'Candidate gate'" in x for x in v.problems))

    def test_gate_failed_skipped_cancelled_neutral(self):
        for c in ("failure", "skipped", "cancelled", "neutral", "timed_out", None):
            self.assertFalse(ev(runs=[gate(conclusion=c)]).ok, c)

    def test_gate_in_progress(self):
        self.assertFalse(ev(runs=[gate(status="in_progress", conclusion=None)]).ok)

    def test_latest_gate_run_wins(self):
        runs = [gate("success", at="2026-12-10T10:00:00Z"), gate("failure", at="2026-12-10T11:00:00Z")]
        self.assertFalse(ev(runs=runs).ok)
        runs = [gate("failure", at="2026-12-10T10:00:00Z"), gate("success", at="2026-12-10T11:00:00Z")]
        self.assertTrue(ev(runs=runs).ok)

    def test_nothing_to_promote(self):
        v = ev(ahead=0)
        self.assertTrue(any("ahead" in x for x in v.problems))

    def test_skipped_dependency_jobs_do_not_satisfy_other_check_names(self):
        self.assertFalse(ev(runs=[gate(name="Promotion gate"), gate(name="CI / flutter", conclusion="skipped")]).ok)


class FakePromoClient:
    repo = REPO

    def __init__(self, tip=TIP, ahead=2, runs=None, prs=None):
        self.tip, self.ahead = tip, ahead
        self.runs = [gate()] if runs is None else runs
        self.prs = prs or []
        self.created, self.updated, self.merged = [], [], []
        self.pr = pr_obj()

    def branch_tip(self, b): return self.tip
    def ahead_by(self, base, head): return self.ahead
    def check_runs(self, sha): return self.runs
    def open_prs(self, base, head): return self.prs
    def get_pr(self, n): return self.pr

    def create_pr(self, base, head, title, body):
        self.created.append((base, head))
        return {"number": 9, "node_id": "PR_new"}

    def update_pr(self, n, title, body):
        self.updated.append(n)

    def enable_auto_merge(self, node_id, sha):
        self.merged.append((node_id, sha))


class TestEnsurePr(unittest.TestCase):
    def test_creates_when_none(self):
        c = FakePromoClient()
        r = p.ensure_pr(c, TIP)
        self.assertEqual((r["action"], r["number"]), ("created", 9))
        self.assertEqual(c.created, [("main", "candidate")])

    def test_reuses_single_existing_pr(self):
        c = FakePromoClient(prs=[{"number": 5, "node_id": "PR_old"}])
        r = p.ensure_pr(c, TIP)
        self.assertEqual((r["action"], r["number"]), ("reused", 5))
        self.assertEqual((c.created, c.updated), ([], [5]))

    def test_two_open_prs_is_an_error(self):
        c = FakePromoClient(prs=[{"number": 5, "node_id": "a"}, {"number": 6, "node_id": "b"}])
        with self.assertRaises(RuntimeError):
            p.ensure_pr(c, TIP)

    def test_no_loop_when_not_ahead(self):
        c = FakePromoClient(ahead=0)
        self.assertEqual(p.ensure_pr(c, TIP)["action"], "skip-up-to-date")
        self.assertEqual(c.created, [])

    def test_stale_run_does_not_promote(self):
        c = FakePromoClient(tip="d" * 40)
        self.assertEqual(p.ensure_pr(c, TIP)["action"], "skip-stale")
        self.assertEqual(c.created, [])

    def test_gate_not_green_blocks(self):
        c = FakePromoClient(runs=[gate("failure")])
        self.assertEqual(p.ensure_pr(c, TIP)["action"], "blocked-gate")
        self.assertEqual(c.created, [])


class TestVerifyWaiting(unittest.TestCase):
    def test_waits_for_pending_gate_then_passes(self):
        c = FakePromoClient(runs=[])
        sleeps = []

        def fake_sleep(s):
            sleeps.append(s)
            if len(sleeps) == 2:
                c.runs = [gate()]

        v = p.verify(c, 7, wait=3600, interval=1, sleep=fake_sleep)
        self.assertTrue(v.ok)
        self.assertEqual(len(sleeps), 2)

    def test_does_not_wait_on_terminal_failure(self):
        c = FakePromoClient(runs=[gate("failure")])
        v = p.verify(c, 7, wait=3600, interval=1, sleep=lambda s: self.fail("must not wait"))
        self.assertFalse(v.ok)

    def test_does_not_wait_when_other_rules_fail(self):
        c = FakePromoClient(runs=[], tip="d" * 40)
        v = p.verify(c, 7, wait=3600, interval=1, sleep=lambda s: self.fail("must not wait"))
        self.assertFalse(v.ok)

    def test_times_out(self):
        c = FakePromoClient(runs=[])
        v = p.verify(c, 7, wait=0, interval=1, sleep=lambda s: None)
        self.assertFalse(v.ok)


if __name__ == "__main__":
    unittest.main()
