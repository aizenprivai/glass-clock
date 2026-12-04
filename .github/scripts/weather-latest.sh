#!/usr/bin/env bash
# Prepares the rolling release "weather-latest" (README link
# releases/download/weather-latest/glass-weather.apk, never needs editing): picks the official
# release, downloads its APK as glass-weather.apk and deletes the old weather-latest.
# The next workflow step (softprops/action-gh-release) publishes it again.
# Usage: weather-latest.sh [weather-vX.Y]   (default: the highest weather-vX.Y release)
# Outputs (GITHUB_OUTPUT): tag, version, apk. The tag goes on the running commit: the
# workflow token may not tag an older one (403).
set -euo pipefail
repo="$GITHUB_REPOSITORY"
tag="${1:-}"
if [ -z "$tag" ]; then
  tag=$(gh api "repos/$repo/releases?per_page=100" \
    --jq '.[] | select(.draft|not) | select(.prerelease|not) | .tag_name' |
    grep -E '^weather-v[0-9]+\.[0-9]+$' | sort -t. -k1.10,1n -k2,2n | tail -1)
fi
dir="$RUNNER_TEMP/weather-latest"
rm -rf "$dir" && mkdir -p "$dir"
gh release download "$tag" --repo "$repo" --pattern '*.apk' --dir "$dir"
mv "$dir"/*.apk "$dir/glass-weather.apk"
gh release delete weather-latest --repo "$repo" --cleanup-tag --yes 2>/dev/null || true
{
  echo "tag=$tag"
  echo "version=${tag#weather-v}"
  echo "apk=$dir/glass-weather.apk"
} >> "$GITHUB_OUTPUT"
echo "weather-latest -> $tag"
