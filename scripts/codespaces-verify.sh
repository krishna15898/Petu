#!/usr/bin/env bash
set -euo pipefail

ROOT="${PETU_ROOT:-$(git rev-parse --show-toplevel)}"
cd "$ROOT"

if [[ -f /workspaces/.petu-cache/env.sh ]]; then
  # shellcheck disable=SC1091
  source /workspaces/.petu-cache/env.sh
fi

if ! command -v java >/dev/null 2>&1; then
  echo "Java is unavailable. Run: bash .devcontainer/setup-android.sh" >&2
  exit 1
fi

if ! java -version 2>&1 | head -n 1 | grep -q '"17\.'; then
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

echo "== Release-note renderer tests =="
python3 .github/scripts/test_render_release_notes.py

echo "== Fast compile preflight =="
bash scripts/preflight.sh

echo "== Full debug/lint/unit-test verification =="
./gradlew verify --stacktrace

echo "== Release/R8 candidate =="
./gradlew :app:assembleRelease --stacktrace

MAPPING="app/build/outputs/mapping/release/mapping.txt"
test -f "$MAPPING"
while IFS= read -r class_name; do
  grep -Fqx "$class_name -> $class_name:" "$MAPPING" || {
    echo "R8 changed or removed type-safe navigation route $class_name" >&2
    exit 1
  }
done <<'EOF'
com.example.petu.ui.navigation.HomeRoute
com.example.petu.feature.nutrition.ui.navigation.AnalysisRoute
com.example.petu.feature.todo.ui.navigation.TodoEditorRoute
com.example.petu.feature.notes.ui.navigation.NoteEditorRoute
com.example.petu.feature.period.ui.navigation.PeriodSymptomLogRoute
com.example.petu.feature.finance.ui.navigation.FinanceTxnEditorRoute
com.example.petu.feature.investments.ui.navigation.InstrumentEditorRoute
EOF

APK="$(find app/build/outputs/apk/release -maxdepth 1 -type f -name '*.apk' | head -n 1)"
test -n "$APK"
echo
echo "Local CI-equivalent verification passed."
echo "Release candidate: $APK"
sha256sum "$APK"
