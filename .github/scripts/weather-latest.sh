#!/usr/bin/env bash
# Points the rolling release "weather-latest" at an official Glass Weather release, so README
# links (releases/download/weather-latest/glass-weather.apk) never need editing.
# Usage: weather-latest.sh [weather-vX.Y]   (default: the highest weather-vX.Y release)
# Never marked "latest": that stays Glass Clock's. The app's update check ignores this tag.
set -euo pipefail
repo="$GITHUB_REPOSITORY"
tag="${1:-}"
if [ -z "$tag" ]; then
  tag=$(gh api "repos/$repo/releases?per_page=100" \
    --jq '.[] | select(.draft|not) | select(.prerelease|not) | .tag_name' |
    grep -E '^weather-v[0-9]+\.[0-9]+$' | sort -t. -k1.10,1n -k2,2n | tail -1)
fi
v="${tag#weather-v}"
dir=$(mktemp -d)
gh release download "$tag" --repo "$repo" --pattern '*.apk' --dir "$dir"
mv "$dir"/*.apk "$dir/glass-weather.apk"
sha=$(gh api "repos/$repo/git/ref/tags/$tag" --jq .object.sha)
gh release delete weather-latest --repo "$repo" --cleanup-tag --yes 2>/dev/null || true
gh release create weather-latest "$dir/glass-weather.apk" --repo "$repo" --target "$sha" \
  --title "Glass Weather — latest ($v)" --latest=false \
  --notes "Always the newest Glass Weather: same APK as [$tag](https://github.com/$repo/releases/tag/$tag). All versions: https://github.com/$repo/releases?q=weather-v1"
echo "weather-latest -> $tag"
