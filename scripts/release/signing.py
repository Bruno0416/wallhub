#!/usr/bin/env python3
"""Android signing helpers for CI. Secrets arrive ONLY through environment variables and are
never printed, put on a command line, or written anywhere but a 0600 file in $RUNNER_TEMP.

  check        names missing secrets / malformed keystore (before spending build minutes)
  materialize  rebuild the keystore from base64 (umask 077), probe alias + both passwords with
               KeyProbe.java, optionally compare the cert pin, export ANDROID_KEYSTORE_PATH
  cleanup      overwrite and delete the keystore (run in an `if: always()` step)
"""
from __future__ import annotations

import argparse
import base64
import binascii
import os
import stat
import subprocess
import sys
import tempfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lib.common import annotate, die  # noqa: E402

REQUIRED = ["ANDROID_KEYSTORE_BASE64", "ANDROID_KEYSTORE_PASSWORD", "ANDROID_KEY_ALIAS", "ANDROID_KEY_PASSWORD"]
PROBE = Path(__file__).with_name("KeyProbe.java")
KEYSTORE_FILE = "wallhub-release.keystore"
JKS_MAGIC = b"\xfe\xed\xfe\xed"


class SigningError(Exception):
    pass


def check_env(env: dict) -> bytes:
    """Validate presence and format; return decoded keystore bytes. Never echoes values."""
    missing = [n for n in REQUIRED if not env.get(n)]
    if missing:
        raise SigningError("missing signing secrets: " + ", ".join(missing))
    try:
        data = base64.b64decode("".join(env["ANDROID_KEYSTORE_BASE64"].split()), validate=True)
    except (binascii.Error, ValueError):
        raise SigningError("ANDROID_KEYSTORE_BASE64 is not valid base64") from None
    if len(data) < 64:
        raise SigningError("ANDROID_KEYSTORE_BASE64 decodes to too few bytes to be a keystore")
    if not (data.startswith(JKS_MAGIC) or data[:1] == b"\x30"):
        raise SigningError("decoded keystore is neither JKS nor PKCS12 (unexpected magic bytes)")
    return data


def write_keystore(data: bytes, directory: Path) -> Path:
    directory.mkdir(parents=True, exist_ok=True)
    old = os.umask(0o077)
    try:
        path = directory / KEYSTORE_FILE
        fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
        with os.fdopen(fd, "wb") as fh:
            fh.write(data)
    finally:
        os.umask(old)
    os.chmod(path, 0o600)
    return path


def probe(path: Path, env: dict, java: str = "java") -> str:
    penv = {"PATH": os.environ.get("PATH", ""), "HOME": os.environ.get("HOME", ""),
            "JAVA_HOME": os.environ.get("JAVA_HOME", ""),
            "KS_PATH": str(path), "KS_PASS": env["ANDROID_KEYSTORE_PASSWORD"],
            "KS_ALIAS": env["ANDROID_KEY_ALIAS"], "KEY_PASS": env["ANDROID_KEY_PASSWORD"]}
    res = subprocess.run([java, str(PROBE)], env=penv, capture_output=True, text=True)
    if res.returncode != 0:
        reason = {3: "keystore cannot be opened (wrong ANDROID_KEYSTORE_PASSWORD or unsupported format)",
                  4: "ANDROID_KEY_ALIAS not found in keystore",
                  5: "ANDROID_KEY_PASSWORD is wrong or alias has no private key"}.get(res.returncode)
        raise SigningError(reason or f"keystore probe failed (exit {res.returncode})")
    for line in res.stdout.splitlines():
        if line.startswith("CERT_SHA256="):
            return line.split("=", 1)[1].strip()
    raise SigningError("keystore probe produced no certificate fingerprint")


def materialize(env: dict, directory: Path, expected_cert: str | None = None, java: str = "java") -> tuple[Path, str]:
    data = check_env(env)
    path = write_keystore(data, directory)
    try:
        fp = probe(path, env, java)
        if expected_cert and fp != expected_cert.lower().replace(":", ""):
            raise SigningError("keystore certificate does not match ANDROID_SIGNING_CERT_SHA256 (pin)")
    except SigningError:
        cleanup(path)
        raise
    return path, fp


def cleanup(path: Path) -> bool:
    try:
        size = path.stat().st_size
        with open(path, "r+b") as fh:
            fh.write(b"\0" * size)
            fh.flush()
            os.fsync(fh.fileno())
        path.unlink()
        return True
    except FileNotFoundError:
        return False


def mode_of(path: Path) -> int:
    return stat.S_IMODE(path.stat().st_mode)


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest="cmd", required=True)
    sub.add_parser("check")
    m = sub.add_parser("materialize")
    m.add_argument("--dir", default=os.environ.get("RUNNER_TEMP") or tempfile.gettempdir())
    m.add_argument("--expect-cert-sha256", default=os.environ.get("ANDROID_SIGNING_CERT_SHA256", ""))
    m.add_argument("--require-pin", action="store_true", help="fail when no cert pin is configured (release)")
    c = sub.add_parser("cleanup")
    c.add_argument("--dir", default=os.environ.get("RUNNER_TEMP") or tempfile.gettempdir())
    ns = ap.parse_args(argv)
    try:
        if ns.cmd == "check":
            check_env(os.environ)
            print("signing secrets present and well-formed")
        elif ns.cmd == "materialize":
            if ns.require_pin and not ns.expect_cert_sha256:
                raise SigningError("ANDROID_SIGNING_CERT_SHA256 variable is not set (cert pin required for release)")
            path, fp = materialize(dict(os.environ), Path(ns.dir), ns.expect_cert_sha256 or None)
            print(f"keystore materialized (mode {oct(mode_of(path))}); signer certificate sha256={fp}")
            if env_file := os.environ.get("GITHUB_ENV"):
                with open(env_file, "a", encoding="utf-8") as fh:
                    fh.write(f"ANDROID_KEYSTORE_PATH={path}\nANDROID_SIGNER_CERT_SHA256={fp}\n")
        else:
            removed = cleanup(Path(ns.dir) / KEYSTORE_FILE)
            print("keystore removed" if removed else "no keystore to remove")
    except SigningError as exc:
        annotate("error", f"BLOCKED: {exc}")
        die(str(exc))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
