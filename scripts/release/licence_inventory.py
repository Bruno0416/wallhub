#!/usr/bin/env python3
"""Generate the open-source licence inventory shown by the app (About > Open-source licences).

    licence_inventory.py write   regenerate android/licenses/inventory.json and its texts
    licence_inventory.py check   exit 1 when the committed inventory is missing or stale

Sources, all resolved from the build instead of written by hand:

- Android: the `releaseRuntimeClasspath` of `:app` (`./gradlew :app:dependencies`), licences read
  from each artifact's POM (following parent POMs) in the Gradle cache, plus any LICENSE/NOTICE
  file packaged inside the artifact.
- Native engine: the Rust crates linked into `libengine_jni.so` (`third_party.shipped_crates`),
  with the licence and notice files each crate publishes.
- Bundled resources: the font and icon geometry (`android/licenses/*.txt`) and the notices of the
  owner's extracted libraries (`external/*/LICENSES`).

Licence texts are de-duplicated by content into `android/licenses/texts/`. Only the standard
library is used. Run `write` after a dependency change; `check` runs in preflight.
"""
from __future__ import annotations

import argparse
import hashlib
import io
import json
import re
import subprocess
import tomllib
import urllib.error
import urllib.request
import sys
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from third_party import shipped_crates  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
ANDROID = ROOT / "android"
OUT_DIR = ANDROID / "licenses"
TEXT_DIR = OUT_DIR / "texts"
INVENTORY = OUT_DIR / "inventory.json"
GRADLE_CACHE = Path.home() / ".gradle" / "caches" / "modules-2" / "files-2.1"

# Bundled resources whose texts live next to the inventory (not derived from a package manager).
BUNDLED = [
    {
        "name": "Google Sans Flex",
        "version": "Variable font",
        "licence": "OFL-1.1",
        "author": "Google LLC",
        "url": "https://fonts.google.com/specimen/Google+Sans+Flex",
        "files": ["GoogleSansFlex-OFL.txt"],
        "role": "App typeface",
    },
    {
        "name": "Fluent UI System Icons",
        "version": "e4d15ea",
        "licence": "MIT",
        "author": "Microsoft Corporation",
        "url": "https://github.com/microsoft/fluentui-system-icons",
        "files": ["FluentUISystemIcons-MIT-LICENSE.txt"],
        "notices": ["external/fluent-icons-compose/LICENSES/NOTICE"],
        "role": "Icons (geometry bundled through fluent-icons-compose)",
    },
]

APP_NAME_TOKEN = "{app}"
# The app itself (GPL-3.0-only) and the owner's extracted libraries (Apache-2.0), shipped inside it.
APP = {
    "role": "This app, free software under the GNU General Public License v3.0 only",
    "url": "https://github.com/Bruno0416/wallhub",
    "licence": "GPL-3.0-only",
    "text": "LICENSE",
}
OWN_LIBRARIES = [
    {
        "name": "fluent-icons-compose",
        "path": "external/fluent-icons-compose",
        "url": "https://github.com/Bruno0416/fluent-icons-compose",
        "role": "Icon library by Bruno0416 (Fluent geometry under MIT, see Fluent UI System Icons)",
    },
    {
        "name": "expressive-motion-compose",
        "path": "external/expressive-motion-compose",
        "url": "https://github.com/Bruno0416/expressive-motion-compose",
        "role": "Motion library by Bruno0416",
    },
]

SPDX_BY_NAME = [
    (re.compile(r"apache.*2", re.I), "Apache-2.0"),
    (re.compile(r"\bmit\b", re.I), "MIT"),
    (re.compile(r"bsd.*3|3.clause|new bsd|revised bsd", re.I), "BSD-3-Clause"),
    (re.compile(r"bsd.*2|2.clause|simplified bsd", re.I), "BSD-2-Clause"),
    (re.compile(r"eclipse public license.*2", re.I), "EPL-2.0"),
]

LICENCE_FILE = re.compile(r"^(LICEN[CS]E|COPYING|NOTICE|UNLICENSE)([-_.].*)?$", re.I)
COORD = re.compile(r"([A-Za-z0-9_.\-]+):([A-Za-z0-9_.\-]+):([^\s:]+)(?: -> ([^\s]+))?")


def text_id(content: str, hint: str) -> str:
    digest = hashlib.sha256(content.encode()).hexdigest()[:10]
    slug = re.sub(r"[^a-z0-9]+", "-", hint.lower()).strip("-")[:32] or "text"
    return f"{slug}-{digest}"


class Texts:
    """De-duplicated licence and notice texts, keyed by content."""

    def __init__(self) -> None:
        self.items: dict[str, str] = {}

    def add(self, content: str, hint: str) -> str:
        content = content.replace("\r\n", "\n").strip() + "\n"
        tid = text_id(content, hint)
        self.items[tid] = content
        return tid


# Android -----------------------------------------------------------------------------------------

def resolved_maven() -> list[tuple[str, str, str]]:
    out = subprocess.run(
        ["./gradlew", "-q", "--console=plain", ":app:dependencies", "--configuration", "releaseRuntimeClasspath"],
        cwd=ANDROID, check=True, capture_output=True, text=True,
    ).stdout
    coords: set[tuple[str, str, str]] = set()
    for line in out.splitlines():
        if "project :" in line:
            continue
        m = COORD.search(line)
        if not m:
            continue
        group, artifact, version, override = m.groups()
        version = (override or version).rstrip("*").strip()
        if version.startswith("project"):
            continue
        coords.add((group, artifact, version))
    # Gradle resolves one version per module; a module seen twice is a requested version printed
    # before its conflict resolution, so the highest one is the version that ships.
    resolved: dict[tuple[str, str], str] = {}
    for group, artifact, version in coords:
        current = resolved.get((group, artifact))
        if current is None or version_key(version) > version_key(current):
            resolved[(group, artifact)] = version
    return sorted((g, a, v) for (g, a), v in resolved.items())


def version_key(version: str) -> tuple:
    return tuple(int(part) if part.isdigit() else -1 for part in re.split(r"[.\-]", version))


def artifact_files(group: str, artifact: str, version: str) -> list[Path]:
    base = GRADLE_CACHE / group / artifact / version
    return sorted(base.glob("*/*")) if base.is_dir() else []


POM_CACHE = ROOT / "build" / "licence-poms"
REPOSITORIES = ("https://dl.google.com/dl/android/maven2", "https://repo.maven.apache.org/maven2")


def find_pom(group: str, artifact: str, version: str) -> Path | None:
    """The artifact's POM from the Gradle cache, else downloaded once from the build's repositories."""
    local = [p for p in artifact_files(group, artifact, version) if p.suffix == ".pom"]
    if local:
        return local[0]
    cached = POM_CACHE / group / f"{artifact}-{version}.pom"
    if cached.is_file():
        return cached
    path = f"{group.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}.pom"
    for repo in REPOSITORIES:
        try:
            with urllib.request.urlopen(f"{repo}/{path}", timeout=30) as response:
                cached.parent.mkdir(parents=True, exist_ok=True)
                cached.write_bytes(response.read())
                return cached
        except (urllib.error.HTTPError, urllib.error.URLError):
            continue
    return None


def _text(node: ET.Element | None, tag: str) -> str:
    child = node.find(tag) if node is not None else None
    return (child.text or "").strip() if child is not None and child.text else ""


def pom_info(group: str, artifact: str, version: str, depth: int = 0) -> dict:
    """Name, URL and licences of a POM; licences come from the closest parent declaring them."""
    pom = find_pom(group, artifact, version)
    if pom is None or depth > 5:
        return {}
    root = ET.parse(pom).getroot()
    for element in root.iter():  # drop the Maven namespace so plain tag names work
        element.tag = element.tag.rsplit("}", 1)[-1]
    info = {
        "name": _text(root, "name") or None,
        "url": _text(root, "url") or None,
        "licences": [{"name": _text(lic, "name"), "url": _text(lic, "url")} for lic in root.findall("licenses/license")],
    }
    parent = root.find("parent")
    if not info["licences"] and parent is not None:
        inherited = pom_info(_text(parent, "groupId"), _text(parent, "artifactId"), _text(parent, "version"), depth + 1)
        info["licences"] = inherited.get("licences", [])
        info["url"] = info["url"] or inherited.get("url")
    return info


def spdx_of(name: str, url: str) -> str | None:
    for pattern, spdx in SPDX_BY_NAME:
        if pattern.search(name) or pattern.search(url):
            return spdx
    return None


def packaged_notices(group: str, artifact: str, version: str, texts: Texts) -> list[str]:
    """LICENSE/NOTICE files packaged inside the artifact's jar or aar (META-INF or root)."""
    ids: list[str] = []
    for path in artifact_files(group, artifact, version):
        if path.suffix not in (".jar", ".aar"):
            continue
        try:
            with zipfile.ZipFile(path) as archive:
                for entry in archive.namelist():
                    name = entry.rsplit("/", 1)[-1]
                    if LICENCE_FILE.match(name) and not entry.endswith("/"):
                        ids.append(texts.add(archive.read(entry).decode("utf-8", "replace"), name))
                    elif entry == "classes.jar":
                        inner = zipfile.ZipFile(io.BytesIO(archive.read(entry)))
                        for sub in inner.namelist():
                            sub_name = sub.rsplit("/", 1)[-1]
                            if LICENCE_FILE.match(sub_name) and not sub.endswith("/"):
                                ids.append(texts.add(inner.read(sub).decode("utf-8", "replace"), sub_name))
        except zipfile.BadZipFile:
            continue
    return sorted(set(ids))


def android_components(texts: Texts, standard: dict[str, str]) -> list[dict]:
    families: dict[tuple[str, str, str], dict] = {}
    problems: list[str] = []
    for group, artifact, version in resolved_maven():
        if group == "io.github.bruno0416":
            continue  # the owner's included builds, listed separately
        info = pom_info(group, artifact, version)
        licences = info.get("licences", [])
        spdx = sorted({s for s in (spdx_of(l["name"], l["url"]) for l in licences) if s})
        if not spdx:
            problems.append(f"{group}:{artifact}:{version} has no recognised licence in its POM")
            continue
        key = (group, version, " OR ".join(spdx))
        family = families.setdefault(key, {
            "name": group,
            "artifacts": [],
            "version": version,
            "licence": " OR ".join(spdx),
            "url": info.get("url") or f"https://mvnrepository.com/artifact/{group}",
            "texts": sorted({standard[s] for s in spdx if s in standard}),
            "notices": set(),
        })
        family["artifacts"].append(artifact)
        family["notices"].update(packaged_notices(group, artifact, version, texts))
    if problems:
        raise SystemExit("Unresolved Android licences:\n  " + "\n  ".join(problems))
    result = []
    for family in families.values():
        family["artifacts"].sort()
        family["notices"] = sorted(n for n in family["notices"] if n not in family["texts"])
        result.append(family)
    return sorted(result, key=lambda c: (c["name"], c["version"]))


# Rust --------------------------------------------------------------------------------------------

def rust_components(texts: Texts, standard: dict[str, str]) -> list[dict]:
    result = []
    for package in shipped_crates():
        crate_dir = Path(package["manifest_path"]).parent
        files = sorted(p for p in crate_dir.iterdir() if p.is_file() and LICENCE_FILE.match(p.name))
        ids = [texts.add(p.read_text(errors="replace"), p.name) for p in files]
        if not ids and package.get("license_file"):
            lf = crate_dir / package["license_file"]
            if lf.is_file():
                ids.append(texts.add(lf.read_text(errors="replace"), lf.name))
        licence = package.get("license") or ""
        if not ids and re.search(r"\bApache-2\.0\b", licence):
            # The crate publishes no licence file: use its Apache-2.0 option, whose full text we
            # bundle (no per-project copyright line is required by that licence).
            ids.append(standard["Apache-2.0"])
        if not ids:
            raise SystemExit(f"Crate {package['name']} {package['version']} ships no licence file")
        result.append({
            "name": package["name"],
            "version": package["version"],
            "licence": package.get("license") or "See licence file",
            "url": package.get("repository") or f"https://crates.io/crates/{package['name']}",
            "texts": sorted(set(ids)),
            "notices": [],
        })
    return result


# Bundled and own ---------------------------------------------------------------------------------

def bundled_components(texts: Texts) -> list[dict]:
    result = []
    for item in BUNDLED:
        ids = [texts.add((OUT_DIR / f).read_text(), f) for f in item["files"]]
        notices = [texts.add((ROOT / n).read_text(), Path(n).name) for n in item.get("notices", [])]
        result.append({
            "name": item["name"], "version": item["version"], "licence": item["licence"],
            "url": item["url"], "texts": ids, "notices": notices, "role": item["role"],
            "author": item["author"],
        })
    return result


def own_components(texts: Texts) -> list[dict]:
    with (ROOT / "project.toml").open("rb") as fh:
        project = tomllib.load(fh)
    result = [{
        # The product name is never written into tracked technical files (ADR-0023): the app puts
        # its own name in place of this token when it reads the inventory.
        "name": APP_NAME_TOKEN, "version": project["android"]["version_name"],
        "licence": APP["licence"], "url": APP["url"],
        "texts": [texts.add((ROOT / APP["text"]).read_text(), "GPL-3.0-only")], "notices": [],
        "role": APP["role"], "author": "Bruno0416",
    }]
    for item in OWN_LIBRARIES:
        rev = subprocess.run(
            ["git", "-C", str(ROOT), "rev-parse", f":{item['path']}"],
            check=True, capture_output=True, text=True,
        ).stdout.strip()
        lib = ROOT / item["path"]
        checked_out = subprocess.run(
            ["git", "-C", str(lib), "rev-parse", "HEAD"], check=True, capture_output=True, text=True,
        ).stdout.strip()
        if checked_out != rev:
            sys.exit(f"{item['path']} is checked out at {checked_out[:7]}, but the app pins {rev[:7]}")
        result.append({
            "name": item["name"], "version": rev[:7], "licence": "Apache-2.0", "url": item["url"],
            "texts": [texts.add((lib / "LICENSE").read_text(), "Apache-2.0")],
            "notices": [texts.add((lib / "NOTICE").read_text(), f"{item['name']}-NOTICE")],
            "role": item["role"], "author": "Bruno0416",
        })
    return result


def build() -> tuple[dict, dict[str, str]]:
    texts = Texts()
    standard = {"Apache-2.0": texts.add((OUT_DIR / "Apache-2.0.txt").read_text(), "Apache-2.0")}
    inventory = {
        "generated_by": "scripts/release/licence_inventory.py",
        "groups": [
            {"id": "bundled", "components": bundled_components(texts)},
            {"id": "android", "components": android_components(texts, standard)},
            {"id": "native", "components": rust_components(texts, standard)},
            {"id": "own", "components": own_components(texts)},
        ],
    }
    return inventory, texts.items


def serialise(inventory: dict) -> str:
    return json.dumps(inventory, indent=1, sort_keys=True, ensure_ascii=False) + "\n"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("mode", choices=("write", "check"))
    args = parser.parse_args()
    inventory, texts = build()
    if args.mode == "write":
        TEXT_DIR.mkdir(parents=True, exist_ok=True)
        for old in TEXT_DIR.glob("*.txt"):
            if old.stem not in texts:
                old.unlink()
        for tid, content in texts.items():
            (TEXT_DIR / f"{tid}.txt").write_text(content)
        INVENTORY.write_text(serialise(inventory))
        counts = {g["id"]: len(g["components"]) for g in inventory["groups"]}
        print(f"Wrote {INVENTORY.relative_to(ROOT)}: {counts}, {len(texts)} texts")
        return 0
    stale = not INVENTORY.is_file() or INVENTORY.read_text() != serialise(inventory)
    stale = stale or any(
        not (TEXT_DIR / f"{tid}.txt").is_file() or (TEXT_DIR / f"{tid}.txt").read_text() != content
        for tid, content in texts.items()
    )
    if stale:
        print("Licence inventory is stale: run scripts/release/licence_inventory.py write", file=sys.stderr)
        return 1
    print("Licence inventory is current")
    return 0


if __name__ == "__main__":
    sys.exit(main())
