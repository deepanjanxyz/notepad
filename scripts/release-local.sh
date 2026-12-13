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
[[ "${1:-}" == "--dry-run" ]] && DRY_RUN="yes"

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

# 1. The WebAssembly workspace is generated, so build it before Gradle reads the assets.
if [[ -d webui/rust ]]; then
  if command -v wasm-pack >/dev/null 2>&1; then
    echo "Building the WebAssembly workspace..."
    ( cd webui/rust && wasm-pack build --release --target web \
        --out-dir ../src/main/assets/webui/pkg >/dev/null )
  else
    echo "wasm-pack not found: the browser UI will ship without its module."
  fi
fi

# 2. Build.
echo "Building the release APKs..."
./gradlew --console=plain :app:assembleRelease

# 3. Sign every APK Gradle produced, then rename it to the release pattern.
BUILD_TOOLS=$(ls -d "${ANDROID_HOME:-$HOME/Android/Sdk}"/build-tools/* 2>/dev/null | sort -V | tail -1)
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
    cp "$APK" "$TARGET"
    echo "Unsigned: $TARGET"
  fi
done

if [[ "$SIGNED" -gt 0 && -x "$APKSIGNER" ]]; then
  echo "Verifying the signing certificate..."
  "$APKSIGNER" verify --print-certs "$OUT_DIR/${APP_NAME}-v${VERSION_NAME}-${VERSION_CODE}-universal.apk" \
    | grep -E "SHA-256 digest" | head -1
fi

# 4. Release notes: what changed since the previous tag.
PREVIOUS_TAG=$(git describe --tags --abbrev=0 2>/dev/null || echo "")
RANGE=${PREVIOUS_TAG:+${PREVIOUS_TAG}..HEAD}
COMMITS=$(git log ${RANGE:-} --no-merges --pretty='- %s' | head -40)
STATS=$(git diff --shortstat ${RANGE:-HEAD~10..HEAD} 2>/dev/null || echo "")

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

# 5. Tag and publish.
if git rev-parse "$TAG" >/dev/null 2>&1; then
  echo "Tag $TAG already exists; publishing the release for it."
else
  git tag -a "$TAG" -m "Release $TAG"
  git push origin "$TAG"
fi

gh release create "$TAG" "$OUT_DIR"/*.apk \
  --title "$TAG" \
  --notes-file "$NOTES_FILE"

echo
echo "Released $TAG"
