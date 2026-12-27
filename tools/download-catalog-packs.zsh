#!/bin/zsh
# Usage: tools/download-catalog-packs.zsh <output-directory> [excluded-repository ...]
set -euo pipefail
root=${0:A:h:h}
"$root/gradlew" -p "$root" :universalTrackerRuntime:stageUniversalTrackerPython >&2
exec python3 "$root/tools/catalog_packs.py" "$@"
