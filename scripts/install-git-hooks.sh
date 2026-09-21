#!/usr/bin/env bash
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
HOOK="$ROOT/.git/hooks/pre-commit"

cat > "$HOOK" <<'HOOK_EOF'
#!/usr/bin/env bash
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
HOOK_EOF

chmod +x "$HOOK"
echo "Installed Petu pre-commit hook at $HOOK"
