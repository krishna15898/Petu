#!/usr/bin/env bash
set -euo pipefail
printf '%s\n' \
    'Local Release staging is retired. Run bash scripts/codespaces-verify.sh locally and use Android CI on the ready PR.' \
    'After merge, the repository owner can run Android CI on main with the full merged SHA in approve_release_sha and pr_number left empty.' \
    'See docs/super-app/SDLC.md#release-procedure for the full release procedure.' >&2
exit 1
