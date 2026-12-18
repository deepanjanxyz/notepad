#!/usr/bin/env bash
# Downloads the companion APKs the simulation installs next to the app.
#
# COMPANION_REPOS is a comma-separated list of `owner/repo` or `owner/repo@alpha`.
#   owner/repo        -> newest stable (non-prerelease) release
#   owner/repo@alpha  -> newest prerelease, falling back to the newest stable
# One APK per repository is kept: the universal build when the release has one,
# otherwise the x86_64 split, because the emulators are x86_64.
set -euo pipefail

: "${COMPANION_REPOS:=}"
: "${COMPANION_TOKEN:=}"
OUT_DIR="sim-companion"

rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR"
: > "$OUT_DIR/list.txt"

if [ -z "${COMPANION_REPOS//[[:space:]]/}" ]; then
  echo "::notice::No companion repositories configured; skipping companion installs. Set the SIMULATION_COMPANION_APPS repository variable to 'owner/repo,owner/repo@alpha' to enable them."
  exit 0
fi

export GH_TOKEN="$COMPANION_TOKEN"

pick_tag() {
  local repo="$1" channel="$2"
  # `gh release list` is newest first, so the first match is the newest release.
  if [ "$channel" = "alpha" ]; then
    gh release list --repo "$repo" --limit 50 --json tagName,isPrerelease,isDraft \
      --jq '[.[] | select(.isDraft | not) | select(.isPrerelease)][0].tagName' 2>/dev/null || true
  else
    gh release list --repo "$repo" --limit 50 --json tagName,isPrerelease,isDraft \
      --jq '[.[] | select(.isDraft | not) | select(.isPrerelease | not)][0].tagName' 2>/dev/null || true
  fi
}

IFS=',' read -ra entries <<< "$COMPANION_REPOS"
for raw in "${entries[@]}"; do
  entry="${raw//[[:space:]]/}"
  [ -z "$entry" ] && continue

  repo="$entry"
  channel="latest"
  if [[ "$entry" == *@* ]]; then
    repo="${entry%@*}"
    channel="${entry##*@}"
  fi
  if [[ ! "$repo" =~ ^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$ ]]; then
    echo "::error::'$entry' is not an owner/repo entry; fix SIMULATION_COMPANION_APPS."
    exit 1
  fi

  tag=$(pick_tag "$repo" "$channel")
  if [ -z "$tag" ] || [ "$tag" = "null" ]; then
    if [ "$channel" = "alpha" ]; then
      echo "::warning::No prerelease found in $repo; falling back to its newest stable release."
      channel="latest"
      tag=$(pick_tag "$repo" "$channel")
    fi
  fi
  if [ -z "$tag" ] || [ "$tag" = "null" ]; then
    echo "::error::No release found in $repo. Publish one, or drop it from SIMULATION_COMPANION_APPS."
    exit 1
  fi

  dir="$OUT_DIR/${repo//\//_}"
  mkdir -p "$dir"
  if ! gh release download "$tag" --repo "$repo" --pattern '*.apk' --dir "$dir" --clobber; then
    echo "::error::Could not download the APKs of $repo@$tag. A private repository needs the COMPANION_TOKEN secret."
    exit 1
  fi

  chosen=$(find "$dir" -maxdepth 1 -name '*.apk' -printf '%f\n' | sort | head -n1)
  for pattern in '*universal*.apk' '*x86_64*.apk' '*x86*.apk' '*.apk'; do
    candidate=$(find "$dir" -maxdepth 1 -name "$pattern" -printf '%f\n' | sort | head -n1)
    if [ -n "$candidate" ]; then
      chosen="$candidate"
      break
    fi
  done
  if [ -z "${chosen:-}" ]; then
    echo "::error::$repo@$tag publishes no APK asset."
    exit 1
  fi

  # Keep only the APK that will be installed, so the runner does not ship the
  # other ABI splits around as artifacts.
  find "$dir" -maxdepth 1 -name '*.apk' ! -name "$chosen" -delete
  printf '%s\t%s\t%s\t%s\n' "$repo" "$channel" "$tag" "$dir/$chosen" >> "$OUT_DIR/list.txt"
  echo "Companion $repo ($channel) $tag -> $chosen"
done

echo "Companion APKs:"
cat "$OUT_DIR/list.txt"
