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

echo "== All delivery/helper tests =="
python3 -m unittest discover -s .github/scripts -p 'test_*.py'

echo "== Fast compile preflight =="
./gradlew --stop >/dev/null 2>&1 || true
run_gradle preflight

echo "== Full debug/unit-test verification (lint: bash scripts/lint.sh) =="
./gradlew --stop >/dev/null 2>&1 || true
run_gradle verify

echo "== Release/R8 candidate =="
./gradlew --stop >/dev/null 2>&1 || true
run_gradle :app:assembleRelease
echo "== Complete local lint =="
run_gradle lintLocal
python3 .github/scripts/ci_support.py check-jni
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

APK="$(find app/build/outputs/apk/release -maxdepth 1 -type f -name '*.apk' | head -n 1)"
test -n "$APK"
python3 .github/scripts/verify_native_alignment.py "$APK"
echo
echo "Local CI-equivalent verification passed."
echo "Release candidate: $APK"
sha256sum "$APK"
