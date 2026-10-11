#!/usr/bin/env bash
set -euo pipefail

if [[ -f /workspaces/.petu-cache/env.sh ]]; then
  source /workspaces/.petu-cache/env.sh
elif [[ -f /workspace/.petu-cache/env.sh ]]; then
  source /workspace/.petu-cache/env.sh
fi

# Explicit metadata only; preserve the caller's checkout and never overwrite assets.
[[ $# == 6 ]] || { echo 'Usage: local-release.sh SOURCE_SHA TAG VERSION_CODE BASELINE_TAG BASELINE_APK OUTPUT_DIRECTORY' >&2; exit 2; }
SOURCE_ROOT="$(git rev-parse --show-toplevel)"
SOURCE_SHA="$1"
TAG="$2"
CODE="$3"
BASELINE_TAG="$4"
BASELINE_APK="$(realpath "$5")"
OUTPUT="$(realpath -m "$6")"
[[ "$SOURCE_SHA" =~ ^[a-f0-9]{40}$ && "$TAG" =~ ^v[0-9]+\.[0-9]+\.[0-9]+(-rc\.[0-9]+\.[0-9]+)?$ && "$CODE" =~ ^[0-9]+$ ]] || exit 2
[[ -z "$(git status --porcelain --untracked-files=all)" ]] || { echo 'Commit the reviewable source first; existing changes are preserved.' >&2; exit 1; }
git cat-file -e "$SOURCE_SHA^{commit}"
[[ ! -e "$OUTPUT" ]] || { echo 'Output already exists; refusing to overwrite.' >&2; exit 1; }
[[ -f "$SOURCE_ROOT/local.properties" ]] || { echo 'Secure owner build inputs are missing from ignored local.properties.' >&2; exit 1; }
[[ "$OUTPUT/" != "$SOURCE_ROOT/"* ]] || exit 2
mkdir -p "$OUTPUT"
SCRATCH_PARENT="${PETU_WORK_ROOT:-${TMPDIR:-/tmp}}"
mkdir -p "$SCRATCH_PARENT"
WORKTREE="$(mktemp -d "$SCRATCH_PARENT/petu-local-release-XXXXXX")"
rmdir "$WORKTREE"
cleanup() {
  cd "$SOURCE_ROOT"
  # No --force: unexpected work is retained for inspection.
  git worktree remove "$WORKTREE" >/dev/null 2>&1 || true
}
trap cleanup EXIT
git worktree add --detach "$WORKTREE" "$SOURCE_SHA"
install -m 600 "$SOURCE_ROOT/local.properties" "$WORKTREE/local.properties"
cd "$WORKTREE"
export PETU_VERSION_NAME="${TAG#v}"
export GITHUB_RUN_NUMBER="$CODE"
export PETU_ROOT="$WORKTREE"
unset KEYSTORE_FILE KEYSTORE_PASSWORD KEY_ALIAS KEY_PASSWORD
[[ ! -f release.keystore ]] || { echo 'Unexpected signing file in exact source.' >&2; exit 1; }
bash scripts/codespaces-verify.sh > "$OUTPUT/local-verification.log" 2>&1
python3 .github/scripts/ci_support.py check-routes
python3 .github/scripts/ci_support.py check-jni
python3 .github/scripts/ci_support.py check-versions
mapfile -t APK < <(find app/build/outputs/apk/release -maxdepth 1 -name '*-unsigned.apk')
[[ ${#APK[@]} == 1 ]] || { echo 'Expected one unsigned minified APK.' >&2; exit 1; }
cp "${APK[0]}" "$OUTPUT/petu-release-unsigned.apk"
cp app/build/outputs/apk/debug/app-debug.apk "$OUTPUT/petu-debug.apk"
cp app/build/outputs/mapping/release/mapping.txt "$OUTPUT/mapping.txt"
# Retain exact XML evidence outside the disposable worktree, not just totals.
python3 - "$OUTPUT" <<'PY_REPORTS'
from pathlib import Path
import sys,zipfile
root=Path.cwd();destination=Path(sys.argv[1])
reports=sorted(root.glob('**/build/test-results/testDebugUnitTest/TEST-*.xml'))
reports+=sorted((root/'build-logic').glob('build/test-results/test/TEST-*.xml'))
with zipfile.ZipFile(destination/'local-unit-reports.zip','w',zipfile.ZIP_DEFLATED) as z:
    for p in reports:z.write(p,p.relative_to(root))
PY_REPORTS
python3 .github/scripts/release_delivery.py seal --directory "$OUTPUT" --tag "$TAG" --baseline-apk "$BASELINE_APK" --baseline-tag "$BASELINE_TAG"
echo 'Local verification completed. Stage explicitly with release_delivery.py draft.'
