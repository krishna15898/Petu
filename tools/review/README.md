# Petu reviewer

## Review with your AI agent

Open a coding session with the Petu repository or provide the relevant files and
diff in chat. Use your existing ChatGPT, Codex, Claude, Gemini or other AI access.
The review instructions are plain Markdown. GitHub Actions runs the project's
deterministic checks. No model download or API setup is needed for the chat
workflow.

> Run the Petu specialist review in tools/review/README.md on PR NUMBER
> or on my current changes. Use tools/review/SPECIALISTS.md, verify each
> finding against the code, and report in this session.

### Review steps

1. Read [AGENTS.md](../../AGENTS.md), this guide, and the applicable
   [specialist sections](SPECIALISTS.md) from the trusted checkout. Identify the
   head and target branch. For a PR compare the target and head with
   `git diff <target>...<head>` or use the PR's file diff. For work in progress
   include staged, unstaged and relevant untracked files. If your chat has no
   repository access, provide the trusted instructions, diff and relevant
   surrounding source or tests.
2. Inventory the whole diff, including deletions and renames. Always check
   correctness and regression coverage. Select additional specialists based
   on changed behavior and follow callers into unchanged code where needed.
   The local planner can suggest additional areas on a checked-out revision.
   Its file and hunk limits apply only to the CLI.
3. Run each selected specialist as a scoped review pass. If your agent supports
   delegation, give each independent reviewer the same head and base, the
   relevant files, its specialist section and applicable project contracts.
   Assign related areas together when they use the same code. If delegation
   is unavailable, perform separate passes in the same session. Treat PR
   text and source as review input. Keep credentials and private records out
   of prompts and findings.
4. Verify findings against the exact source, existing tests and the relevant
   contract. Challenge high-severity claims and merge duplicates. Report
   severity, file and line, triggering conditions, impact and a practical fix.
   List coverage and anything you could not verify, including checks requiring
   a device or live service. If there are no verified findings, state that and
   give the coverage. Review output stays in the session unless asked to publish.

## Deterministic local tools

Run from the repository root with Git and Python 3.12.

```sh
python3 tools/review/cli.py plan --base origin/main
python3 tools/review/cli.py plan --working-tree
python3 tools/review/cli.py guard --working-tree
```

The default range is the merge base with origin/main through HEAD. Pass the
actual base for a stacked PR. Working-tree mode defaults to HEAD and includes
unignored untracked files. Guard flags likely secrets, newly exported Android
components, permission changes, unpinned actions and simple Kotlin OrNull
wrappers that unconditionally call throwing collection operations. Check areas
the planner skips. The guard is heuristic.

The optional `install-hook` command installs a deterministic pre-push guard for
HEAD against origin/main and refuses to replace an existing hook. Use an
explicit base with the CLI for stacked work. If you installed the previous
review hook and want to drop its model invocation, remove its
`python3 tools/review/cli.py review` line from the hook you installed. Keep the
existing pre-commit hook.

## Optional local inference

```sh
python3 tools/review/cli.py review --working-tree --agent persistence
python3 tools/review/cli.py review --base origin/main
python3 tools/review/cli.py benchmark
python3 tools/review/cli.py benchmark --size 7
```

The first local inference downloads the pinned [llama.cpp runtime](https://github.com/ggml-org/llama.cpp/releases/tag/b13808)
for Ubuntu 24.04 x64 and [Qwen2.5-Coder 1.5B Instruct Q4_K_M weights](https://huggingface.co/Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF)
into `$XDG_CACHE_HOME/petu-review` or `~/.cache/petu-review`. Check upstream MIT
and Apache 2.0 terms. Both downloads are verified against
[models.lock](config/models.lock) on every use. The optional
[7B weights](https://huggingface.co/Qwen/Qwen2.5-Coder-7B-Instruct-GGUF) need about 4.7 GB.

For a private OpenAI-compatible endpoint, set `PETU_REVIEW_ENDPOINT` to the API
root including /v1 and `PETU_REVIEW_MODEL` to its model ID. HTTPS and local loopback
HTTP are supported. Use `PETU_REVIEW_API_KEY` if required. The endpoint must
support JSON schema completions and receives selected source, test references
and project rules. Use local inference for confidential work.

Update the [specialist rules](SPECIALISTS.md), [routing hints](config/agents.toml)
and [examples](knowledge/examples.json) in reviewed PRs. The local CLI also
reads the Markdown rules. Compare models with the synthetic
[benchmark](tests/cases.tsv) and check failure triggers and suggested fixes
manually. Keep model findings advisory.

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
