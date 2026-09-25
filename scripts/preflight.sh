#!/usr/bin/env bash
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel 2>/dev/null || pwd)"
cd "$ROOT"

if [[ ! -x ./gradlew ]]; then
  chmod +x ./gradlew
fi

echo "Petu preflight: compiling production, unit-test, and androidTest sources..."
./gradlew preflight --stacktrace
