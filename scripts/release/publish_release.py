#!/usr/bin/env python3
"""Idempotent, fail-closed GitHub Release publication.

State machine (see docs/release/release-process.md and release-recovery.md):

  published, assets identical ........ no-op success
  published, anything differs ........ FAIL (published releases are immutable)
  tag exists on another SHA .......... FAIL (tags are never moved)
  tag without release ................ create draft (tag untouched)
  draft (complete or partial) ........ reuse; upload ONLY missing assets; verify every checksum
  complete consistent draft for SHA .. ADOPT: publish the draft's own (re-verified) bytes, no rebuild
  asset with different checksum ...... FAIL closed (never overwritten, never deleted when complete);
                                       on a draft the message tells the owner to decide (APK builds are
                                       not reproducible)
  incomplete (non-uploaded) asset .... deleted and re-uploaded (it never held valid data)
  lower version than latest published  FAIL (stale run)
  CHANGELOG section missing/invalid .. FAIL
  publish only after every asset was re-downloaded and its SHA-256 matched the local file.

All GitHub access goes through a client object so tests can substitute a fake.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import sys
import tempfile
import time
import urllib.request
from dataclasses import dataclass, field
from pathlib import Path
from typing import Callable, Optional

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.common import annotate, die, set_output, sha256_file, write_summary  # noqa: E402
from lib.gh import Gh, GhError  # noqa: E402
import changelog as changelog_mod  # noqa: E402
import manifest as manifest_mod  # noqa: E402
import version as ver  # noqa: E402


class PublishError(Exception):
    """Fail-closed condition. `kind` is a stable machine-readable reason."""

    def __init__(self, kind: str, message: str):
        super().__init__(f"{kind}: {message}")
        self.kind = kind


class TransientError(Exception):
    """Network/5xx style failure; safe to retry."""


class AlreadyExists(Exception):
    """Tag or asset already exists (lost a race)."""


# ---------------------------------------------------------------------------------------------
# client
# ---------------------------------------------------------------------------------------------

class GhReleaseClient:
    """Real client over the gh CLI / REST API. Not exercised live by the unit tests (the tests use a
    fake with the same surface); validate with a throwaway prerelease tag before the first release."""

    def __init__(self, repo: str, gh: Optional[Gh] = None, token: Optional[str] = None):
        self.repo = repo
        self.gh = gh or Gh(repo)
        self.token = token or os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN", "")

    def _wrap(self, fn, *a, **kw):
        try:
            return fn(*a, **kw)
        except GhError as exc:
            if exc.transient:
                raise TransientError(str(exc)) from exc
            raise

    def list_releases(self) -> list:
        return self._wrap(self.gh.api, "GET", "repos/{repo}/releases?per_page=100", paginate=True) or []

    def get_tag_commit(self, tag: str) -> Optional[str]:
        try:
            ref = self._wrap(self.gh.api, "GET", f"repos/{{repo}}/git/ref/tags/{tag}")
        except GhError as exc:
            if exc.status == 404:
                return None
            raise
        obj = ref["object"]
        while obj["type"] == "tag":  # annotated tag: dereference
            obj = self._wrap(self.gh.api, "GET", f"repos/{{repo}}/git/tags/{obj['sha']}")["object"]
        return obj["sha"]

    def create_tag(self, tag: str, sha: str) -> None:
        try:
            self._wrap(self.gh.api, "POST", "repos/{repo}/git/refs", {"ref": f"refs/tags/{tag}", "sha": sha})
        except GhError as exc:
            if exc.status == 422 and "already exists" in str(exc).lower():
                raise AlreadyExists(tag) from exc
            raise

    def create_draft(self, tag: str, body: str, prerelease: bool) -> dict:
        return self._wrap(self.gh.api, "POST", "repos/{repo}/releases",
                          {"tag_name": tag, "name": tag, "body": body, "draft": True, "prerelease": prerelease})

    def delete_release(self, release_id: int) -> None:
        self._wrap(self.gh.api, "DELETE", f"repos/{{repo}}/releases/{release_id}")

    def update_release(self, release_id: int, **fields) -> dict:
        return self._wrap(self.gh.api, "PATCH", f"repos/{{repo}}/releases/{release_id}", fields)

    def upload_asset(self, release_id: int, path: Path, name: str) -> None:
        url = f"https://uploads.github.com/repos/{self.repo}/releases/{release_id}/assets?name={name}"
        res = self.gh.raw(["api", "--method", "POST", url, "-H", "Content-Type: application/octet-stream",
                           "--input", str(path)])
        if res.returncode != 0:
            err = (res.stderr or res.stdout or "").strip()
            if "already_exists" in err or "already exists" in err.lower():
                raise AlreadyExists(name)
            raise TransientError(f"upload of {name} failed: {err[:300]}")

    def delete_asset(self, asset_id: int) -> None:
        self._wrap(self.gh.api, "DELETE", f"repos/{{repo}}/releases/assets/{asset_id}")

    def download_asset(self, asset: dict, dest: Path) -> None:
        class _StripAuth(urllib.request.HTTPRedirectHandler):
            def redirect_request(self, req, fp, code, msg, headers, newurl):
                new = super().redirect_request(req, fp, code, msg, headers, newurl)
                if new is not None:
                    new.headers.pop("Authorization", None)
                    new.unredirected_hdrs.pop("Authorization", None)
                return new

        req = urllib.request.Request(
            f"https://api.github.com/repos/{self.repo}/releases/assets/{asset['id']}",
            headers={"Accept": "application/octet-stream", "Authorization": f"Bearer {self.token}",
                     "X-GitHub-Api-Version": "2022-11-28", "User-Agent": "wallhub-release"})
        try:
            with urllib.request.build_opener(_StripAuth).open(req, timeout=300) as resp, open(dest, "wb") as out:
                while chunk := resp.read(1 << 20):
                    out.write(chunk)
        except OSError as exc:
            raise TransientError(f"download of {asset.get('name')} failed: {exc}") from exc

    def get_manifest_code(self, release: dict) -> Optional[int]:
        for a in release.get("assets", []):
            if a["name"] == manifest_mod.MANIFEST_NAME and a.get("state") == "uploaded":
                with tempfile.TemporaryDirectory() as td:
                    p = Path(td) / "m.json"
                    self.download_asset(a, p)
                    return int(json.loads(p.read_text(encoding="utf-8"))["versionCode"])
        return None


# ---------------------------------------------------------------------------------------------
# decision (release.yml "version" job)
# ---------------------------------------------------------------------------------------------

@dataclass
class Decision:
    release: bool
    reason: str
    version: str = ""
    tag: str = ""
    version_code: int = 0


def published_versions(releases: list) -> list:
    out = []
    for r in releases:
        if r.get("draft"):
            continue
        v = ver.parse_tag(r.get("tag_name", ""))
        if v is not None:
            out.append((v, r))
    return out


def decide(client, *, mode: str, pubspec_text: str, changelog_text: str, repo_url: Optional[str] = None) -> Decision:
    """Decide whether this main SHA must produce a release. Raises PublishError when it must fail."""
    if mode != "app":
        return Decision(False, f"project mode is '{mode}': release impossible by construction (no version)")
    try:
        v, code = ver.parse_pubspec_text(pubspec_text)
    except ValueError as exc:
        raise PublishError("bad-version", str(exc)) from exc
    rel = v.release_str()
    tag = ver.tag_for(v)
    pubs = published_versions(client.list_releases())
    if any(pv == v for pv, _ in pubs):
        return Decision(False, f"{tag} is already published; nothing to release", rel, tag, code)
    latest = max(pubs, key=lambda t: t[0]) if pubs else None
    if latest and v < latest[0]:
        raise PublishError("lower-version", f"pubspec version {rel} is lower than latest published {latest[0]}")
    problems = changelog_mod.validate(changelog_text, rel, repo_url)
    if problems:
        raise PublishError("changelog", "; ".join(problems))
    if latest:
        prev_code = client.get_manifest_code(latest[1])
        if prev_code is None:
            raise PublishError("manifest-missing", f"latest release {latest[1]['tag_name']} has no release-manifest.json "
                                                   "to check versionCode against")
        try:
            ver.check_version_code(code, [prev_code])
        except ValueError as exc:
            raise PublishError("version-code", str(exc)) from exc
    return Decision(True, f"{rel} is newer than latest published" if latest else f"first release {rel}", rel, tag, code)


# ---------------------------------------------------------------------------------------------
# publication
# ---------------------------------------------------------------------------------------------

@dataclass
class Result:
    action: str            # noop | published
    tag: str
    release_id: int
    log: list = field(default_factory=list)


def _local_assets(assets_dir: Path, version: str, sha: str) -> dict:
    problems = manifest_mod.verify_manifest(assets_dir, expect_version=version, expect_commit=sha)
    if problems:
        raise PublishError("local-assets", "; ".join(problems))
    sums = manifest_mod.parse_sums((assets_dir / manifest_mod.SUMS_NAME).read_text(encoding="utf-8"))
    tail = [manifest_mod.MANIFEST_NAME, manifest_mod.SUMS_NAME]  # uploaded last: APK first, SHA256SUMS final
    names = sorted((set(sums) | set(tail)) - set(tail)) + tail
    return {n: assets_dir / n for n in names}


def _find_release(client, tag: str) -> Optional[dict]:
    """Return the canonical release for tag; None if none. Fails on ambiguity among published ones."""
    same = [r for r in client.list_releases() if r.get("tag_name") == tag]
    pub = [r for r in same if not r.get("draft")]
    if len(pub) > 1:
        raise PublishError("ambiguous", f"{len(pub)} published releases share tag {tag}")
    if pub:
        return pub[0]
    drafts = sorted(same, key=lambda r: r["id"])
    return drafts[0] if drafts else None


def _check_remote_assets(client, release: dict, local: dict, tmp: Path, *, allow_missing: bool) -> list:
    """Download and compare every present, uploaded asset; returns names that are missing/incomplete."""
    missing = []
    by_name = {a["name"]: a for a in release.get("assets", [])}
    extra = set(by_name) - set(local)
    if extra:
        raise PublishError("unexpected-asset", f"release has unexpected assets: {sorted(extra)}")
    for name, path in local.items():
        a = by_name.get(name)
        if a is None or a.get("state") != "uploaded":
            missing.append(name)
            continue
        dest = tmp / f"dl-{name}"
        client.download_asset(a, dest)
        if sha256_file(dest) != sha256_file(path):
            if release.get("draft"):
                raise PublishError(
                    "asset-mismatch",
                    f"draft asset {name} differs from the freshly built one (APK builds are not bit-for-bit "
                    "reproducible, so a partial draft from an earlier build cannot be completed with a rebuild). "
                    "Nothing was overwritten or published. The owner decides: delete the DRAFT in the GitHub UI "
                    "and re-run the release workflow (the tag stays), or complete the draft by hand. "
                    "See docs/release/release-recovery.md")
            raise PublishError("asset-mismatch", f"asset {name} exists with a different checksum; refusing to overwrite")
    if missing and not allow_missing:
        raise PublishError("published-incomplete", f"published release is missing assets: {missing}")
    return missing


def _upload(client, release_id: int, name: str, path: Path, retries: int, sleep: Callable, log: list, tmp: Path) -> None:
    attempt = 0
    while True:
        try:
            client.upload_asset(release_id, path, name)
            return
        except (TransientError, AlreadyExists) as exc:
            attempt += 1
            # a failed upload may have left a half-written ("starter") asset or a finished one
            cur = next((r for r in client.list_releases() if r["id"] == release_id), None)
            existing = next((a for a in (cur or {}).get("assets", []) if a["name"] == name), None)
            if existing is not None and existing.get("state") == "uploaded":
                dest = tmp / f"chk-{name}"
                client.download_asset(existing, dest)
                if sha256_file(dest) == sha256_file(path):
                    log.append(f"{name}: upload completed despite error ({exc}); checksum matches")
                    return
                raise PublishError("asset-mismatch", f"asset {name} exists with a different checksum; refusing to overwrite")
            if existing is not None and isinstance(exc, TransientError):
                client.delete_asset(existing["id"])  # incomplete leftover, never held valid data
                log.append(f"{name}: removed incomplete leftover asset")
            if attempt > retries:
                raise PublishError("upload-failed", f"{name}: giving up after {attempt} attempt(s): {exc}") from exc
            log.append(f"{name}: upload attempt {attempt} failed ({exc}); retrying")
            sleep(min(2 ** attempt, 30))


def publish(client, *, version: str, sha: str, assets_dir: Path, changelog_text: str,
            repo_url: Optional[str] = None, retries: int = 3, sleep: Callable = time.sleep) -> Result:
    sv = ver.SemVer.parse(version)
    version = sv.release_str()
    tag = ver.tag_for(sv)
    log: list = []
    if not re.fullmatch(r"[0-9a-f]{40}", sha):
        raise PublishError("bad-sha", "sha must be a full 40-hex commit SHA")
    problems = changelog_mod.validate(changelog_text, version, repo_url)
    if problems:
        raise PublishError("changelog", "; ".join(problems))
    notes = changelog_mod.extract(changelog_text, version)
    local = _local_assets(Path(assets_dir), version, sha)

    with tempfile.TemporaryDirectory() as td:
        tmp = Path(td)
        tag_sha = client.get_tag_commit(tag)
        if tag_sha is not None and tag_sha != sha:
            raise PublishError("tag-other-sha", f"tag {tag} already points to {tag_sha[:12]}, not {sha[:12]}; never moved")
        release = _find_release(client, tag)

        if release is not None and not release["draft"]:
            if tag_sha is None:
                raise PublishError("inconsistent", f"release {tag} is published but the tag is missing")
            _check_remote_assets(client, release, local, tmp, allow_missing=False)
            log.append(f"{tag} already published with identical assets: no-op")
            return Result("noop", tag, release["id"], log)

        # not published yet: refuse stale/lower versions
        pubs = published_versions(client.list_releases())
        if pubs:
            newest = max(v for v, _ in pubs)
            if sv < newest:
                raise PublishError("lower-version", f"{sv} is lower than already published {newest}")

        if tag_sha is None:
            try:
                client.create_tag(tag, sha)
                log.append(f"created tag {tag} at {sha[:12]}")
            except AlreadyExists:
                if client.get_tag_commit(tag) != sha:
                    raise PublishError("tag-other-sha", f"tag {tag} was concurrently created on another SHA") from None
        else:
            log.append(f"tag {tag} already at {sha[:12]}")

        if release is None:
            created = client.create_draft(tag, notes, sv.is_prerelease)
            release = _find_release(client, tag)  # canonical (lowest id) when two runs raced
            if release is None:
                raise PublishError("inconsistent", "draft release vanished after creation")
            if release["id"] != created["id"]:
                client.delete_release(created["id"])
                log.append("lost draft-creation race; removed duplicate draft")
            log.append(f"created draft release {tag}")
        else:
            log.append(f"reusing draft release {release['id']}")
        rid = release["id"]
        if (release.get("body") or "").strip() != notes.strip():
            client.update_release(rid, body=notes)
            log.append("draft notes synchronised with CHANGELOG")

        missing = _check_remote_assets(client, release, local, tmp, allow_missing=True)
        for name in missing:
            stale = next((a for a in release.get("assets", []) if a["name"] == name), None)
            if stale is not None:
                client.delete_asset(stale["id"])
                log.append(f"{name}: removed incomplete asset")
            _upload(client, rid, name, local[name], retries, sleep, log, tmp)
            log.append(f"{name}: uploaded")

        # full re-download verification of the final draft
        release = next((r for r in client.list_releases() if r["id"] == rid), None)
        if release is None:
            raise PublishError("inconsistent", "draft release vanished before publishing")
        if not release["draft"]:  # another run published meanwhile
            _check_remote_assets(client, release, local, tmp, allow_missing=False)
            log.append("another run published the release concurrently; verified identical")
            return Result("noop", tag, rid, log)
        _check_remote_assets(client, release, local, tmp, allow_missing=False)
        if client.get_tag_commit(tag) != sha:
            raise PublishError("tag-other-sha", f"tag {tag} changed during publication")

        client.update_release(rid, draft=False, prerelease=sv.is_prerelease,
                              make_latest="false" if sv.is_prerelease else "true")
        final = next((r for r in client.list_releases() if r["id"] == rid), None)
        if final is None or final["draft"]:
            raise PublishError("publish-failed", "release is still a draft after publishing")
        log.append(f"published {tag}")
        return Result("published", tag, rid, log)


# ---------------------------------------------------------------------------------------------
# adopt a verified draft (recovery without rebuilding)
# ---------------------------------------------------------------------------------------------

def fetch_draft(client, *, version: str, sha: str, dest: Path) -> dict:
    """Download the COMPLETE draft of `version` into `dest` and verify it is a consistent release set for
    `sha` (manifest commit == sha, SHA256SUMS and manifest checksums match the bytes, no foreign assets).
    Raises PublishError("not-adoptable", reason) when the draft cannot be adopted as-is."""
    sv = ver.SemVer.parse(version)
    version = sv.release_str()
    tag = ver.tag_for(sv)

    def no(reason: str):
        raise PublishError("not-adoptable", reason)

    tag_sha = client.get_tag_commit(tag)
    if tag_sha is not None and tag_sha != sha:
        no(f"tag {tag} points to {tag_sha[:12]}, not {sha[:12]}")
    release = _find_release(client, tag)
    if release is None:
        no(f"no release for {tag}")
    if not release["draft"]:
        no(f"{tag} is already published")
    assets = {a["name"]: a for a in release.get("assets", [])}
    for required in (manifest_mod.artifact_name(version), manifest_mod.MANIFEST_NAME, manifest_mod.SUMS_NAME):
        if required not in assets:
            no(f"draft lacks {required}")
    dest = Path(dest)
    dest.mkdir(parents=True, exist_ok=True)
    for name, a in assets.items():
        if a.get("state") != "uploaded":
            no(f"draft asset {name} is incomplete")
        client.download_asset(a, dest / name)
    try:
        problems = manifest_mod.verify_manifest(dest, expect_version=version, expect_commit=sha)
    except (ValueError, KeyError, OSError) as exc:  # json.JSONDecodeError is a ValueError
        problems = [f"manifest unreadable: {exc}"]
    if not problems:
        sums = manifest_mod.parse_sums((dest / manifest_mod.SUMS_NAME).read_text(encoding="utf-8"))
        extra = set(assets) - set(sums) - {manifest_mod.SUMS_NAME}
        if extra:
            problems.append(f"draft has assets outside SHA256SUMS: {sorted(extra)}")
        missing = (set(sums) | {manifest_mod.SUMS_NAME}) - set(assets)
        if missing:
            problems.append(f"draft lacks assets listed in SHA256SUMS: {sorted(missing)}")
    if problems:
        no("; ".join(problems))
    return release


def adopt_verified_draft(client, *, version: str, sha: str, dest: Path,
                         verifier: Optional[Callable[[Path, dict], list]] = None) -> dict:
    """fetch_draft + independent APK verification. The caller then publishes the SAME bytes with publish()."""
    fetch_draft(client, version=version, sha=sha, dest=dest)
    manifest = json.loads((Path(dest) / manifest_mod.MANIFEST_NAME).read_text(encoding="utf-8"))
    if verifier is not None:
        problems = verifier(Path(dest), manifest)
        if problems:
            raise PublishError("adopt-verify", "draft APK failed verification: " + "; ".join(problems))
    return manifest


def apk_verifier(build_tools: Optional[str], cert_pin: str) -> Callable[[Path, dict], list]:
    """Verifier backed by verify_apk.py (apksigner/aapt2/zipalign). Fails closed if tools are missing."""
    def run(directory: Path, m: dict) -> list:
        import verify_apk
        apk = Path(directory) / manifest_mod.artifact_name(m["version"])
        try:
            facts, problems = verify_apk.verify(
                apk, expected_package=m["applicationId"], expected_version=m["version"],
                expected_code=int(m["versionCode"]), expected_abis=list(m["abis"]), expected_cert=cert_pin,
                build_tools=build_tools)
        except FileNotFoundError as exc:
            return [f"BLOCKED: cannot verify APK, {exc}"]
        if facts.get("certSha256") != m["signingCertSha256"]:
            problems.append("APK signer differs from manifest signingCertSha256")
        return problems
    return run


# ---------------------------------------------------------------------------------------------
# CLI
# ---------------------------------------------------------------------------------------------

def main(argv: Optional[list] = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", default=os.environ.get("GITHUB_REPOSITORY", ""))
    sub = ap.add_subparsers(dest="cmd", required=True)
    s = sub.add_parser("status", help="decide whether this main SHA releases (read-only)")
    s.add_argument("--mode", required=True)
    s.add_argument("--pubspec", default="app/pubspec.yaml")
    s.add_argument("--changelog", default="CHANGELOG.md")
    s.add_argument("--sha", help="target main SHA; enables the adoptable-draft check (output `adopt`)")
    p = sub.add_parser("publish")
    p.add_argument("--version", required=True)
    p.add_argument("--sha", required=True)
    p.add_argument("--assets-dir", required=True)
    p.add_argument("--changelog", default="CHANGELOG.md")
    p.add_argument("--adopt", action="store_true",
                   help="download the complete verified draft into --assets-dir and publish those exact bytes")
    p.add_argument("--build-tools", help="Android build-tools dir (with --adopt)")
    p.add_argument("--cert-sha256", default="", help="pinned signer certificate SHA-256 (required with --adopt)")
    ns = ap.parse_args(argv)
    if not ns.repo:
        die("--repo or GITHUB_REPOSITORY required")
    client = GhReleaseClient(ns.repo)
    repo_url = f"https://github.com/{ns.repo}"
    try:
        if ns.cmd == "status":
            pub = Path(ns.pubspec)
            d = decide(client, mode=ns.mode,
                       pubspec_text=pub.read_text(encoding="utf-8") if pub.is_file() else "",
                       changelog_text=Path(ns.changelog).read_text(encoding="utf-8"),
                       repo_url=repo_url if os.environ.get("WALLHUB_REQUIRE_COMPARE_LINKS") else None)
            adopt, adopt_reason = False, "not checked"
            if d.release and ns.sha:
                with tempfile.TemporaryDirectory() as td:
                    try:
                        fetch_draft(client, version=d.version, sha=ns.sha, dest=Path(td) / "draft")
                        adopt, adopt_reason = True, "complete, consistent draft for this SHA (will be re-verified and published as is)"
                    except PublishError as exc:
                        if exc.kind != "not-adoptable":
                            raise
                        adopt_reason = str(exc)
            set_output("release", "true" if d.release else "false")
            set_output("adopt", "true" if adopt else "false")
            set_output("version", d.version)
            set_output("tag", d.tag)
            set_output("version_code", str(d.version_code))
            write_summary(f"### Release decision\n\n- release: `{d.release}`\n- reason: {d.reason}\n"
                          f"- adopt existing draft: `{adopt}` ({adopt_reason})\n")
            print(f"release={d.release} adopt={adopt} reason={d.reason}")
            return 0
        if ns.adopt:
            if not ns.cert_sha256:
                raise PublishError("adopt-verify", "--cert-sha256 (ANDROID_SIGNING_CERT_SHA256 pin) is required to adopt a draft")
            adopt_verified_draft(client, version=ns.version, sha=ns.sha, dest=Path(ns.assets_dir),
                                 verifier=apk_verifier(ns.build_tools, ns.cert_sha256))
            print(f"adopted verified draft for {ns.version}; publishing the draft's own bytes")
        res = publish(client, version=ns.version, sha=ns.sha, assets_dir=Path(ns.assets_dir),
                      changelog_text=Path(ns.changelog).read_text(encoding="utf-8"))
        for line in res.log:
            print(line)
        write_summary("### Release publication\n\n" + "\n".join(f"- {line}" for line in res.log))
        set_output("action", res.action)
        return 0
    except PublishError as exc:
        annotate("error", str(exc))
        write_summary(f"### Release FAILED (fail-closed)\n\n`{exc}`")
        return 1
    except (GhError, TransientError) as exc:
        annotate("error", f"GitHub API failure: {exc}")
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
