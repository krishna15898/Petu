#!/usr/bin/env bash
set -euo pipefail

ROOT="${PETU_ROOT:-$(git rev-parse --show-toplevel)}"
cd "$ROOT"

if [[ -f /workspaces/.petu-cache/env.sh ]]; then
  # shellcheck disable=SC1091
  source /workspaces/.petu-cache/env.sh
elif [[ -f /workspace/.petu-cache/env.sh ]]; then
  source /workspace/.petu-cache/env.sh
fi

if ! command -v java >/dev/null 2>&1; then
  echo "Java is unavailable. Run: bash .devcontainer/setup-android.sh" >&2
  exit 1
fi

JAVA_VERSION_OUTPUT="$(java -version 2>&1)"
# JAVA_TOOL_OPTIONS may print configured proxy/TLS options before the version.
# Read complete output; a first-line check falsely rejects the correct JDK.
if [[ "$JAVA_VERSION_OUTPUT" != *'version "17.'* ]]; then
  echo "Petu verification must use JDK 17 to match Android CI." >&2
  echo "Current Java:" >&2
  java -version >&2 || true
  echo "Run: bash .devcontainer/setup-android.sh" >&2
  exit 1
fi

if [[ -z "${ANDROID_SDK_ROOT:-}" || ! -d "${ANDROID_SDK_ROOT:-}" ]]; then
  echo "Android SDK is unavailable. Run: bash .devcontainer/setup-android.sh" >&2
  exit 1
fi

echo "== Codespaces build resources =="
echo "CPU: $(nproc 2>/dev/null || echo unknown)"
if command -v free >/dev/null 2>&1; then
  free -h
fi

# Codespaces can have materially less RAM than GitHub-hosted Android runners.
# Keep the verification semantics identical while limiting concurrency and avoiding
# a long-lived 3 GiB daemon plus parallel Kotlin/lint workers being OOM-killed.
GRADLE_COMMON_ARGS=(
  --stacktrace
  --no-daemon
  --no-parallel
  --max-workers=2
  "-Dorg.gradle.jvmargs=-Xmx2304m -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8"
  "-Pkotlin.compiler.execution.strategy=in-process"
)

run_gradle() {
  ./gradlew "$@" "${GRADLE_COMMON_ARGS[@]}"
}

record_evidence() { python3 tools/review/cli.py record "$1"; }
record_evidence start
trap 'if [[ $? != 0 ]]; then record_evidence failed; fi' EXIT

echo "== All delivery/helper tests =="
python3 -m unittest discover -s .github/scripts -p 'test_*.py'
python3 -m unittest discover -s tools/review/tests
record_evidence helpers

echo "== Release runtime dependency verification =="
export PETU_INVENTORY="$ROOT/build/petu-runtime.tsv"
mkdir -p "$ROOT/build"
run_gradle --no-configuration-cache -I tools/review/inventory.gradle :app:petuInventory
python3 tools/review/cli.py sbom "$PETU_INVENTORY" \
  --baseline tools/review/config/runtime-checksums.tsv > "$ROOT/build/petu-sbom.json"
record_evidence dependencies

echo "== Fast compile preflight =="
./gradlew --stop >/dev/null 2>&1 || true
run_gradle preflight
record_evidence compile

echo "== Full debug/unit-test verification (lint: bash scripts/lint.sh) =="
./gradlew --stop >/dev/null 2>&1 || true
run_gradle verify
record_evidence tests

echo "== Release/R8 candidate =="
./gradlew --stop >/dev/null 2>&1 || true
run_gradle :app:assembleRelease
record_evidence release
echo "== Complete local lint =="
run_gradle lintLocal
record_evidence lint
python3 .github/scripts/ci_support.py check-jni
record_evidence jni
if [[ -n "${GITHUB_RUN_NUMBER:-}" && -n "${PETU_VERSION_NAME:-}" ]]; then
  python3 .github/scripts/ci_support.py check-versions
fi

MAPPING="app/build/outputs/mapping/release/mapping.txt"
test -f "$MAPPING"
while IFS= read -r class_name; do
  grep -Fqx "$class_name -> $class_name:" "$MAPPING" || {
    echo "R8 changed or removed type-safe navigation route $class_name" >&2
    exit 1
  }
done <<'EOF'
com.mrperfectlyfine.petu.ui.navigation.HomeRoute
com.mrperfectlyfine.petu.ui.settings.LegalDocument
com.mrperfectlyfine.petu.feature.nutrition.ui.navigation.AnalysisRoute
com.mrperfectlyfine.petu.feature.period.ui.navigation.PeriodSymptomLogRoute
com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinanceTxnEditorRoute
com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinanceAnalysisRulesRoute
EOF
record_evidence navigation

APK="$(find app/build/outputs/apk/release -maxdepth 1 -type f -name '*.apk' | head -n 1)"
test -n "$APK"
python3 .github/scripts/verify_native_alignment.py "$APK"
record_evidence alignment
record_evidence finish
trap - EXIT
echo
echo "Local CI-equivalent verification passed."
echo "Release candidate: $APK"
sha256sum "$APK"
