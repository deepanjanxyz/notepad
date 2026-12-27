#!/usr/bin/env bash
# Builds, signs, names and publishes a release from this working copy.
#
#   ./scripts/release-local.sh            # build, sign, tag, publish
#   ./scripts/release-local.sh --dry-run  # do everything except tag and publish
#
# Signing needs three values and the keystore:
#   app/keystore.jks, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD
set -euo pipefail

DRY_RUN=""
if [ "${1:-}" = "--dry-run" ]; then DRY_RUN="yes"; fi

REPO_ROOT="$(git rev-parse --show-toplevel)"
cd "$REPO_ROOT"

GRADLE_FILE="app/build.gradle.kts"
VERSION_NAME=$(grep -oP 'versionName = "\K[^"]+' "$GRADLE_FILE" | head -1)
VERSION_CODE=$(grep -oP 'versionCode = \K[0-9]+' "$GRADLE_FILE" | head -1)
APP_NAME=$(grep -oE 'rootProject\.name[[:space:]]*=[[:space:]]*"[^"]*"' settings.gradle.kts \
  | grep -oE '"[^"]*"' | tr -d '"')
[[ -n "$VERSION_NAME" && -n "$VERSION_CODE" ]] || { echo "Cannot read the version from $GRADLE_FILE"; exit 1; }

TAG="v${VERSION_NAME}"
APK_DIR="app/build/outputs/apk/release"
OUT_DIR="release-artifacts"
KEYSTORE="app/keystore.jks"

echo "Version: $VERSION_NAME ($VERSION_CODE)   tag: $TAG"

# 1. Build.
echo "Building the release APKs..."
./gradlew --console=plain :app:assembleRelease

# 2. Sign every APK Gradle produced, then rename it to the release pattern.
BUILD_TOOLS=$(printf '%s\n' "${ANDROID_HOME:-$HOME/Android/Sdk}"/build-tools/*/ | sort -V | tail -1)
BUILD_TOOLS=${BUILD_TOOLS%/}
[[ -d "$BUILD_TOOLS" ]] || { echo "Android build-tools not found"; exit 1; }
APKSIGNER="$BUILD_TOOLS/apksigner"
mkdir -p "$OUT_DIR"
rm -f "$OUT_DIR"/*.apk

SIGNED=0
for APK in "$APK_DIR"/*.apk; do
  [[ -e "$APK" ]] || continue
  BASE=$(basename "$APK" .apk)                       # app-arm64-v8a-release
  ABI=${BASE#app-}; ABI=${ABI%-release}              # arm64-v8a / universal
  TARGET="$OUT_DIR/${APP_NAME}-v${VERSION_NAME}-${VERSION_CODE}-${ABI}.apk"

  if [[ -f "$KEYSTORE" && -n "${KEYSTORE_PASSWORD:-}" && -n "${KEY_ALIAS:-}" && -n "${KEY_PASSWORD:-}" && -x "$APKSIGNER" ]]; then
    "$APKSIGNER" sign \
      --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
      --ks-pass "env:KEYSTORE_PASSWORD" --key-pass "env:KEY_PASSWORD" \
      --out "$TARGET" "$APK"
    SIGNED=$((SIGNED + 1))
  else
    if [[ -z "$DRY_RUN" ]]; then
      echo "Signing inputs are missing; refusing to publish unsigned APKs." >&2
      exit 1
    fi
    cp "$APK" "$TARGET"
    echo "Unsigned (dry run only): $TARGET"
  fi
done

if [[ "$SIGNED" -gt 0 && -x "$APKSIGNER" ]]; then
  echo "Verifying the signing certificate..."
  "$APKSIGNER" verify --print-certs "$OUT_DIR/${APP_NAME}-v${VERSION_NAME}-${VERSION_CODE}-universal.apk" \
    | grep -E "SHA-256 digest" | head -1
fi

# 3. Release notes: what changed since the previous tag.
PREVIOUS_TAG=$(git describe --tags --abbrev=0 2>/dev/null || echo "")
if [ -n "$PREVIOUS_TAG" ]; then
  COMMITS=$(git log -40 "${PREVIOUS_TAG}..HEAD" --no-merges --pretty='- %s')
  STATS=$(git diff --shortstat "${PREVIOUS_TAG}..HEAD" 2>/dev/null || echo "")
else
  COMMITS=$(git log -40 --no-merges --pretty='- %s')
  STATS=$(git diff --shortstat HEAD~10..HEAD 2>/dev/null || echo "")
fi

NOTES_FILE=$(mktemp)
{
  echo "### Changes in this release"
  echo
  [[ -n "$STATS" ]] && echo "**$STATS**"
  echo
  echo "#### Commits"
  echo
  echo "${COMMITS:-No commits since the last tag.}"
  echo
  echo "#### Proof of concept"
  echo
  echo "- Windows and browser support through Elite Memo Pro API."
  echo "- Voice notes recorded by the companion; this app asks for no microphone permission."
  echo "- Companion download: https://github.com/deepanjanxyz/EliteMemoProAPI/releases/latest"
  echo
  echo "> **Before installing:** every APK here is signed with the release certificate;"
  echo "> the companion app must be installed first for the browser and voice features."
  echo ">"
  echo "> **Heads-up:** the version name \`${VERSION_NAME}\` is not strict SemVer, so the"
  echo "> CI release workflows will refuse it. That does not affect this local release."
} > "$NOTES_FILE"

echo
echo "Artifacts in $OUT_DIR:"
ls -1 "$OUT_DIR"

if [[ -n "$DRY_RUN" ]]; then
  echo
  echo "Dry run: tag $TAG was not created and nothing was published."
  echo "Notes that would be used:"
  cat "$NOTES_FILE"
  exit 0
fi

# 4. Tag and publish.
if git show-ref --verify --quiet "refs/tags/$TAG"; then
  if [[ "$(git rev-parse "refs/tags/$TAG^{commit}")" != "$(git rev-parse HEAD)" ]]; then
    echo "Tag $TAG points to a different commit." >&2
    exit 1
  fi
else
  git tag -a "$TAG" -m "Release $TAG"
fi
git push origin "refs/tags/$TAG"

flags=(--verify-tag)
if echo "${VERSION_NAME%%+*}" | grep -qiE '(^|[.-])(alpha|beta|rc)[0-9]*([.-]|$)'; then
  flags+=(--prerelease)
fi

gh release create "$TAG" "$OUT_DIR"/*.apk "${flags[@]}" \
  --title "$TAG" \
  --notes-file "$NOTES_FILE"

echo
echo "Released $TAG"
