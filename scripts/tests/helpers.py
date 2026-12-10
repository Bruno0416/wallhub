"""Shared test helpers: import paths, fake GitHub backends, fixture builders."""
from __future__ import annotations

import copy
import sys
import threading
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parents[1]
for sub in ("", "lib", "ci", "release", "validation"):
    p = str(SCRIPTS / sub) if sub else str(SCRIPTS)
    if p not in sys.path:
        sys.path.insert(0, p)

import manifest as manifest_mod  # noqa: E402
import publish_release as pr  # noqa: E402

SHA_A = "a" * 40
SHA_B = "b" * 40
CERT = "ab" * 32


def changelog_text(*versions: str, empty: tuple = ()) -> str:
    parts = ["# Changelog\n\n## [Unreleased]\n\nNo unreleased changes.\n"]
    for v in versions:
        body = "" if v in empty else "### Added\n\n- Something users can see\n"
        parts.append(f"## [{v}] - 2026-01-02\n\n{body}")
    return "\n".join(parts)


def build_assets(directory: Path, version: str, sha: str, code: int = 1, apk_bytes: bytes = b"APK-DATA") -> Path:
    directory.mkdir(parents=True, exist_ok=True)
    (directory / f"wallhub-{version}.apk").write_bytes(apk_bytes)
    manifest_mod.generate(directory, version=version, version_code=code, commit=sha,
                          application_id="io.github.bruno0416.wallhub",
                          artifacts=[f"wallhub-{version}.apk"], abis=["arm64-v8a"], cert_sha256=CERT,
                          toolchain={"flutter": "3.50.2"}, run_url="https://example.invalid/run/1")
    return directory


class FakeReleaseClient:
    """In-memory GitHub releases/tags with failure injection. Thread-safe per operation."""

    def __init__(self):
        self.lock = threading.RLock()
        self.tags: dict = {}
        self.releases: dict = {}
        self.blobs: dict = {}
        self._rid = 100
        self._aid = 1000
        self.fail: dict = {}      # op -> list of (exception, partial, name)
        self.served_override: dict = {}  # asset name -> bytes served on download (corruption)
        self.calls: list = []

    # -- helpers for tests ---------------------------------------------------------------
    def fail_next(self, op: str, exc: Exception, partial: bool = False, name: str | None = None) -> None:
        self.fail.setdefault(op, []).append((exc, partial, name))

    def _maybe_fail(self, op: str, name: str | None = None):
        for i, (exc, partial, match) in enumerate(self.fail.get(op, [])):
            if match is None or match == name:
                self.fail[op].pop(i)
                return exc, partial
        return None, False

    def seed_release(self, tag: str, *, draft: bool, body: str = "", assets: dict | None = None,
                     tag_sha: str | None = None, partial: tuple = ()) -> int:
        with self.lock:
            if tag_sha:
                self.tags[tag] = tag_sha
            self._rid += 1
            rel = {"id": self._rid, "tag_name": tag, "draft": draft, "prerelease": False, "body": body, "assets": []}
            self.releases[rel["id"]] = rel
            for n, data in (assets or {}).items():
                self._add_asset(rel, n, data, "uploaded")
            for n in partial:
                self._add_asset(rel, n, b"", "starter")
            return rel["id"]

    def _add_asset(self, rel: dict, name: str, data: bytes, state: str) -> dict:
        self._aid += 1
        a = {"id": self._aid, "name": name, "size": len(data), "state": state}
        rel["assets"].append(a)
        self.blobs[a["id"]] = data
        return a

    # -- client surface ------------------------------------------------------------------
    def list_releases(self) -> list:
        with self.lock:
            self.calls.append("list_releases")
            return copy.deepcopy(sorted(self.releases.values(), key=lambda r: r["id"]))

    def get_tag_commit(self, tag: str):
        with self.lock:
            return self.tags.get(tag)

    def create_tag(self, tag: str, sha: str) -> None:
        with self.lock:
            exc, _ = self._maybe_fail("create_tag")
            if exc:
                raise exc
            if tag in self.tags:
                raise pr.AlreadyExists(tag)
            self.tags[tag] = sha
            self.calls.append(f"create_tag:{tag}")

    def create_draft(self, tag: str, body: str, prerelease: bool) -> dict:
        with self.lock:
            exc, _ = self._maybe_fail("create_draft")
            if exc:
                raise exc
            self._rid += 1
            rel = {"id": self._rid, "tag_name": tag, "draft": True, "prerelease": prerelease, "body": body, "assets": []}
            self.releases[rel["id"]] = rel
            self.calls.append("create_draft")
            return copy.deepcopy(rel)

    def delete_release(self, release_id: int) -> None:
        with self.lock:
            assert self.releases[release_id]["draft"], "tests: never delete a published release"
            del self.releases[release_id]
            self.calls.append("delete_release")

    def update_release(self, release_id: int, **fields) -> dict:
        with self.lock:
            exc, _ = self._maybe_fail("update_release")
            if exc:
                raise exc
            rel = self.releases[release_id]
            for k, v in fields.items():
                if k == "make_latest":
                    continue
                rel[k] = v
            self.calls.append(f"update_release:{sorted(fields)}")
            return copy.deepcopy(rel)

    def upload_asset(self, release_id: int, path: Path, name: str) -> None:
        with self.lock:
            rel = self.releases[release_id]
            if any(a["name"] == name for a in rel["assets"]):
                raise pr.AlreadyExists(name)
            exc, partial = self._maybe_fail("upload_asset", name)
            if exc:
                if partial:
                    self._add_asset(rel, name, b"", "starter")
                raise exc
            self._add_asset(rel, name, Path(path).read_bytes(), "uploaded")
            self.calls.append(f"upload:{name}")

    def delete_asset(self, asset_id: int) -> None:
        with self.lock:
            for rel in self.releases.values():
                for a in list(rel["assets"]):
                    if a["id"] == asset_id:
                        assert rel["draft"], "tests: never delete assets of a published release"
                        rel["assets"].remove(a)
                        self.calls.append(f"delete_asset:{a['name']}")
                        return

    def download_asset(self, asset: dict, dest: Path) -> None:
        with self.lock:
            exc, _ = self._maybe_fail("download_asset", asset["name"])
            if exc:
                raise exc
            data = self.served_override.get(asset["name"], self.blobs[asset["id"]])
            Path(dest).write_bytes(data)

    def get_manifest_code(self, release: dict):
        import json
        for a in release["assets"]:
            if a["name"] == manifest_mod.MANIFEST_NAME and a["state"] == "uploaded":
                return int(json.loads(self.blobs[a["id"]])["versionCode"])
        return None

    # -- inspection ----------------------------------------------------------------------
    def releases_for(self, tag: str) -> list:
        return [r for r in self.releases.values() if r["tag_name"] == tag]


def noop_sleep(_seconds: float) -> None:
    return None
