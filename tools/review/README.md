# Petu reviewer

Run from the repository root using Python 3.12 and Git. The first local inference
downloads the pinned [llama.cpp runtime](https://github.com/ggml-org/llama.cpp/releases/tag/b13808)
for Ubuntu 24.04 x64 and the [Qwen2.5-Coder 1.5B Instruct Q4_K_M weights](https://huggingface.co/Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF)
into `$XDG_CACHE_HOME/petu-review` or `~/.cache/petu-review`. Check the upstream
MIT and Apache 2.0 terms. Both archives are checked against the SHA-256 pins in
[models.lock](config/models.lock) on every use. No weights enter Petu builds.

## Local usage

```sh
python3 tools/review/cli.py plan --base origin/main
python3 tools/review/cli.py guard --working-tree
python3 tools/review/cli.py review --working-tree --agent persistence
python3 tools/review/cli.py review --base origin/main
python3 tools/review/cli.py benchmark
python3 tools/review/cli.py benchmark --size 7
```

The default range is the merge base with origin/main through HEAD. Pass the
actual base for a stacked PR. Working-tree mode defaults to HEAD and includes
unignored untracked files. Review only trusted local checkouts. Inspect the
plan before using a remote endpoint. Guard flags likely secrets, newly exported
Android components, permission changes, unpinned actions and simple Kotlin
OrNull wrappers that unconditionally call throwing collection operations. Review its skips
manually. It is a heuristic and cannot certify the absence of secrets.

The optional `install-hook` command installs a new pre-push hook for HEAD against
origin/main. It refuses to replace existing hooks. Guard alerts and tool startup
errors stop this optional hook. Model findings stay advisory. For stacked work
use the CLI with an explicit base instead. Keep the existing pre-commit hook.

For a private OpenAI-compatible endpoint set `PETU_REVIEW_ENDPOINT` to its
HTTPS API root including /v1 and `PETU_REVIEW_MODEL` to its model ID. Local
loopback HTTP is also supported. Use `PETU_REVIEW_API_KEY` only if required.
The endpoint must support structured JSON schema completions. This explicitly
sends selected source, test references and project rules to that server.
Use local inference for confidential work. CI always uses local CPU inference.

## Workflow and maintenance

The main-branch workflow handles PR opens, updates, reopens and draft transitions.
Closing cancels outstanding work. Manual runs on main accept a PR number and
optional specialist. Rerun all jobs together because artifacts are attempt-specific.
The planner reads the live PR and Git merge base. Each worker recomputes and
checks the manifest, then reviews disjoint tasks. Drafts get up to six tasks on
one worker. Ready PRs get up to 90 tasks across three workers. Workers share fifteen minutes of inference time with a twelve-minute limit per worker. Each call allows up to 256 output tokens and 100 seconds. Binary files, deleted-only hunks, oversized
input, sensitive paths, truncation and failed calls reduce coverage.

The publisher reads bounded JSON from the producer run, checks the live head,
base and draft status and updates one bot comment. Only categories, locations
and fixed guidance reach the public report. The detailed local CLI includes
quoted evidence and proposed fixes. Keep that output private. Incomplete
results require manual follow-up. Missing reports can mean a failed planner,
an Actions restriction or disabled write permissions. Check both workflow runs.
No signing, merge, release or Android CI permissions are needed by reviewers.

Edit [specialists](config/agents.toml) and [examples](knowledge/examples.json)
through reviewed PRs. For accepted findings add a regression case and link the
owning rule. Prefer deterministic guards when possible. The tab-separated
[benchmark](tests/cases.tsv) contains agent, expected severity or clean label,
expected failure keywords and synthetic Kotlin. Keyword matches are a proxy.
Review actual triggers and fixes manually. Compare both model sizes on the same
cases, record runtime, invalid responses, false positives and missed defects.
The [7B weights](https://huggingface.co/Qwen/Qwen2.5-Coder-7B-Instruct-GGUF)
require about 4.7 GB of disk space. Keep findings advisory during the first 20
PRs. Reassess at 80% actionable precision and high-severity recall, below 5%
duplicates and a typical ten minutes or less. Require owner approval for gates.

## Local evidence and supply chain

```sh
python3 tools/review/cli.py verification
python3 tools/review/cli.py readiness --pr 190
python3 tools/review/cli.py notes --pr 190
python3 tools/review/cli.py release v2.20.0
```

Use `verification --device passed`, `blocked`, `failed` or `not-applicable` after the local gate to record a manual device attestation. Replace examples with the target PR and tag. The GitHub commands require an
authenticated gh CLI and use read-only APIs. Readiness fetches the merge ref
from origin and downloads the owner candidate to temporary storage for integrity
checks. Review draft notes before publication. The local evidence file is an
unsigned attestation. Verify the same revision after changes.

Generate the runtime inventory on a trusted local checkout with the normal SDK
and JDK. Choose a private file outside Git for INVENTORY. The local gate compares SHA-256 values against the reviewed baseline and writes build/petu-sbom.json.

```sh
PETU_INVENTORY="$INVENTORY" ./gradlew --no-configuration-cache -I tools/review/inventory.gradle :app:petuInventory
python3 tools/review/cli.py sbom "$INVENTORY"
python3 tools/review/cli.py sbom "$INVENTORY" --baseline tools/review/config/runtime-checksums.tsv
```

Review missing notices and validate hashes against trusted upstream records
before updating the baseline. Store unique TSV lines in bytewise sort order. The last command rejects added, removed and changed
artifacts. This snapshot covers externally resolved release runtime artifacts.
It excludes build plugins and cannot prove licensing or alert closure.

Use `python3 tools/review/cli.py reconcile PRIVATE_FILE` to compare a private
JSON export with GitHub. Supply an array of records with id, pr, head and
complete. Omit pr for external checks. Review the resulting recommendations
in the private tracker. This command never contacts Notion or changes status.

## Device checks

Follow the [two-device lab](../../scripts/two-device/README.md) with synthetic
records. After exercising the flow, assert exact Alice and Bob labels and take
screenshots. Repeat after restarting the devices. Replace the sample text.

```sh
python3 tools/review/device.py pair 'Sent' 'Received' settlement
python3 tools/review/device.py compare "$BEFORE" "$AFTER" --tolerance 0.01 > "$REPORT"
```

The comparison uses ImageMagick identify and compare. The threshold is the
fraction of differing pixels. A larger change exits 1 and still produces the
HTML report. Keep captures and reports outside Git and inspect both screens.
