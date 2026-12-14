#!/usr/bin/env bash
# Reclaim disk space taken by regenerable build outputs of this repository.
#
#   scripts/maintenance/clean-build-artifacts.sh                 dry run (default): report sizes, delete nothing
#   scripts/maintenance/clean-build-artifacts.sh --apply         clean every category
#   scripts/maintenance/clean-build-artifacts.sh --apply --only rust,gradle
#   scripts/maintenance/clean-build-artifacts.sh --keep-preflight 5
#
# Categories:
#   rust       `cargo clean` on rust/Cargo.toml (the only Cargo target dir: rust/target)
#   gradle     `./gradlew clean` in android/ (app, in-repo libraries, samples, included external builds)
#   preflight  build/preflight/<sha>/ report dirs older than the newest N (default 3)
#   worktrees  agent worktrees under .claude/worktrees/ whose branch is merged into HEAD, whose tree is clean
#              and whose ignored files are only build output
#              (`git worktree remove`, never --force; the branch itself is kept)
#   legacy     build outputs of the retired Flutter snapshot (build/snap/app/{build,.dart_tool})
#
# Never touched: .git, sources, docs, design, external sources, build/deliverables, build/qa, .impeccable,
# .serena, keystores, lockfiles, ~/.cargo, ~/.gradle, the Android SDK/NDK and AVDs.
# Refuses to run while Cargo or Gradle processes are alive for this repository.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd -P)"
apply=0
only="rust,gradle,preflight,worktrees,legacy"
keep_preflight=3

while [ $# -gt 0 ]; do
  case "$1" in
    --apply) apply=1 ;;
    --dry-run) apply=0 ;;
    --only) only="$2"; shift ;;
    --only=*) only="${1#--only=}" ;;
    --keep-preflight) keep_preflight="$2"; shift ;;
    --keep-preflight=*) keep_preflight="${1#--keep-preflight=}" ;;
    -h|--help) sed -n '2,21p' "${BASH_SOURCE[0]}"; exit 0 ;;
    *) echo "unknown argument: $1" >&2; exit 2 ;;
  esac
  shift
done
case "$keep_preflight" in ''|*[!0-9]*) echo "--keep-preflight needs a number" >&2; exit 2 ;; esac

[ -f "$root/project.toml" ] && [ -d "$root/.git" ] && [ -f "$root/rust/Cargo.toml" ] \
  || { echo "refusing: $root does not look like the repository root" >&2; exit 2; }

wants() { case ",$only," in *",$1,"*) return 0 ;; *) return 1 ;; esac; }
size() { if [ -e "$1" ]; then du -sh "$1" 2>/dev/null | cut -f1; else echo "0"; fi; }
avail() { df -h "$root" | awk 'NR==2 {print $4}'; }

# Delete a directory only if it resolves inside the repository and is not a symlink.
remove_dir() {
  local target="$1"
  [ -e "$target" ] || return 0
  if [ -L "$target" ]; then echo "  skip (symlink): $target"; return 0; fi
  local real; real="$(cd "$target" && pwd -P)"
  case "$real" in "$root"/*) ;; *) echo "  skip (outside repo): $real"; return 0 ;; esac
  case "$real" in
    "$root/build/deliverables"*|"$root/build/qa"*|"$root/.git"*|"$root/design"*|"$root/docs"*) \
      echo "  skip (protected): $real"; return 0 ;;
  esac
  echo "  remove $real ($(size "$real"))"
  [ "$apply" -eq 1 ] && rm -rf --one-file-system -- "$real"
  return 0
}

# A build of this repository is running when a Cargo/Gradle process names it on its command line
# or runs inside it (cargo started from rust/ has no path in its argv). Gradle daemons outlive
# builds and are shared, so any daemon that is busy with this repository counts through its cwd.
build_running() {
  local pid cwd
  for pid in $(pgrep -f 'cargo|rustc|GradleDaemon|GradleWrapperMain|gradlew' 2>/dev/null); do
    case "$(tr '\0' ' ' < "/proc/$pid/cmdline" 2>/dev/null)" in *"$root"*) return 0 ;; esac
    cwd="$(readlink "/proc/$pid/cwd" 2>/dev/null || true)"
    case "$cwd" in "$root"|"$root"/*) return 0 ;; esac
  done
  return 1
}

if [ "$apply" -eq 1 ] && build_running; then
  echo "refusing: a Cargo or Gradle process is running for $root; wait for it to finish (or ./gradlew --stop)" >&2
  exit 1
fi

echo "repository: $root"
echo "mode:       $([ "$apply" -eq 1 ] && echo APPLY || echo "DRY RUN (pass --apply to delete)")"
echo "available before: $(avail)   project size: $(size "$root")"

if wants rust; then
  echo "[rust] rust/target: $(size "$root/rust/target")"
  if [ "$apply" -eq 1 ]; then cargo clean --manifest-path "$root/rust/Cargo.toml"; else echo "  would run: cargo clean --manifest-path rust/Cargo.toml"; fi
fi

if wants gradle; then
  echo "[gradle] android/app/build: $(size "$root/android/app/build")"
  if [ "$apply" -eq 1 ]; then (cd "$root/android" && ./gradlew --quiet clean); else echo "  would run: (cd android && ./gradlew clean)"; fi
fi

if wants preflight && [ -d "$root/build/preflight" ]; then
  echo "[preflight] build/preflight: $(size "$root/build/preflight") (keeping newest $keep_preflight)"
  # shellcheck disable=SC2012
  ls -1t "$root/build/preflight" | tail -n "+$((keep_preflight + 1))" | while read -r d; do
    remove_dir "$root/build/preflight/$d"
  done
fi

if wants worktrees && [ -d "$root/.claude/worktrees" ]; then
  echo "[worktrees] .claude/worktrees: $(size "$root/.claude/worktrees")"
  for wt in "$root"/.claude/worktrees/*/; do
    [ -d "$wt" ] || continue
    wt="${wt%/}"
    branch="$(git -C "$wt" branch --show-current 2>/dev/null || true)"
    if [ -n "$(git -C "$wt" status --porcelain 2>/dev/null)" ]; then echo "  keep (uncommitted changes): $wt"; continue; fi
    # Ignored files go with the worktree: keep it unless they are only build output.
    local_files="$(git -C "$wt" status --porcelain --ignored 2>/dev/null | sed -n 's/^!! //p' \
      | grep -vE '(^|/)(build|target|\.gradle|\.kotlin|\.dart_tool|\.cxx|node_modules)/$' || true)"
    if [ -n "$local_files" ]; then
      echo "  keep (ignored local files, e.g. $(printf '%s' "$local_files" | head -n 1)): $wt"; continue
    fi
    if [ -z "$branch" ] || ! git -C "$root" merge-base --is-ancestor "$branch" HEAD 2>/dev/null; then
      echo "  keep (branch not merged into HEAD): $wt"; continue
    fi
    echo "  remove worktree $wt ($(size "$wt"), branch $branch kept)"
    [ "$apply" -eq 1 ] && git -C "$root" worktree remove "$wt"
  done
fi

if wants legacy; then
  echo "[legacy] retired Flutter snapshot outputs"
  remove_dir "$root/build/snap/app/build"
  remove_dir "$root/build/snap/app/.dart_tool"
fi

echo "available after: $(avail)   project size: $(size "$root")"
