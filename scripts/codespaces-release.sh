#!/usr/bin/env bash
set -euo pipefail

# No stale version/PR defaults or direct-main hosted-era publication.
exec bash "$(dirname "$0")/local-release.sh" "$@"
