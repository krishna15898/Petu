#!/usr/bin/env bash
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
HOOK="$ROOT/.git/hooks/pre-commit"

cat > "$HOOK" <<'HOOK_EOF'
#!/usr/bin/env bash
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
cd "$ROOT"

mapfile -t staged < <(git diff --cached --name-only --diff-filter=ACMR)
if [[ "${#staged[@]}" -eq 0 ]]; then
  exit 0
fi

needs_compile=false
for path in "${staged[@]}"; do
  case "$path" in
    *.kt|*.java|*.kts|*.gradle|*.toml|AndroidManifest.xml|*/AndroidManifest.xml)
      needs_compile=true
      break
      ;;
  esac
done

if [[ "$needs_compile" != true ]]; then
  exit 0
fi

echo "Petu pre-commit: running fast compilation preflight..."
bash scripts/preflight.sh
HOOK_EOF

chmod +x "$HOOK"
echo "Installed Petu pre-commit hook at $HOOK"
