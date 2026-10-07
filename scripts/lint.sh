#!/usr/bin/env bash
set -euo pipefail

cd "${PETU_ROOT:-$(git rev-parse --show-toplevel)}"
./gradlew lintLocal --stacktrace --console=plain "$@"
