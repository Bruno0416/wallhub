import tempfile
import threading
import unittest
from pathlib import Path

import helpers as h
from helpers import FakeReleaseClient, SHA_A, SHA_B, build_assets, changelog_text, noop_sleep
import publish_release as pr

V = "0.2.0"
TAG = "v0.2.0"
APK = f"wallhub-{V}.apk"
ALL = [APK, "release-manifest.json", "SHA256SUMS"]


class PublishBase(unittest.TestCase):
    def setUp(self):
        self._td = tempfile.TemporaryDirectory()
        self.addCleanup(self._td.cleanup)
        self.dir = Path(self._td.name) / "assets"
        build_assets(self.dir, V, SHA_A, code=2)
        self.client = FakeReleaseClient()
        self.clog = changelog_text(V, "0.1.0")

    def local_blobs(self):
        return {n: (self.dir / n).read_bytes() for n in ALL}

    def run_publish(self, **kw):
        args = dict(version=V, sha=SHA_A, assets_dir=self.dir, changelog_text=self.clog, sleep=noop_sleep)
        args.update(kw)
        return pr.publish(self.client, **args)

    def assert_published_ok(self):
        rels = self.client.releases_for(TAG)
        self.assertEqual(len(rels), 1)
        self.assertFalse(rels[0]["draft"])
        self.assertEqual(sorted(a["name"] for a in rels[0]["assets"]), sorted(ALL))
        self.assertEqual(self.client.tags[TAG], SHA_A)
        for a in rels[0]["assets"]:
            self.assertEqual(self.client.blobs[a["id"]], (self.dir / a["name"]).read_bytes())
        self.assertEqual(rels[0]["body"].strip(), h.pr.changelog_mod.extract(self.clog, V).strip())


class TestHappyAndStates(PublishBase):
    def test_fresh_publish(self):
        res = self.run_publish()
        self.assertEqual(res.action, "published")
        self.assert_published_ok()

    def test_notes_equal_changelog_section(self):
        self.run_publish()
        body = self.client.releases_for(TAG)[0]["body"]
        self.assertIn("Something users can see", body)
        self.assertNotIn("## [", body)

    def test_already_published_identical_is_noop(self):
        self.run_publish()
        calls_before = len(self.client.calls)
        res = self.run_publish()
        self.assertEqual(res.action, "noop")
        mutating = [c for c in self.client.calls[calls_before:] if not c.startswith("list")]
        self.assertEqual(mutating, [])
        self.assert_published_ok()

    def test_rerun_is_idempotent(self):
        for _ in range(3):
            self.run_publish()
        self.assert_published_ok()

    def test_published_with_different_asset_fails_closed(self):
        self.client.seed_release(TAG, draft=False, tag_sha=SHA_A,
                                 assets={**self.local_blobs(), APK: b"DIFFERENT"})
        with self.assertRaises(pr.PublishError) as cm:
            self.run_publish()
        self.assertEqual(cm.exception.kind, "asset-mismatch")

    def test_published_missing_asset_fails_closed_without_upload(self):
        blobs = self.local_blobs()
        del blobs["SHA256SUMS"]
        self.client.seed_release(TAG, draft=False, tag_sha=SHA_A, assets=blobs)
        with self.assertRaises(pr.PublishError) as cm:
            self.run_publish()
        self.assertEqual(cm.exception.kind, "published-incomplete")
        self.assertFalse([c for c in self.client.calls if c.startswith("upload")])

    def test_tag_on_other_sha_fails_and_never_moves(self):
        self.client.tags[TAG] = SHA_B
        with self.assertRaises(pr.PublishError) as cm:
            self.run_publish()
        self.assertEqual(cm.exception.kind, "tag-other-sha")
        self.assertEqual(self.client.tags[TAG], SHA_B)
        self.assertEqual(self.client.releases, {})

    def test_tag_without_release_creates_draft_and_publishes(self):
        self.client.tags[TAG] = SHA_A
        self.run_publish()
        self.assert_published_ok()
        self.assertNotIn(f"create_tag:{TAG}", self.client.calls)

    def test_incomplete_draft_without_assets(self):
        self.client.seed_release(TAG, draft=True, body="old", tag_sha=SHA_A)
        self.run_publish()
        self.assert_published_ok()

    def test_draft_with_partial_assets_uploads_only_missing(self):
        self.client.seed_release(TAG, draft=True, tag_sha=SHA_A, assets={APK: (self.dir / APK).read_bytes()})
        self.run_publish()
        self.assert_published_ok()
        uploads = [c for c in self.client.calls if c.startswith("upload")]
        self.assertNotIn(f"upload:{APK}", uploads)
        self.assertEqual(len(uploads), 2)

    def test_draft_with_incomplete_starter_asset_is_replaced(self):
        self.client.seed_release(TAG, draft=True, tag_sha=SHA_A, partial=(APK,))
        self.run_publish()
        self.assert_published_ok()
        self.assertIn(f"delete_asset:{APK}", self.client.calls)

    def test_draft_asset_with_different_checksum_fails_closed(self):
        self.client.seed_release(TAG, draft=True, tag_sha=SHA_A, assets={APK: b"OTHER BUILD"})
        with self.assertRaises(pr.PublishError) as cm:
            self.run_publish()
        self.assertEqual(cm.exception.kind, "asset-mismatch")
        rel = self.client.releases_for(TAG)[0]
        self.assertTrue(rel["draft"])  # not published
        self.assertEqual(self.client.blobs[rel["assets"][0]["id"]], b"OTHER BUILD")  # not overwritten

    def test_unexpected_extra_asset_fails(self):
        self.client.seed_release(TAG, draft=True, tag_sha=SHA_A, assets={"evil.apk": b"x"})
        with self.assertRaises(pr.PublishError) as cm:
            self.run_publish()
        self.assertEqual(cm.exception.kind, "unexpected-asset")


class TestFailureRecovery(PublishBase):
    def test_network_failure_during_upload_then_retry_succeeds(self):
        self.client.fail_next("upload_asset", pr.TransientError("connection reset"), partial=True, name=APK)
        res = self.run_publish()
        self.assertEqual(res.action, "published")
        self.assert_published_ok()
        self.assertTrue(any("retrying" in line for line in res.log))

    def test_upload_failure_without_retries_then_rerun_succeeds(self):
        self.client.fail_next("upload_asset", pr.TransientError("timeout"), partial=True, name=APK)
        with self.assertRaises(pr.PublishError) as cm:
            self.run_publish(retries=0)
        self.assertEqual(cm.exception.kind, "upload-failed")
        self.assertTrue(self.client.releases_for(TAG)[0]["draft"])  # never published half-way
        self.run_publish()
        self.assert_published_ok()

    def test_failure_after_tag_creation(self):
        self.client.fail_next("create_draft", pr.TransientError("502"))
        with self.assertRaises(pr.TransientError):
            self.run_publish()
        self.assertEqual(self.client.tags[TAG], SHA_A)
        self.assertEqual(self.client.releases_for(TAG), [])
        self.run_publish()
        self.assert_published_ok()

    def test_failure_after_apk_upload(self):
        self.client.fail_next("upload_asset", ValueError("disk full"), name="release-manifest.json")
        with self.assertRaises(ValueError):
            self.run_publish()
        rel = self.client.releases_for(TAG)[0]
        self.assertTrue(rel["draft"])
        self.assertEqual([a["name"] for a in rel["assets"]], [APK])
        self.run_publish()
        self.assert_published_ok()

    def test_failure_when_publishing_leaves_verified_draft_then_rerun(self):
        self.client.fail_next("update_release", pr.TransientError("500"), name=None)
        # first update_release is the body sync? body equal on fresh draft -> failure hits publish call
        with self.assertRaises(pr.TransientError):
            self.run_publish()
        self.assertTrue(self.client.releases_for(TAG)[0]["draft"])
        self.run_publish()
        self.assert_published_ok()

    def test_corrupted_download_blocks_publication(self):
        self.client.served_override[APK] = b"CORRUPTED IN TRANSIT"
        with self.assertRaises(pr.PublishError) as cm:
            self.run_publish()
        self.assertEqual(cm.exception.kind, "asset-mismatch")
        self.assertTrue(self.client.releases_for(TAG)[0]["draft"])


class TestGuards(PublishBase):
    def test_lower_version_than_published_fails(self):
        self.client.seed_release("v0.3.0", draft=False, tag_sha=SHA_B, assets={"x": b"1"})
        with self.assertRaises(pr.PublishError) as cm:
            self.run_publish()
        self.assertEqual(cm.exception.kind, "lower-version")
        self.assertEqual(self.client.releases_for(TAG), [])
        self.assertNotIn(TAG, self.client.tags)

    def test_stale_run_finishing_after_newer_release(self):
        # newer version 0.3.0 published first by a newer run; stale 0.2.0 run must not publish
        newer = Path(self._td.name) / "newer"
        build_assets(newer, "0.3.0", SHA_B, code=3)
        clog = changelog_text("0.3.0", V, "0.1.0")
        pr.publish(self.client, version="0.3.0", sha=SHA_B, assets_dir=newer, changelog_text=clog, sleep=noop_sleep)
        with self.assertRaises(pr.PublishError) as cm:
            self.run_publish(changelog_text=clog)
        self.assertEqual(cm.exception.kind, "lower-version")

    def test_missing_changelog_section_fails_before_any_mutation(self):
        with self.assertRaises(pr.PublishError) as cm:
            self.run_publish(changelog_text=changelog_text("0.1.0"))
        self.assertEqual(cm.exception.kind, "changelog")
        self.assertEqual(self.client.calls.count("create_draft"), 0)
        self.assertEqual(self.client.tags, {})

    def test_empty_changelog_section_fails(self):
        with self.assertRaises(pr.PublishError) as cm:
            self.run_publish(changelog_text=changelog_text(V, "0.1.0", empty=(V,)))
        self.assertEqual(cm.exception.kind, "changelog")

    def test_duplicate_changelog_section_fails(self):
        dup = changelog_text(V, V, "0.1.0")
        with self.assertRaises(pr.PublishError) as cm:
            self.run_publish(changelog_text=dup)
        self.assertEqual(cm.exception.kind, "changelog")

    def test_manifest_commit_mismatch_fails(self):
        with self.assertRaises(pr.PublishError) as cm:
            self.run_publish(sha=SHA_B)
        self.assertEqual(cm.exception.kind, "local-assets")

    def test_tampered_local_asset_fails(self):
        (self.dir / APK).write_bytes(b"tampered after manifest")
        with self.assertRaises(pr.PublishError) as cm:
            self.run_publish()
        self.assertEqual(cm.exception.kind, "local-assets")


class TestConcurrency(PublishBase):
    def test_two_simultaneous_runs_converge_to_one_release(self):
        errors, results = [], []
        barrier = threading.Barrier(2)
        real_list = self.client.list_releases

        def synced_list():  # force both runs to observe the same initial state
            out = real_list()
            if not getattr(threading.current_thread(), "synced", False):
                threading.current_thread().synced = True
                try:
                    barrier.wait(timeout=5)
                except threading.BrokenBarrierError:
                    pass
            return out

        self.client.list_releases = synced_list

        def worker():
            try:
                results.append(self.run_publish())
            except Exception as exc:  # noqa: BLE001
                errors.append(exc)

        threads = [threading.Thread(target=worker) for _ in range(2)]
        for t in threads:
            t.start()
        for t in threads:
            t.join(timeout=30)
        self.assertEqual(errors, [])
        self.assertEqual(len(results), 2)
        self.assert_published_ok()
        self.assertEqual(sorted(r.action for r in results).count("published") >= 1, True)

    def test_duplicate_draft_race_keeps_lowest_id(self):
        # a competing run creates its draft between our lookup and our create
        real_create = self.client.create_draft

        def racing_create(tag, body, prerelease):
            self.client.seed_release(tag, draft=True, body=body)
            return real_create(tag, body, prerelease)

        self.client.create_draft = racing_create
        self.run_publish()
        self.assert_published_ok()


class TestDecide(PublishBase):
    PROJECT = '[project]\nname = "wallhub"\n[android]\nversion_name = "0.2.0"\nversion_code = "2"\n'

    @staticmethod
    def proj(name, code):
        return f'[android]\nversion_name = "{name}"\nversion_code = "{code}"\n'

    def decide(self, client=None, mode="app", project=None, clog=None):
        return pr.decide(client or self.client, mode=mode, project_text=project or self.PROJECT,
                         changelog_text=clog or self.clog)

    def test_bootstrap_mode_never_releases(self):
        d = self.decide(mode="bootstrap", project="")
        self.assertFalse(d.release)

    def test_first_release(self):
        d = self.decide()
        self.assertTrue(d.release)
        self.assertEqual((d.version, d.tag, d.version_code), (V, TAG, 2))

    def test_docs_only_change_same_version_no_release(self):
        self.run_publish()
        d = self.decide()
        self.assertFalse(d.release)
        self.assertIn("already published", d.reason)

    def test_version_lower_than_latest_fails(self):
        self.run_publish()
        with self.assertRaises(pr.PublishError) as cm:
            self.decide(project=self.proj("0.1.0", 1))
        self.assertEqual(cm.exception.kind, "lower-version")

    def test_new_version_missing_changelog_fails(self):
        self.run_publish()
        with self.assertRaises(pr.PublishError) as cm:
            self.decide(project=self.proj("0.3.0", 3), clog=self.clog)
        self.assertEqual(cm.exception.kind, "changelog")

    def test_version_code_must_increase(self):
        self.run_publish()
        clog = changelog_text("0.3.0", V, "0.1.0")
        with self.assertRaises(pr.PublishError) as cm:
            self.decide(project=self.proj("0.3.0", 2), clog=clog)
        self.assertEqual(cm.exception.kind, "version-code")
        self.assertTrue(self.decide(project=self.proj("0.3.0", 3), clog=clog).release)

    def test_draft_only_still_requires_release(self):
        self.client.seed_release(TAG, draft=True, tag_sha=SHA_A)
        self.assertTrue(self.decide().release)

    def test_invalid_project_version(self):
        with self.assertRaises(pr.PublishError):
            self.decide(project='[android]\nversion_name = "0.2.0"\n')


class TestAdoptDraft(PublishBase):
    """Recovery without rebuilding: a complete, consistent draft is published as is."""

    def seed_complete_draft(self, sha=SHA_A, **over):
        # the draft comes from an EARLIER (non bit-identical) build of the same commit
        other = Path(self._td.name) / "other"
        build_assets(other, V, sha, code=2, apk_bytes=b"EARLIER-BUILD")
        blobs = {n: (other / n).read_bytes() for n in ALL}
        blobs.update(over)
        self.client.seed_release(TAG, draft=True, tag_sha=SHA_A, assets=blobs)
        return blobs

    def adopt(self, verifier=None, sha=SHA_A):
        dest = Path(self._td.name) / "adopted"
        pr.adopt_verified_draft(self.client, version=V, sha=sha, dest=dest, verifier=verifier)
        return dest

    def test_adopt_publishes_the_drafts_bytes_not_the_rebuild(self):
        blobs = self.seed_complete_draft()
        dest = self.adopt(verifier=lambda d, m: [])
        res = pr.publish(self.client, version=V, sha=SHA_A, assets_dir=dest, changelog_text=self.clog, sleep=noop_sleep)
        self.assertEqual(res.action, "published")
        rel = self.client.releases_for(TAG)[0]
        self.assertFalse(rel["draft"])
        for a in rel["assets"]:
            self.assertEqual(self.client.blobs[a["id"]], blobs[a["name"]])
        self.assertEqual([c for c in self.client.calls if c.startswith(("upload", "delete_asset"))], [])

    def test_fetch_draft_reports_adoptable(self):
        self.seed_complete_draft()
        pr.fetch_draft(self.client, version=V, sha=SHA_A, dest=Path(self._td.name) / "d")

    def test_draft_for_other_commit_is_not_adoptable(self):
        self.seed_complete_draft(sha=SHA_B)
        with self.assertRaises(pr.PublishError) as cm:
            self.adopt()
        self.assertEqual(cm.exception.kind, "not-adoptable")
        self.assertIn("commit", str(cm.exception))

    def test_draft_with_inconsistent_sums_is_not_adoptable(self):
        bad = ("0" * 64 + "  " + APK + "\n").encode()
        self.seed_complete_draft(SHA256SUMS=bad)
        with self.assertRaises(pr.PublishError) as cm:
            self.adopt()
        self.assertEqual(cm.exception.kind, "not-adoptable")

    def test_partial_draft_without_sums_is_not_adoptable(self):
        blobs = self.seed_complete_draft()
        for rel in self.client.releases.values():
            rel["assets"] = [a for a in rel["assets"] if a["name"] != "SHA256SUMS"]
        with self.assertRaises(pr.PublishError) as cm:
            self.adopt()
        self.assertEqual(cm.exception.kind, "not-adoptable")
        self.assertIn("SHA256SUMS", str(cm.exception))
        self.assertTrue(blobs)

    def test_incomplete_starter_asset_is_not_adoptable(self):
        self.client.seed_release(TAG, draft=True, tag_sha=SHA_A, assets={APK: b"x"}, partial=("release-manifest.json", "SHA256SUMS"))
        with self.assertRaises(pr.PublishError) as cm:
            self.adopt()
        self.assertEqual(cm.exception.kind, "not-adoptable")

    def test_published_release_is_not_adoptable(self):
        self.client.seed_release(TAG, draft=False, tag_sha=SHA_A, assets=self.local_blobs())
        with self.assertRaises(pr.PublishError) as cm:
            self.adopt()
        self.assertEqual(cm.exception.kind, "not-adoptable")

    def test_tag_on_other_sha_is_not_adoptable(self):
        self.seed_complete_draft()
        self.client.tags[TAG] = SHA_B
        with self.assertRaises(pr.PublishError) as cm:
            self.adopt()
        self.assertEqual(cm.exception.kind, "not-adoptable")

    def test_verifier_failure_blocks_adoption(self):
        self.seed_complete_draft()
        with self.assertRaises(pr.PublishError) as cm:
            self.adopt(verifier=lambda d, m: ["signer mismatch"])
        self.assertEqual(cm.exception.kind, "adopt-verify")
        self.assertTrue(self.client.releases_for(TAG)[0]["draft"])

    def test_foreign_asset_in_draft_is_not_adoptable(self):
        self.seed_complete_draft(**{"evil.apk": b"x"})
        with self.assertRaises(pr.PublishError) as cm:
            self.adopt()
        self.assertEqual(cm.exception.kind, "not-adoptable")

    def test_partial_draft_with_different_apk_fails_closed_with_owner_message(self):
        self.client.seed_release(TAG, draft=True, tag_sha=SHA_A, assets={APK: b"EARLIER-BUILD"})
        with self.assertRaises(pr.PublishError) as cm:
            self.run_publish()
        self.assertEqual(cm.exception.kind, "asset-mismatch")
        self.assertIn("owner decides", str(cm.exception))
        self.assertTrue(self.client.releases_for(TAG)[0]["draft"])

    def test_draft_without_apk_uploads_the_rebuilt_set(self):
        self.client.seed_release(TAG, draft=True, tag_sha=SHA_A)
        self.run_publish()
        self.assert_published_ok()


if __name__ == "__main__":
    unittest.main()
