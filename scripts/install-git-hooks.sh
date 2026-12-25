#!/usr/bin/env bash
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
cd "$ROOT"
# Do not canonicalize the hook path: Git can resolve a dangling symlink.
HOOK="$(git rev-parse --git-path hooks/pre-commit)"

# Publish a complete executable atomically without replacing another hook.
python3 - "$HOOK" <<'PY'
import os
from pathlib import Path
import sys
import tempfile

hook = Path(os.path.abspath(sys.argv[1]))
body = b'''#!/usr/bin/env bash
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
cd "$ROOT"

staged="$(git diff --cached --name-only --diff-filter=ACMR)"
if [[ -z "$staged" ]]; then
  exit 0
fi

needs_compile=false
while IFS= read -r path; do
  case "$path" in
    *.kt|*.java|*.kts|*.gradle|*.toml|AndroidManifest.xml|*/AndroidManifest.xml)
      needs_compile=true
      break
      ;;
  esac
done <<< "$staged"

if [[ "$needs_compile" != true ]]; then
  exit 0
fi

echo "Petu pre-commit: running fast compilation preflight..."
bash scripts/preflight.sh
'''

if hook.parent.is_symlink() or not hook.parent.is_dir():
    sys.exit(f"Hooks directory must be an existing real directory: {hook.parent}")

with tempfile.TemporaryDirectory(prefix=".petu-hook-", dir=hook.parent) as directory:
    candidate = Path(directory) / "pre-commit"
    candidate.write_bytes(body)
    candidate.chmod(0o755)
    try:
        os.link(candidate, hook)
    except FileExistsError:
        if (not hook.is_symlink() and hook.is_file()
                and hook.read_bytes() == body and os.access(hook, os.X_OK)):
            print(f"Petu pre-commit hook already installed at {hook}")
        else:
            sys.exit(f"Existing hook left unchanged at {hook}; integrate Petu preflight manually.")
    else:
        print(f"Installed Petu pre-commit hook at {hook}")
PY
