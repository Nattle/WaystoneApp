#!/usr/bin/env bash
set -euo pipefail

remote="origin"
dry_run=false

for arg in "$@"; do
  case "$arg" in
    --dry-run) dry_run=true ;;
    *) remote="$arg" ;;
  esac
done

git fetch "$remote" --tags

highest_tag=$(
  git ls-remote --tags --refs "$remote" |
    awk '{
      sub(/^refs\/tags\//, "", $2)
      if ($2 ~ /^v[0-9]+\.[0-9]+\.[0-9]+$/) print $2
    }' |
    sort -t. -k1.2,1nr -k2,2nr -k3,3nr |
    head -n 1
)

if [[ -z "$highest_tag" ]]; then
  echo "No vX.Y.Z tags found on $remote."
  exit 1
fi

version="${highest_tag#v}"
IFS=. read -r major minor patch <<< "$version"
new_tag="v${major}.${minor}.$((10#$patch + 1))"

echo "Latest version:       $highest_tag"
echo "Proposed next version: $new_tag"

if [[ "$dry_run" == true ]]; then
  echo "Dry run: no tag was created or pushed."
  exit 0
fi

git push
git tag "$new_tag"
git push "$remote" "$new_tag"

echo "Created and pushed $new_tag"
