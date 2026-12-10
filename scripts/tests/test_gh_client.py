"""Gh/GhReleaseClient/PromotionClient behaviour against a scripted fake `gh` runner (no network)."""
import json
import subprocess
import unittest

import helpers  # noqa: F401
import promotion
import publish_release as pr
from lib.gh import Gh, GhError


class Script:
    def __init__(self, replies):
        self.replies = list(replies)
        self.calls = []

    def __call__(self, args, stdin=None):
        self.calls.append((list(args), stdin))
        rc, out, err = self.replies.pop(0)
        return subprocess.CompletedProcess(args, rc, out, err)


def gh_with(*replies):
    s = Script(replies)
    return Gh("o/r", s), s


class TestGh(unittest.TestCase):
    def test_get_parses_json_and_expands_repo(self):
        gh, s = gh_with((0, '{"a": 1}', ""))
        self.assertEqual(gh.api("GET", "repos/{repo}/x"), {"a": 1})
        self.assertEqual(s.calls[0][0], ["api", "--method", "GET", "repos/o/r/x"])

    def test_body_sent_on_stdin(self):
        gh, s = gh_with((0, "{}", ""))
        gh.api("POST", "repos/{repo}/y", {"k": "v"})
        self.assertEqual(json.loads(s.calls[0][1]), {"k": "v"})
        self.assertIn("--input", s.calls[0][0])

    def test_paginate_flattens_slurped_pages(self):
        gh, _ = gh_with((0, json.dumps([[{"id": 1}], [{"id": 2}]]), ""))
        self.assertEqual(gh.api("GET", "x", paginate=True), [{"id": 1}, {"id": 2}])

    def test_error_classification(self):
        gh, _ = gh_with((1, "", "gh: Not Found (HTTP 404)"), (1, "", "gh: Bad Gateway (HTTP 502)"), (1, "", "dial tcp: timeout"))
        with self.assertRaises(GhError) as a:
            gh.api("GET", "x")
        self.assertEqual((a.exception.status, a.exception.transient), (404, False))
        with self.assertRaises(GhError) as b:
            gh.api("GET", "x")
        self.assertTrue(b.exception.transient)
        with self.assertRaises(GhError) as c:
            gh.api("GET", "x")
        self.assertTrue(c.exception.transient)


class TestReleaseClient(unittest.TestCase):
    def test_tag_commit_dereferences_annotated_tags(self):
        gh, s = gh_with((0, json.dumps({"object": {"type": "tag", "sha": "t1"}}), ""),
                        (0, json.dumps({"object": {"type": "commit", "sha": "c" * 40}}), ""))
        self.assertEqual(pr.GhReleaseClient("o/r", gh).get_tag_commit("v1.0.0"), "c" * 40)

    def test_missing_tag_is_none(self):
        gh, _ = gh_with((1, "", "gh: Not Found (HTTP 404)"))
        self.assertIsNone(pr.GhReleaseClient("o/r", gh).get_tag_commit("v1.0.0"))

    def test_create_tag_conflict_maps_to_already_exists(self):
        gh, _ = gh_with((1, "", "gh: Reference already exists (HTTP 422)"))
        with self.assertRaises(pr.AlreadyExists):
            pr.GhReleaseClient("o/r", gh).create_tag("v1.0.0", "a" * 40)

    def test_transient_errors_are_retryable_type(self):
        gh, _ = gh_with((1, "", "gh: Bad Gateway (HTTP 502)"))
        with self.assertRaises(pr.TransientError):
            pr.GhReleaseClient("o/r", gh).list_releases()

    def test_upload_failure_is_transient_and_conflict_is_exists(self):
        gh, _ = gh_with((1, "", "connection reset by peer"), (1, "", '{"code":"already_exists"}'))
        c = pr.GhReleaseClient("o/r", gh)
        with self.assertRaises(pr.TransientError):
            c.upload_asset(1, __file__, "a")
        with self.assertRaises(pr.AlreadyExists):
            c.upload_asset(1, __file__, "a")

    def test_draft_is_created_as_draft(self):
        gh, s = gh_with((0, "{}", ""))
        pr.GhReleaseClient("o/r", gh).create_draft("v1.0.0", "notes", False)
        self.assertTrue(json.loads(s.calls[0][1])["draft"])


class TestPromotionClient(unittest.TestCase):
    def test_check_runs_flatten(self):
        pages = [{"total_count": 2, "check_runs": [{"name": "a"}]}, {"total_count": 2, "check_runs": [{"name": "b"}]}]
        gh, _ = gh_with((0, json.dumps(pages), ""))
        self.assertEqual([r["name"] for r in promotion.PromotionClient("o/r", gh).check_runs("s")], ["a", "b"])

    def test_auto_merge_uses_merge_method_and_expected_head(self):
        gh, s = gh_with((0, json.dumps({"data": {"enablePullRequestAutoMerge": {}}}), ""))
        promotion.PromotionClient("o/r", gh).enable_auto_merge("PR_1", "a" * 40)
        args = " ".join(s.calls[0][0])
        self.assertIn("mergeMethod:MERGE", args)
        self.assertIn("expectedHeadOid", args)
        self.assertIn("sha=" + "a" * 40, args)

    def test_open_pr_query_scoped_to_same_owner(self):
        gh, s = gh_with((0, "[]", ""))
        promotion.PromotionClient("o/r", gh).open_prs("main", "candidate")
        self.assertIn("head=o:candidate", s.calls[0][0][3])


if __name__ == "__main__":
    unittest.main()
