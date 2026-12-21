#!/usr/bin/env bash
# Build the known Afsm revision without changing its checkout or the user's Maven Local.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
source_repo="${1:-$root/../Afsm}"
revision=e5999d258b60437a68b79d3b9b8969fe9f63ef7a
if [[ -z "${ANDROID_HOME:-}" && -f "$root/local.properties" ]]; then
    ANDROID_HOME=$(sed -n 's/^sdk.dir=//p' "$root/local.properties" | head -n 1)
    export ANDROID_HOME
fi
: "${ANDROID_HOME:?Set ANDROID_HOME or sdk.dir in local.properties first.}"
if ! git -C "$source_repo" cat-file -e "$revision^{commit}" 2>/dev/null; then
    printf 'Afsm commit %s required. Run %s /path/to/Afsm\n' "$revision" "$0" >&2
    exit 1
fi
mkdir -p "$root/.local"
stage="$(mktemp -d "$root/.local/source.XXXXXXXX")"
trap 'rm -r -- "$stage"' EXIT
git -C "$source_repo" archive "$revision" | tar -x -C "$stage"
repo="$root/.local/m2"
"$stage/gradlew" -p "$stage" "-Dmaven.repo.local=$repo" publishToMavenLocal
"$stage/gradlew" -p "$stage/afsm-graph-gradle-plugin" "-Dmaven.repo.local=$repo" publishToMavenLocal
printf 'Afsm %s is ready in %s\n' "$revision" "$repo"
