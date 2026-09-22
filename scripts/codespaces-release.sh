#!/usr/bin/env bash
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
cd "$ROOT"

RELEASE_TAG="${1:-v2.11.0}"
VERSION_NAME="${RELEASE_TAG#v}"
EXPECTED_SHA="${EXPECTED_RELEASE_SHA:-b884b31a49fac15f2eac911309147f2dc400d9ac}"

if [[ "$(git branch --show-current)" != "main" ]]; then
  echo "Release publication must run from main." >&2
  exit 1
fi

git fetch origin main --tags
git pull --ff-only origin main

CURRENT_SHA="$(git rev-parse HEAD)"
if [[ "$CURRENT_SHA" != "$EXPECTED_SHA" && -z "${ALLOW_NEWER_MAIN:-}" ]]; then
  echo "main is $CURRENT_SHA, expected $EXPECTED_SHA." >&2
  echo "If a newer intentional main should be released, rerun with ALLOW_NEWER_MAIN=1 after reviewing it." >&2
  exit 1
fi

if ! git diff --quiet || ! git diff --cached --quiet; then
  echo "Working tree is not clean." >&2
  exit 1
fi

required=(
  FITBIT_CLIENT_ID
  GEMINI_API_KEY
  OPENAI_API_KEY
  KEYSTORE_BASE64
  RELEASE_STORE_PASSWORD
  RELEASE_KEY_ALIAS
  RELEASE_KEY_PASSWORD
)
missing=()
for name in "${required[@]}"; do
  [[ -n "${!name:-}" ]] || missing+=("$name")
done
if (("${#missing[@]}" > 0)); then
  printf 'Missing Codespaces secrets: %s\n' "${missing[*]}" >&2
  exit 1
fi

if gh release view "$RELEASE_TAG" >/dev/null 2>&1; then
  echo "GitHub release $RELEASE_TAG already exists; refusing to overwrite it." >&2
  exit 1
fi

cat > local.properties <<EOF
sdk.dir=$ANDROID_SDK_ROOT
FITBIT_CLIENT_ID=$FITBIT_CLIENT_ID
GEMINI_API_KEY=$GEMINI_API_KEY
OPENAI_API_KEY=$OPENAI_API_KEY
EOF

KEYSTORE_FILE_TMP="$(mktemp --suffix=.keystore)"
NOTES_FILE="$(mktemp --suffix=.md)"
PR_BODY_FILE="$(mktemp --suffix=.md)"
trap 'rm -f "$KEYSTORE_FILE_TMP" "$NOTES_FILE" "$PR_BODY_FILE"' EXIT
printf '%s' "$KEYSTORE_BASE64" | base64 -d > "$KEYSTORE_FILE_TMP"

LATEST_ANDROID_RUN="$(
  gh api "repos/${GITHUB_REPOSITORY:-krishna15898/Petu}/actions/workflows/android-ci.yml/runs?per_page=1"     --jq '.workflow_runs[0].run_number // 0'
)"
export GITHUB_RUN_NUMBER="$((LATEST_ANDROID_RUN + 1))"
export PETU_VERSION_NAME="$VERSION_NAME"
export KEYSTORE_FILE="$KEYSTORE_FILE_TMP"
export KEYSTORE_PASSWORD="$RELEASE_STORE_PASSWORD"
export KEY_ALIAS="$RELEASE_KEY_ALIAS"
export KEY_PASSWORD="$RELEASE_KEY_PASSWORD"

echo "Building Petu $RELEASE_TAG from $CURRENT_SHA with versionCode $GITHUB_RUN_NUMBER"
bash scripts/codespaces-verify.sh

mkdir -p dist
APK="$(find app/build/outputs/apk/release -maxdepth 1 -type f -name '*.apk' | head -n 1)"
test -n "$APK"
cp "$APK" dist/petu-release.apk

BUILD_TOOLS="$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)"
"$BUILD_TOOLS/apksigner" verify --verbose dist/petu-release.apk
sha256sum dist/petu-release.apk | tee dist/petu-release.apk.sha256

PR_NUMBER="${RELEASE_PR_NUMBER:-116}"
PR_TITLE="$(gh pr view "$PR_NUMBER" --json title --jq .title)"
gh pr view "$PR_NUMBER" --json body --jq .body > "$PR_BODY_FILE"
PREVIOUS_TAG="$(gh release view --json tagName --jq .tagName)"

python3 .github/scripts/render_release_notes.py   --version "$RELEASE_TAG"   --pr-title "$PR_TITLE"   --pr-body-file "$PR_BODY_FILE"   --pr-number "$PR_NUMBER"   --repository "${GITHUB_REPOSITORY:-krishna15898/Petu}"   --previous-tag "$PREVIOUS_TAG"   --output "$NOTES_FILE"

gh release create "$RELEASE_TAG" dist/petu-release.apk   --target "$CURRENT_SHA"   --title "Petu $RELEASE_TAG"   --notes-file "$NOTES_FILE"   --latest

echo
echo "Published Petu $RELEASE_TAG"
echo "Commit: $CURRENT_SHA"
echo "APK: dist/petu-release.apk"
sha256sum dist/petu-release.apk
gh release view "$RELEASE_TAG" --json url --jq .url
