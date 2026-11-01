#!/usr/bin/env bash
set -euo pipefail
printf '%s\n' 'Local Release staging is retired. Run bash scripts/codespaces-verify.sh locally, then use ready-PR CI and automatic signed publication after merge to main.' >&2
exit 1
