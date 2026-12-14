import struct
import tempfile
import textwrap
import unittest
import zlib
from pathlib import Path

import helpers  # noqa: F401
import check_agents
import check_design_assets
import check_docs
import check_roadmap
import check_secrets
import check_workflows
from lib.common import Findings


def write(root: Path, rel: str, text: str) -> Path:
    p = root / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(textwrap.dedent(text).lstrip("\n"), encoding="utf-8")
    return p


def tmp() -> Path:
    d = tempfile.TemporaryDirectory()
    tmp.keep = getattr(tmp, "keep", []) + [d]
    return Path(d.name)


def run(mod, root, **kw):
    f = Findings("t")
    mod.check(root, f, **kw)
    return f


# ---------------------------------------------------------------- workflows
GOOD_CI = """
name: CI
on:
  push:
    branches: [candidate]
permissions: {}
jobs:
  checks:
    name: Checks
    runs-on: ubuntu-latest
    timeout-minutes: 5
    permissions:
      contents: read
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
        with:
          persist-credentials: false
      - run: echo "$TITLE"
        env:
          TITLE: ${{ github.event.pull_request.title }}
  gate:
    name: Candidate gate
    if: always()
    needs: [checks]
    runs-on: ubuntu-latest
    timeout-minutes: 5
    steps:
      - run: echo ok
"""
GOOD_PROMO = """
name: Promotion
on: pull_request
permissions: {}
jobs:
  gate:
    name: Promotion gate
    if: ${{ always() }}
    runs-on: ubuntu-latest
    timeout-minutes: 5
    steps:
      - run: echo ok
"""


def wf_root(ci=GOOD_CI, promo=GOOD_PROMO):
    root = tmp()
    write(root, ".github/workflows/ci.yml", ci)
    write(root, ".github/workflows/promotion.yml", promo)
    return root


class TestWorkflows(unittest.TestCase):
    def errors(self, ci=GOOD_CI, promo=GOOD_PROMO):
        return run(check_workflows, wf_root(ci, promo)).errors

    def test_good_fixture_passes(self):
        self.assertEqual(self.errors(), [])

    def test_unpinned_action(self):
        errs = self.errors(GOOD_CI.replace("3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1", "v4"))
        self.assertTrue(any("40-hex" in e for e in errs), errs)

    def test_sha_without_version_comment(self):
        errs = self.errors(GOOD_CI.replace(" # v7.0.1", ""))
        self.assertTrue(any("version comment" in e for e in errs), errs)

    def test_local_actions_are_exempt(self):
        errs = self.errors(GOOD_CI.replace("      - run: echo ok\n", "      - uses: ./.github/actions/setup-toolchain\n", 1))
        self.assertEqual(errs, [])

    def test_missing_permissions(self):
        errs = self.errors(GOOD_CI.replace("permissions: {}\n", "", 1))
        self.assertTrue(any("permissions" in e for e in errs), errs)

    def test_missing_timeout(self):
        errs = self.errors(GOOD_CI.replace("    timeout-minutes: 5\n    permissions", "    permissions"))
        self.assertTrue(any("timeout-minutes" in e for e in errs), errs)

    def test_untrusted_interpolation_in_run(self):
        for expr in ("github.event.pull_request.title", "github.head_ref", "github.event.issue.body",
                     "inputs.version", "github.ref_name", "github.event.head_commit.message"):
            bad = GOOD_CI.replace('echo "$TITLE"', 'echo "${{ %s }}"' % expr)
            errs = self.errors(bad)
            self.assertTrue(any("untrusted expression" in e for e in errs), (expr, errs))

    def test_safe_expressions_in_run_allowed(self):
        ok = GOOD_CI.replace('echo "$TITLE"', 'echo "${{ github.sha }} ${{ runner.temp }} ${{ needs.x.result }}"')
        self.assertEqual(self.errors(ok), [])

    def test_env_interpolation_allowed(self):
        self.assertEqual(self.errors(GOOD_CI), [])  # TITLE: ${{ github.event... }} lives in env, not run

    def test_pull_request_target_forbidden(self):
        errs = self.errors(GOOD_CI.replace("push:\n    branches: [candidate]", "pull_request_target:"))
        self.assertTrue(any("pull_request_target" in e for e in errs), errs)

    def test_gate_names_required_exactly(self):
        errs = self.errors(GOOD_CI.replace("Candidate gate", "CI gate"))
        self.assertTrue(any("'Candidate gate'" in e for e in errs), errs)
        errs = self.errors(promo=GOOD_PROMO.replace("Promotion gate", "Promotion Gate"))
        self.assertTrue(any("'Promotion gate'" in e for e in errs), errs)

    def test_gate_requires_always(self):
        errs = self.errors(GOOD_CI.replace("    if: always()\n", ""))
        self.assertTrue(any("always()" in e for e in errs), errs)

    def test_needs_result_condition_requires_always(self):
        # Regression: promote job was silently skipped on candidate because the implicit success()
        # also requires not-applicable (skipped) jobs upstream of the gate to succeed.
        job = ("  promote:\n    needs: [gate]\n    if: {cond}\n    runs-on: ubuntu-latest\n"
               "    timeout-minutes: 5\n    steps:\n      - run: echo ok\n")
        bad = GOOD_CI + job.format(cond="github.event_name == 'push' && needs.gate.result == 'success'")
        errs = self.errors(bad)
        self.assertTrue(any("needs.<job>.result" in e for e in errs), errs)
        ok = GOOD_CI + job.format(cond="always() && needs.gate.result == 'success'")
        self.assertEqual(self.errors(ok), [])

    def test_gate_must_not_be_reusable_call(self):
        bad = GOOD_CI.replace("    runs-on: ubuntu-latest\n    timeout-minutes: 5\n    steps:\n      - run: echo ok",
                              "    uses: ./.github/workflows/x.yml")
        errs = self.errors(bad)
        self.assertTrue(any("reusable" in e for e in errs), errs)

    def test_checkout_must_not_persist_credentials(self):
        errs = self.errors(GOOD_CI.replace("persist-credentials: false", "fetch-depth: 0"))
        self.assertTrue(any("persist-credentials" in e for e in errs), errs)

    def test_duplicate_job_names(self):
        errs = self.errors(promo=GOOD_PROMO.replace("jobs:\n", "jobs:\n  other:\n    name: Checks\n    runs-on: x\n    timeout-minutes: 1\n    steps:\n      - run: 'true'\n"))
        self.assertTrue(any("duplicates" in e for e in errs), errs)

    def test_untrusted_in_github_script(self):
        bad = GOOD_CI.replace("      - run: echo ok\n", "      - uses: actions/github-script@" + "a" * 40 + " # v7.0.0\n        with:\n          script: |\n            core.info('${{ github.event.pull_request.title }}')\n")
        self.assertTrue(any("untrusted" in e for e in self.errors(bad)))

    def test_secrets_inherit_forbidden(self):
        bad = GOOD_CI + ("  call:\n    uses: ./.github/workflows/x.yml\n    secrets: inherit\n")
        self.assertTrue(any("secrets: inherit" in e for e in self.errors(bad)))

    def test_secret_in_job_or_workflow_env_forbidden(self):
        job_env = GOOD_CI.replace("    permissions:\n      contents: read\n",
                                  "    permissions:\n      contents: read\n    env:\n      K: ${{ secrets.ANDROID_KEY_PASSWORD }}\n", 1)
        self.assertTrue(any("secrets.ANDROID_KEY_PASSWORD" in e for e in self.errors(job_env)))
        wf_env = GOOD_CI.replace("permissions: {}\n", "permissions: {}\nenv:\n  K: ${{ secrets.X_TOKEN }}\n", 1)
        self.assertTrue(any("secrets.X_TOKEN" in e for e in self.errors(wf_env)))

    def test_secret_in_step_env_and_client_id_allowed(self):
        ok = GOOD_CI.replace("          TITLE: ${{ github.event.pull_request.title }}\n",
                             "          TITLE: ${{ github.event.pull_request.title }}\n          K: ${{ secrets.ANDROID_KEY_PASSWORD }}\n")
        self.assertEqual(self.errors(ok), [])
        cid = GOOD_CI.replace("    permissions:\n      contents: read\n",
                              "    permissions:\n      contents: read\n    env:\n      ID: ${{ vars.A || secrets.WALLHUB_APP_CLIENT_ID }}\n", 1)
        self.assertEqual(self.errors(cid), [])

    def test_github_sha_forbidden_in_reusable_workflow_and_composite_action(self):
        reusable = GOOD_CI.replace("push:\n    branches: [candidate]", "workflow_call:").replace(
            "echo \"$TITLE\"", "echo ${{ github.sha }}")
        self.assertTrue(any("github.sha" in e for e in self.errors(reusable)))
        root = wf_root()
        write(root, ".github/actions/a/action.yml", """
            name: a
            description: d
            runs:
              using: composite
              steps:
                - shell: bash
                  run: echo hi
                  env:
                    COMMIT: ${{ github.sha }}
            """)
        errs = run(check_workflows, root).errors
        self.assertTrue(any("composite action reads github.sha" in e for e in errs), errs)

    def test_github_sha_allowed_in_caller_workflows(self):
        self.assertEqual(self.errors(GOOD_CI.replace('echo "$TITLE"', 'echo ${{ github.sha }}')), [])

    def test_real_repo_workflows(self):
        root = Path(__file__).resolve().parents[2]
        if not (root / ".github/workflows").is_dir():
            self.skipTest("no workflows yet")
        f = run(check_workflows, root)
        self.assertEqual(f.errors, [])


# ---------------------------------------------------------------- secrets
def fake(prefix: str, n: int = 36) -> str:  # built at runtime so this file itself is clean
    return prefix + "A1b2C3d4E5" * (n // 10 + 1)


class TestSecrets(unittest.TestCase):
    def scan(self, files: dict, allow=None):
        root = tmp()
        for rel, text in files.items():
            write(root, rel, text)
        f = Findings("s")
        check_secrets.scan(root, f, allow)
        return f.errors

    def test_clean(self):
        self.assertEqual(self.scan({"a.md": "hello\n", "b.py": "x = 1\n"}), [])

    def test_private_key(self):
        begin = "-----BEGIN " + "RSA PRIVATE KEY-----"
        self.assertTrue(self.scan({"k.txt": begin + "\nabc\n"}))
        self.assertTrue(self.scan({"k.txt": "-----BEGIN " + "PRIVATE KEY-----"}))

    def test_tokens(self):
        for prefix in ("gho_", "ghp_", "ghs_", "github_pat_"):
            self.assertTrue(self.scan({"t.txt": f"token={fake(prefix)}\n"}), prefix)
        self.assertTrue(self.scan({"t.txt": "AKIA" + "ABCDEFGHIJKLMNOP\n"}))

    def test_base64_keystore_magic(self):
        import base64
        blob = base64.b64encode(b"\xfe\xed\xfe\xed" + bytes(range(256))).decode()
        self.assertTrue(self.scan({"secret.txt": blob}))

    def test_keystore_files_forbidden(self):
        for name in ("release.jks", "x.keystore", "a.p12", "key.properties", ".env", "app.pem"):
            self.assertTrue(self.scan({name: "x"}), name)

    def test_password_assignment(self):
        self.assertTrue(self.scan({"gradle.properties": "storePassword=hunter22\n"}))
        self.assertEqual(self.scan({"gradle.properties": "storePassword=${ANDROID_KEYSTORE_PASSWORD}\n"}), [])

    def test_allowlist(self):
        files = {"fixtures/t.txt": f"token={fake('ghp_')}\n"}
        self.assertTrue(self.scan(files))
        self.assertEqual(self.scan(files, allow=["fixtures/*"]), [])

    def test_binary_keystore_magic(self):
        root = tmp()
        (root / "blob.bin").write_bytes(b"\xfe\xed\xfe\xed\0\0\0\x02")
        f = Findings("s")
        check_secrets.scan(root, f)
        self.assertTrue(f.errors)

    def test_repo_is_clean(self):
        f = Findings("s")
        check_secrets.scan(Path(__file__).resolve().parents[2], f)
        self.assertEqual(f.errors, [])


# ---------------------------------------------------------------- docs / agents
class TestDocs(unittest.TestCase):
    def docs(self, files: dict):
        root = tmp()
        for rel, text in files.items():
            write(root, rel, text)
        return run(check_docs, root, run_mmdc=False).errors

    GOOD = {
        "docs/README.md": "# Docs\n\n- [A](a.md)\n- [B](sub/b.md#section-one)\n",
        "docs/a.md": "# A\n\nText [back](README.md).\n",
        "docs/sub/b.md": "# B\n\n## Section One\n\ntext\n\n```mermaid\ngraph TD; A-->B\n```\n",
    }

    def test_good(self):
        self.assertEqual(self.docs(self.GOOD), [])

    def test_broken_link(self):
        self.assertTrue(any("broken link" in e for e in self.docs({**self.GOOD, "docs/a.md": "# A\n\n[x](nope.md)\n"})))

    def test_broken_anchor(self):
        errs = self.docs({**self.GOOD, "docs/a.md": "# A\n\n[x](sub/b.md#missing)\n"})
        self.assertTrue(any("anchor" in e for e in errs), errs)

    def test_same_file_anchor(self):
        self.assertEqual(self.docs({**self.GOOD, "docs/a.md": "# A\n\n## Two Words\n\n[x](#two-words)\n"}), [])
        self.assertTrue(self.docs({**self.GOOD, "docs/a.md": "# A\n\n[x](#nope)\n"}))

    def test_unreachable_doc(self):
        errs = self.docs({**self.GOOD, "docs/orphan.md": "# Orphan\n\ncontent\n"})
        self.assertTrue(any("not reachable" in e for e in errs), errs)

    def test_empty_doc(self):
        errs = self.docs({**self.GOOD, "docs/a.md": "# A\n"})
        self.assertTrue(any("empty" in e for e in errs), errs)

    def test_empty_mermaid(self):
        errs = self.docs({**self.GOOD, "docs/sub/b.md": "# B\n\n## Section One\n\ntext\n\n```mermaid\n\n```\n"})
        self.assertTrue(any("empty mermaid" in e for e in errs), errs)

    def test_links_in_code_blocks_ignored(self):
        self.assertEqual(self.docs({**self.GOOD, "docs/a.md": "# A\n\n```\n[x](nope.md)\n```\n\n`[y](nope2.md)`\n"}), [])

    def test_external_links_ignored(self):
        self.assertEqual(self.docs({**self.GOOD, "docs/a.md": "# A\n\n[x](https://example.invalid/x) [m](mailto:a@b.c)\n"}), [])

    def test_missing_index(self):
        files = dict(self.GOOD)
        del files["docs/README.md"]
        self.assertTrue(any("README.md is missing" in e for e in self.docs(files)))

    def test_mermaid_without_mmdc_is_reported_not_applicable(self):
        f = Findings("d")
        root = tmp()
        for rel, text in self.GOOD.items():
            write(root, rel, text)
        status = check_docs.check(root, f, run_mmdc=False)
        self.assertIn("NOT APPLICABLE", status)


class TestAgents(unittest.TestCase):
    FILES = {
        "AGENTS.md": "# Agents\n\nSee [rules](.agents/rules/a.md).\n",
        "CLAUDE.md": "# CLAUDE.md\n\n@AGENTS.md\n@.agents/README.md\n\n## Claude Code specifics\n\n- x\n",
        ".agents/README.md": "# Index\n\n[a](rules/a.md)\n",
        ".agents/rules/a.md": "# A\n\ntext\n",
    }

    def errors(self, files):
        root = tmp()
        for rel, text in {**self.FILES, **files}.items():
            write(root, rel, text)
        return run(check_agents, root).errors

    def test_good(self):
        self.assertEqual(self.errors({}), [])

    def test_unreachable_agent_file(self):
        self.assertTrue(any("not reachable" in e for e in self.errors({".agents/rules/orphan.md": "# O\n\nx\n"})))

    def test_broken_agents_link(self):
        self.assertTrue(any("broken link" in e for e in self.errors({"AGENTS.md": "# A\n\n[x](nope.md)\n"})))

    def test_claude_import_missing(self):
        self.assertTrue(any("@import" in e for e in self.errors({"CLAUDE.md": "# C\n\n@AGENTS.md\n@missing.md\n"})))

    def test_claude_duplicating_rules(self):
        errs = self.errors({"CLAUDE.md": "# C\n\n@AGENTS.md\n\n## Git rules\n\n- never push\n"})
        self.assertTrue(any("duplicates rules" in e for e in errs), errs)

    def test_claude_must_import_agents(self):
        self.assertTrue(any("@AGENTS.md" in e for e in self.errors({"CLAUDE.md": "# C\n\ntext\n"})))


# ---------------------------------------------------------------- roadmap / design
class TestRoadmap(unittest.TestCase):
    def errs(self, files):
        root = tmp()
        for rel, text in files.items():
            write(root, rel, text)
        return run(check_roadmap, root).errors

    OK = {
        "docs/roadmap/overview.md": "# Roadmap\n\n| v0.1.0 | [x](v0.1.0.md) |\n| v0.2.0 | y |\n",
        "docs/roadmap/v0.1.0.md": "# v0.1.0\n\nImplements FR-SEARCH-001.\n",
        "docs/roadmap/v0.2.0.md": "# v0.2.0\n\nNFR-SECURITY-002\n",
        "docs/product/requirements.md": "# Req\n\n- FR-SEARCH-001 a\n- NFR-SECURITY-002 b\n",
    }

    def test_ok(self):
        self.assertEqual(self.errs(self.OK), [])

    def test_missing_version_file(self):
        files = dict(self.OK)
        del files["docs/roadmap/v0.2.0.md"]
        self.assertTrue(any("v0.2.0.md" in e for e in self.errs(files)))

    def test_undefined_requirement(self):
        files = {**self.OK, "docs/roadmap/v0.1.0.md": "# v\n\nFR-SEARCH-999\n"}
        self.assertTrue(any("FR-SEARCH-999" in e for e in self.errs(files)))

    def test_missing_overview_and_requirements_fail(self):
        self.assertTrue(self.errs({}))
        files = dict(self.OK)
        del files["docs/product/requirements.md"]
        self.assertTrue(any("requirements.md is missing" in e for e in self.errs(files)))

    def test_traceability_doc_checked(self):
        files = {**self.OK, "docs/product/traceability.md": "# T\n\nFR-DOWNLOAD-004\n"}
        self.assertTrue(any("FR-DOWNLOAD-004" in e for e in self.errs(files)))


def png_bytes() -> bytes:
    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    raw = zlib.compress(b"\x00\x00\x00\x00\x00")
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 1, 1, 8, 0, 0, 0, 0)) + chunk(b"IDAT", raw) + chunk(b"IEND", b"")


class TestDesignAssets(unittest.TestCase):
    SVG = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><path d="M0 0h10v10z"/></svg>'

    def errs(self, files: dict, binary: dict | None = None):
        root = tmp()
        for rel, text in files.items():
            write(root, rel, text)
        for rel, data in (binary or {}).items():
            (root / rel).parent.mkdir(parents=True, exist_ok=True)
            (root / rel).write_bytes(data)
        f = Findings("d")
        n = check_design_assets.check(root, f)
        return f.errors, n

    def test_no_design_dir_is_not_applicable(self):
        errs, n = self.errs({})
        self.assertEqual((errs, n), ([], 0))

    def test_valid(self):
        errs, n = self.errs({"design/brand/symbol.svg": self.SVG}, {"design/x.png": png_bytes()})
        self.assertEqual((errs, n), ([], 2))

    def test_invalid_xml(self):
        self.assertTrue(self.errs({"design/a.svg": "<svg"})[0])

    def test_missing_viewbox(self):
        self.assertTrue(any("viewBox" in e for e in self.errs({"design/a.svg": '<svg xmlns="http://www.w3.org/2000/svg"/>'})[0]))

    def test_image_and_external_refs_and_script(self):
        ns = 'xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 1 1"'
        self.assertTrue(any("<image>" in e for e in self.errs({"design/a.svg": f"<svg {ns}><image href='a.png'/></svg>"})[0]))
        self.assertTrue(any("external" in e for e in self.errs({"design/a.svg": f"<svg {ns}><use xlink:href='https://x.invalid/a.svg#i'/></svg>"})[0]))
        self.assertTrue(any("external" in e for e in self.errs({"design/a.svg": f"<svg {ns}><use href='file:///etc/x'/></svg>"})[0]))
        self.assertTrue(any("script" in e for e in self.errs({"design/a.svg": f"<svg {ns}><script>1</script></svg>"})[0]))

    def test_store_compositions_may_link_only_their_own_screens(self):
        ns = 'xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1 1"'
        base = "design/marketing/store/source/"
        ok = {base + "01-a.svg": f"<svg {ns}><image href='screens/a.png'/></svg>"}
        self.assertEqual(self.errs(ok, {base + "screens/a.png": png_bytes()})[0], [])
        missing = self.errs(ok)[0]
        self.assertTrue(any("<image>" in e for e in missing))
        for href in ("../x.png", "screens/../../a.png", "https://x.invalid/a.png", "screens/a.jpg"):
            errs = self.errs({base + "01-a.svg": f"<svg {ns}><image href='{href}'/></svg>"},
                             {base + "screens/a.png": png_bytes()})[0]
            self.assertTrue(errs, href)
        elsewhere = self.errs({"design/marketing/github/b.svg": f"<svg {ns}><image href='screens/a.png'/></svg>"},
                              {"design/marketing/github/screens/a.png": png_bytes()})[0]
        self.assertTrue(any("<image>" in e for e in elsewhere))

    def test_text_in_symbol_file_only(self):
        txt = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 9 9"><text>W</text></svg>'
        self.assertTrue(any("<text>" in e for e in self.errs({"design/wallhub-symbol.svg": txt})[0]))
        self.assertEqual(self.errs({"design/wallhub-wordmark.svg": txt})[0], [])
        self.assertEqual(self.errs({"design/banner.svg": txt})[0], [])

    def test_bad_png(self):
        self.assertTrue(self.errs({}, {"design/a.png": b"not a png at all, definitely"})[0])

    def test_exploration_folders_rejected(self):
        for d in ("rounds", "round-03", "candidates", "archive"):
            errs = self.errs({f"design/brand/{d}/a.svg": self.SVG})[0]
            self.assertTrue(any("exploration folder" in e for e in errs), d)

    def test_absolute_local_path_rejected(self):
        errs = self.errs({"design/tools/x.py": "SRC = '/home/someone/logo.svg'\n"})[0]
        self.assertTrue(any("absolute local path" in e for e in errs))
        self.assertEqual(self.errs({"design/tools/x.py": "SRC = 'design/brand/logos/symbol.svg'\n"})[0], [])

    def manifest(self, entries):
        import json
        return json.dumps({"version": 1, "assets": entries})

    def test_manifest_valid_and_complete(self):
        import hashlib
        digest = hashlib.sha256(self.SVG.encode()).hexdigest()
        files = {"design/brand/logos/symbol.svg": self.SVG,
                 "design/tools/tool.py": "print(1)\n",
                 "design/README.md": "# x\n",
                 "design/asset-manifest.json": self.manifest(
                     [{"path": "design/brand/logos/symbol.svg", "sha256": digest}])}
        self.assertEqual(self.errs(files)[0], [])

    def test_manifest_detects_missing_mismatch_unlisted_and_absolute(self):
        files = {"design/brand/logos/symbol.svg": self.SVG,
                 "design/brand/logos/other.svg": self.SVG,
                 "design/asset-manifest.json": self.manifest([
                     {"path": "design/brand/logos/symbol.svg", "sha256": "0" * 64},
                     {"path": "design/brand/logos/gone.svg", "sha256": "0" * 64},
                     {"path": "/abs/design/x.svg", "sha256": "0" * 64}])}
        errs = self.errs(files)[0]
        self.assertTrue(any("sha256 mismatch" in e for e in errs))
        self.assertTrue(any("does not exist" in e for e in errs))
        self.assertTrue(any("not listed: design/brand/logos/other.svg" in e for e in errs))
        self.assertTrue(any("repository-relative" in e for e in errs))

    def test_manifest_invalid_json(self):
        errs = self.errs({"design/asset-manifest.json": "{nope"})[0]
        self.assertTrue(any("invalid manifest" in e for e in errs))


class TestLaunchFan(unittest.TestCase):
    NS = 'xmlns:android="http://schemas.android.com/apk/res/android"'
    FILLS = ["#3DDBB5", "#4F8BF0", "#6F4DD1", "#B8A1FF", "@color/splash_pivot"]
    TOKENS = ('{"brand": {"mint": {"$value": "#3DDBB5"}, "azure": {"$value": "#4F8BF0"},'
              ' "violet": {"$value": "#6F4DD1"}, "lavender": {"$value": "#B8A1FF"}}}')

    def paths(self, fills):
        return "".join(f'<path android:fillColor="{c}" android:pathData="M{i} 0h1v1z"/>' for i, c in enumerate(fills))

    def files(self, still_fills=None, value_to="0", start="40", duration="710", extra_theme=""):
        still = f'<vector {self.NS}>{self.paths(still_fills or self.FILLS)}</vector>'
        animated = (f'<animated-vector {self.NS}><vector><group android:name="mint" android:rotation="{start}">'
                    f'{self.paths(self.FILLS)}</group></vector><target android:name="mint"><objectAnimator'
                    f' android:propertyName="rotation" android:valueFrom="40" android:valueTo="{value_to}"'
                    ' android:duration="700" android:startOffset="10"/></target></animated-vector>')
        res = "android/app/src/main/res"
        return {f"{res}/drawable/launch_fan.xml": still,
                f"{res}/drawable-v31/launch_fan.xml": animated,
                f"{res}/values-v31/launch_fan.xml":
                    f'<resources><integer name="launch_fan_duration">{duration}</integer></resources>',
                f"{res}/values/themes.xml": f'<resources><style name="S" parent="Theme.SplashScreen">{extra_theme}'
                                            '</style></resources>',
                "design/system/tokens/wallhub.tokens.json": self.TOKENS}

    def errs(self, files):
        root = tmp()
        for rel, text in files.items():
            write(root, rel, text)
        f = Findings("d")
        check_design_assets.check(root, f)
        return f.errors

    def test_absent_is_not_applicable_and_valid_passes(self):
        self.assertEqual(self.errs({}), [])
        self.assertEqual(self.errs(self.files()), [])

    def test_still_and_animated_must_match_and_keep_brand_colours(self):
        errs = self.errs(self.files(still_fills=["#000000", *self.FILLS[1:]]))
        self.assertTrue(any("differ" in e for e in errs))
        self.assertTrue(any("brand colours" in e for e in errs))

    def test_animation_rests_on_the_still_pose_from_its_start_value(self):
        self.assertTrue(any("does not end" in e for e in self.errs(self.files(value_to="3"))))
        self.assertTrue(any("does not start" in e for e in self.errs(self.files(start="12"))))

    def test_duration_resource_matches_the_animation(self):
        self.assertTrue(any("launch_fan_duration" in e for e in self.errs(self.files(duration="500"))))

    def test_no_icon_background(self):
        item = '<item name="windowSplashScreenIconBackgroundColor">#000000</item>'
        self.assertTrue(any("icon background" in e for e in self.errs(self.files(extra_theme=item))))


if __name__ == "__main__":
    unittest.main()
