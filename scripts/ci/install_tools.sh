#!/usr/bin/env bash
# Install pinned lint tools (actionlint, shellcheck) into <repo>/.tools/bin with SHA-256 verification.
# Used locally and in CI. Linux x86_64 only. No global installation.
set -euo pipefail

ACTIONLINT_VERSION="1.7.12"
ACTIONLINT_SHA256="8aca8db96f1b94770f1b0d72b6dddcb1ebb8123cb3712530b08cc387b349a3d8"
SHELLCHECK_VERSION="0.12.0"
SHELLCHECK_SHA256="11b3672390576d2dc9d7172d52d51a90f917100b07e0f840a1a96bcc6bc9294e"

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
bin="$root/.tools/bin"
dl="$root/.tools/dl"
mkdir -p "$bin" "$dl"

fetch() { # url dest sha256
  local url="$1" dest="$2" sum="$3"
  if [ ! -f "$dest" ] || ! echo "$sum  $dest" | sha256sum -c --status -; then
    curl --fail --silent --show-error --location --retry 3 --output "$dest" "$url"
  fi
  echo "$sum  $dest" | sha256sum -c --status - || { echo "checksum mismatch for $dest" >&2; exit 1; }
}

if [ "$("$bin/actionlint" -version 2>/dev/null | head -n1 || true)" != "$ACTIONLINT_VERSION" ]; then
  tarball="$dl/actionlint_${ACTIONLINT_VERSION}_linux_amd64.tar.gz"
  fetch "https://github.com/rhysd/actionlint/releases/download/v${ACTIONLINT_VERSION}/actionlint_${ACTIONLINT_VERSION}_linux_amd64.tar.gz" "$tarball" "$ACTIONLINT_SHA256"
  tar -xzf "$tarball" -C "$dl" actionlint
  install -m 0755 "$dl/actionlint" "$bin/actionlint"
fi

if [ "$("$bin/shellcheck" --version 2>/dev/null | sed -n '2p' || true)" != "version: ${SHELLCHECK_VERSION}" ]; then
  tarball="$dl/shellcheck-v${SHELLCHECK_VERSION}.linux.x86_64.tar.gz"
  fetch "https://github.com/koalaman/shellcheck/releases/download/v${SHELLCHECK_VERSION}/shellcheck-v${SHELLCHECK_VERSION}.linux.x86_64.tar.gz" "$tarball" "$SHELLCHECK_SHA256"
  tar -xzf "$tarball" -C "$dl" "shellcheck-v${SHELLCHECK_VERSION}/shellcheck"
  install -m 0755 "$dl/shellcheck-v${SHELLCHECK_VERSION}/shellcheck" "$bin/shellcheck"
fi

"$bin/actionlint" -version | head -n1
"$bin/shellcheck" --version | sed -n '2p'
