#!/usr/bin/env bash
# Build the known Afsm revision without changing its checkout or the user's Maven Local.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
revision=e5999d258b60437a68b79d3b9b8969fe9f63ef7a
if (( $# > 1 )); then
    printf 'Usage: %s [path/to/Afsm]\n' "$0" >&2
    exit 2
fi
if [[ -z "${ANDROID_HOME:-}" && -f "$root/local.properties" ]]; then
    ANDROID_HOME=$(sed -n 's/^sdk.dir=//p' "$root/local.properties" | head -n 1)
    export ANDROID_HOME
fi
: "${ANDROID_HOME:?Set ANDROID_HOME or sdk.dir in local.properties first.}"
mkdir -p "$root/.local"
stage="$(mktemp -d "$root/.local/source.XXXXXXXX")"
trap 'rm -r -- "$stage"' EXIT
if (( $# == 1 )); then
    source_repo="$1"
else
    source_repo="$stage/checkout"
    printf 'Fetching Afsm %s from github.com/kez-lab/afsm\n' "$revision"
    git init --quiet "$source_repo"
    git -C "$source_repo" fetch --quiet --no-tags --depth=1 https://github.com/kez-lab/afsm.git "$revision"
fi
if ! git -C "$source_repo" cat-file -e "$revision^{commit}" 2>/dev/null; then
    printf 'Afsm commit %s required. Run %s /path/to/Afsm\n' "$revision" "$0" >&2
    exit 1
fi
mkdir "$stage/source"
git -C "$source_repo" archive "$revision" | tar -x -C "$stage/source"
repo="$root/.local/m2"
"$stage/source/gradlew" -p "$stage/source" "-Dmaven.repo.local=$repo" publishToMavenLocal
"$stage/source/gradlew" -p "$stage/source/afsm-graph-gradle-plugin" "-Dmaven.repo.local=$repo" publishToMavenLocal
printf 'Afsm %s is ready in %s\n' "$revision" "$repo"
