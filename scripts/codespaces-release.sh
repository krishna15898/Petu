#!/usr/bin/env bash
set -euo pipefail

SOURCE_ROOT="$(git rev-parse --show-toplevel)"

if [[ -f /workspaces/.petu-cache/env.sh ]]; then
  # shellcheck disable=SC1091
  source /workspaces/.petu-cache/env.sh
fi

RELEASE_TAG="${1:-v2.11.0}"
VERSION_NAME="${RELEASE_TAG#v}"
RELEASE_SHA="${EXPECTED_RELEASE_SHA:-b884b31a49fac15f2eac911309147f2dc400d9ac}"
REPO="${GITHUB_REPOSITORY:-krishna15898/Petu}"

cd "$SOURCE_ROOT"
git fetch origin main --tags
git cat-file -e "$RELEASE_SHA^{commit}"

if gh release view "$RELEASE_TAG" >/dev/null 2>&1; then
  echo "GitHub release $RELEASE_TAG already exists; refusing to overwrite it." >&2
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

# Build the exact release commit in a detached worktree. This lets the Codespace
# itself live on the devcontainer/setup branch without accidentally publishing those
# helper files as part of the app release.
WORKTREE="$(mktemp -d /workspaces/petu-release-XXXXXX)"
KEYSTORE_FILE_TMP="$(mktemp --suffix=.keystore)"
NOTES_FILE="$(mktemp --suffix=.md)"
PR_BODY_FILE="$(mktemp --suffix=.md)"

cleanup() {
  cd "$SOURCE_ROOT"
  git worktree remove --force "$WORKTREE" >/dev/null 2>&1 || true
  rm -rf "$WORKTREE"
  rm -f "$KEYSTORE_FILE_TMP" "$NOTES_FILE" "$PR_BODY_FILE"
}
trap cleanup EXIT

rmdir "$WORKTREE"
git worktree add --detach "$WORKTREE" "$RELEASE_SHA"
cd "$WORKTREE"

cat > local.properties <<EOF
sdk.dir=$ANDROID_SDK_ROOT
FITBIT_CLIENT_ID=$FITBIT_CLIENT_ID
GEMINI_API_KEY=$GEMINI_API_KEY
OPENAI_API_KEY=$OPENAI_API_KEY
EOF

printf '%s' "$KEYSTORE_BASE64" | base64 -d > "$KEYSTORE_FILE_TMP"

LATEST_ANDROID_RUN="$(
  gh api "repos/$REPO/actions/workflows/android-ci.yml/runs?per_page=1"     --jq '.workflow_runs[0].run_number // 0'
)"
export GITHUB_RUN_NUMBER="$((LATEST_ANDROID_RUN + 1))"
export PETU_VERSION_NAME="$VERSION_NAME"
export KEYSTORE_FILE="$KEYSTORE_FILE_TMP"
export KEYSTORE_PASSWORD="$RELEASE_STORE_PASSWORD"
export KEY_ALIAS="$RELEASE_KEY_ALIAS"
export KEY_PASSWORD="$RELEASE_KEY_PASSWORD"

echo "Building Petu $RELEASE_TAG from exact commit $RELEASE_SHA with versionCode $GITHUB_RUN_NUMBER"
PETU_ROOT="$WORKTREE" bash "$SOURCE_ROOT/scripts/codespaces-verify.sh"

mkdir -p "$SOURCE_ROOT/dist"
APK="$(find app/build/outputs/apk/release -maxdepth 1 -type f -name '*.apk' | head -n 1)"
test -n "$APK"
cp "$APK" "$SOURCE_ROOT/dist/petu-release.apk"

BUILD_TOOLS="$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)"
"$BUILD_TOOLS/apksigner" verify --verbose "$SOURCE_ROOT/dist/petu-release.apk"
sha256sum "$SOURCE_ROOT/dist/petu-release.apk" | tee "$SOURCE_ROOT/dist/petu-release.apk.sha256"

PR_NUMBER="${RELEASE_PR_NUMBER:-116}"
PR_TITLE="$(gh pr view "$PR_NUMBER" --repo "$REPO" --json title --jq .title)"
gh pr view "$PR_NUMBER" --repo "$REPO" --json body --jq .body > "$PR_BODY_FILE"
PREVIOUS_TAG="$(gh release view --repo "$REPO" --json tagName --jq .tagName)"

python3 .github/scripts/render_release_notes.py   --version "$RELEASE_TAG"   --pr-title "$PR_TITLE"   --pr-body-file "$PR_BODY_FILE"   --pr-number "$PR_NUMBER"   --repository "$REPO"   --previous-tag "$PREVIOUS_TAG"   --output "$NOTES_FILE"

gh release create "$RELEASE_TAG" "$SOURCE_ROOT/dist/petu-release.apk"   --repo "$REPO"   --target "$RELEASE_SHA"   --title "Petu $RELEASE_TAG"   --notes-file "$NOTES_FILE"   --latest

echo
echo "Published Petu $RELEASE_TAG"
echo "Commit: $RELEASE_SHA"
echo "APK: $SOURCE_ROOT/dist/petu-release.apk"
sha256sum "$SOURCE_ROOT/dist/petu-release.apk"
gh release view "$RELEASE_TAG" --repo "$REPO" --json url --jq .url
