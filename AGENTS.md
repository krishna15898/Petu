# Working in this repo

Petu is a side project mid-refactor from a single-purpose nutrition tracker into a
modular "super app." Read `docs/super-app/00-overview.md` and `docs/super-app/PROGRESS.md`
before touching architecture — they're the source of truth for the plan and for what's
already done.
 
This is a **pre-launch side project**, not a company codebase. The rules below are
kept deliberately light. Don't add process, tooling, or ceremony beyond what's here —
save full production rigor (strict lint gates, 100% coverage, formal security review,
release signing) for the P10 hardening phase in `05-roadmap.md`, right before the
actual Play Store release. Adding it earlier just slows down a project that's still
finding its shape.

## Agent change process
 
Every AI agent making a code or product change in this repo follows the same loop:

1. **Orient before editing.** Read this file, `.claude/skills/petu/SKILL.md`,
   `docs/super-app/PROGRESS.md`, and the relevant feature/ADR docs. Check current
   `main`, the target branch, and open PRs so work is not duplicated or based on
   stale assumptions.
2. **Trace the real behavior first.** Find the production entry point, persistence
   path, tests, backup contributor, navigation/UI caller, and any external/runtime
   dependency involved. For device logs, fix the exact failing path shown by the log
   rather than guessing from the visible symptom.
3. **State the invariants before changing code.** Examples: durable Finance data stays
   local while AI request data follows the user's selected provider, split allocation edits use versioned/replay-safe revisions rather
   than mutating an already-delivered transfer in place, durable user state survives
   export/import, and read-only UI must not accidentally enable writes.
4. **Implement the smallest coherent change.** Update all affected layers in the
   same PR: code, tests, backup/restore, migrations, docs, release notes, and runtime
   dependency constraints as applicable. Do not leave known follow-up breakage for
   another agent.
5. **Run the fastest useful verification first.** Use the repo preflight/local hook
   when available, then CI. Treat CI as authoritative for Android compilation. Read
   the actual failing step/log and iterate until the latest head is green; do not call
   work complete because an older commit passed. First distinguish a code failure
   from a GitHub runner/account failure: a job that finishes in seconds with
   `steps: []`, `runner_id: 0`, and no job logs never executed the repo. If an
   unrelated GitHub-managed workflow fails the same way, do not churn application
   code to “fix” it; report the external Actions/billing/runner blocker and retry only
   after runner execution is available.
6. **Record what future agents must retain.** Before considering the task complete,
   ask: “Would a fresh agent need to know this rule, invariant, user preference,
   failure mode, or workflow decision to avoid repeating a mistake?” If yes, update
   the durable agent/docs surface in this same PR:
   - cross-cutting standing rule or user preference -> `AGENTS.md`;
   - Petu/Claude workflow procedure -> `.claude/skills/petu/SKILL.md`;
   - architecture/rationale/runtime compatibility -> the relevant ADR/shared-infra doc;
   - feature behavior contract -> `04-feature-specs/*.md`;
   - current landed/in-progress state -> `PROGRESS.md`;
   - measured CI/dev-loop improvement -> `LEARNINGS.md`.
7. **Keep agent docs signal-dense.** Do not dump one-off implementation trivia into
   AGENTS.md. Promote information only when it is a reusable rule, invariant, or
   recurring gotcha. If a standing rule changes, update or replace the old rule
   instead of appending a contradictory one.
8. **Own the review loop.** Poll PR review comments and unresolved threads while
   CI/review runs and after each push. Fix relevant findings, verify the latest
   head, and resolve satisfied threads; repeat until no actionable comments remain.
   Save accepted, reusable feedback in these instructions/the Petu skill and the
   relevant durable docs. If feedback conflicts with a saved instruction, ask the
   owner which takes precedence before making that conflicting change; continue
   independent work while waiting.
9. **Spend CI minutes deliberately.** Start work in a draft PR (or keep it local).
   Complete the planned changes, resolve current-main conflicts, run local preflight
   and useful unit tests, then push one reviewable batch and mark ready. For another
   development batch, return to draft and cancel its superseded PR run before
   pushing. Ready-head CI still owns final compilation/release verification; do not
   disable required checks or claim older green checks apply to a new head. Poll
   review reads without creating CI runs, batch compatible review fixes, and repeat
   the draft -> local checks -> push -> ready loop. Branch pushes without an open
   ready PR do not need full Actions. Concurrency cancels older runs of the same PR;
   main publication must finish safely. Track summed runner-minutes as well as wait
   time: parallel jobs shorten the latter but may increase the former.
10. **Land with a truthful PR.** Keep release notes concrete, list real device checks,
   and never claim green/buildable until the latest relevant CI run actually passed.

This loop is part of the definition of done for agent-authored changes.

`TESTING.md` is the concise test matrix: cover distinct behavior/failure boundaries
once at the lowest useful layer, reuse existing regressions, and keep lint/link
checks local. Preserve all retained-module coverage; extra Actions shards require
measured benefit in both elapsed time and runner-minutes. Keep
`docs/threat-model.md` aligned with actual trust boundaries and accepted owner
exceptions; security-review feedback conflicting with them needs an owner choice.

## Keeping this file current

When the user gives a standing instruction during a session — a preference about
process, workflow, or how to handle a recurring situation, not a one-off request —
add it to this file (or `docs/super-app/PROGRESS.md`/other docs if it fits better
there) in the same PR, without waiting to be told "add this to AGENTS.md." The goal
is that a recurring preference only needs to be said once. Keep additions as short
and light as the rest of this file — see the "pre-launch side project" note above.

Separately — and just as automatically — log any concrete improvement to *how* the
app gets built (CI/build time, dev-loop workflow, tooling changes) in
`docs/super-app/LEARNINGS.md`, in the same PR as the change, without being asked.
Include the measured before/after impact when there is one — real numbers from an
actual CI run beat an estimate. This is a different kind of doc than the rule
above: `LEARNINGS.md` is a changelog of process/performance improvements, not
standing rules to follow (those still go here, in `AGENTS.md`).

## Fast local/pre-PR compilation gate

Before opening or updating a PR, run `bash scripts/preflight.sh` whenever Kotlin,
Java, Gradle, TOML, or manifest files changed. It compiles production + unit-test +
androidTest source sets and runs the cheap architecture/source-hygiene checks, but
does not replace full CI.

Developers can run `bash scripts/install-git-hooks.sh` once to install a local
pre-commit hook that runs this preflight only for source/build changes (docs-only
commits skip it). Agent sandboxes without an Android SDK still use CI as the build
oracle. Hosted CI compiles the same source sets through parallel unit-test and
APK/R8 jobs rather than running a separate serial preflight.

## Final build verification: CI

Use a local Android SDK when available for preflight and useful unit tests before
a review-ready push. Sandboxes without one must rely on hosted compilation.
The final build gate remains GitHub Actions (`verifyModuleBoundaries`,
all module unit tests, debug/androidTest compilation, and the unsigned release/R8 candidate
all run before merge) — that's the only way to know if something actually compiles. Don't claim something builds
without having seen a green CI run. **Lint stays local:** use
`bash scripts/lint.sh` (`lintLocal`); do not add lint or release lintVital to hosted
Actions. Unit tests and APK/R8 builds run in parallel, and `verify-pr` requires
both jobs to succeed. Keep all shipped modules covered.

Gradle configuration caching is strict. Keep task actions independent of `Project`
and declare their inputs; never hide compatibility errors with warning mode. CI
version providers must remain lazy and update both manifests and BuildConfig.
Cross-run project state requires the dedicated `GRADLE_ENCRYPTION_KEY` secret;
never cache its key or Gradle's default `cc-keystore` alongside encrypted state.
Dependency submission belongs on main dependency/build-input changes plus manual
dispatch, with `--no-configuration-cache` so it generates a fresh graph.

Gradle parallel execution + build caching are on (`gradle.properties`) specifically
because of the above: every check has to round-trip through CI, so CI wall-clock
time is dev-loop time here. Keep that in mind before adding new modules/dependencies
that would slow it down without real benefit.

Because of this, keep changes to a size where a single CI failure is easy to diagnose.
Prefer several small, independently-buildable PRs over one giant one — see "Slicing"
below.

The active workflow uses standard GitHub-hosted `ubuntu-24.04` x64 runners.
The legacy `PETU_RUNNER=codespace` variable is ignored. Read `.github/AGENTS.md`
and `docs/super-app/CI-AUDIT-2026-10.md` for the current routing, caching and
promotion policy; do not revive a self-hosted route by changing that variable.
When Actions cannot allocate a runner, investigate the account/runner condition.
`bash scripts/codespaces-verify.sh` remains a manual fallback and must be
reported as **local CI-equivalent verification**, not "CI green."

Hosted Actions minutes and Codespaces allowance are separate pools. As of 2026-09,
GitHub Free personal accounts include **120 Codespaces core-hours/month + 15 GB-month
storage** (GitHub Pro: 180 core-hours + 20 GB-month). This is not 120 wall-clock hours:
a 4-core Codespace consumes 4 core-hours per active wall-clock hour, so a completely
unused Free allowance is about 30 hours on the current 4-core Petu machine. Do not
assume the whole allowance remains; check usage when switching over. Keep
`GRADLE_USER_HOME` and the Android SDK under `/workspaces/.petu-cache` so hosted
fallback builds reuse the same Gradle/SDK downloads.

Routine build failures are agent-owned work. During PR creation/update, once a real
runner executes, inspect the first compile/unit-test/R8 failure, make the smallest
correct fix, push, and rerun until the latest head passes. Do not hand ordinary lint
or compiler errors back to the owner as a TODO; only escalate genuine external
blockers, missing credentials that cannot be accessed safely, or physical-device-only
checks.

The Codespace's built-in GitHub integration token cannot write repository
Administration/Variables settings. Do not treat the resulting HTTP 403 as an
application failure. Changing billing, automatic dependency submission, or old
Actions variables is an account/repository setting operation, not a source commit.
Never paste runner, PAT, signing, or API secrets into chat or commit them.

## Module conventions

- New Gradle modules apply the `petu.*` convention plugins from `build-logic/`
  (`petu.android.library`, `petu.android.feature`, `petu.compose`, `petu.hilt`,
  `petu.room`) — don't hand-write plugin/dependency boilerplate that a convention
  plugin already provides.
- **Never hardcode a dependency coordinate or version.** Everything goes through
  `gradle/libs.versions.toml`.
- Dependency direction is one-way: `:feature:*` → `:core:*`, never the reverse;
  `:feature:*` never depends on another `:feature:*`. The root
  `verifyModuleBoundaries` task enforces this in CI; do not weaken it to make a
  dependency convenient.
- Cross-module return types use `AppResult`/`AppError` (`:core:common`). Plain
  `kotlin.Result` is fine *inside* a single module.
- New screens/features use `PetuViewModel<State, Effect>` (`:core:ui`), not a bespoke
  ViewModel base. Compose screens collect long-lived state with
  `collectAsStateWithLifecycle()`.
- Package names such as `domain` and `data` are organizational inside one feature,
  not a promise of a multi-layer Clean Architecture boundary. Do not create DTO/entity
  mapping layers just to satisfy folder names; enforce the boundaries that matter at
  Gradle-module and external-I/O seams.
- Routes are type-safe `@Serializable` classes/objects (`ui/navigation/NavRoutes.kt`),
  not string constants.

## Audit decisions that are intentionally deferred

The 2026-09 audit deferred baked-key changes. The owner later revised Finance
model routing as recorded below:

- **AI provider secrets in owner-produced builds:** keep the current baked-key
  behavior plus per-device overrides unless the owner explicitly revisits it.
- **Selected AI model (owner change 2026-10-06):** all Petu AI tasks, including
  `finance.categorize` and `finance.extract_title`, honor the app-wide selected model.
  Selecting an online model permits the relevant transaction text to be sent to that
  provider; selecting a downloaded local model keeps inference on-device. There is no
  cross-provider fallback. Normal tasks ignore legacy per-task overrides. Durable
  jobs pin the selection when queued; explicit Retry captures the current model and
  a fresh generation. The Finance capture consent copy must disclose this clearly.

Other audit follow-ups that genuinely need external evidence or an owner decision
belong in `PROGRESS.md` rather than being guessed (notably the final package-id
rename and physical-device acceptance).

## Error handling

Fail fast on app errors. Never automatically retry failed network, AI, download,
backup, ingestion or sharing operations, including JSON-repair inference. Preserve
saved inputs and useful errors; only an explicit user Retry starts another attempt.
New work and resuming genuinely interrupted work may run automatically, but startup,
connectivity changes, periodic workers and import must not revive failed work.
Check/renew expired credentials before a later explicit attempt; never replay the
failed API request. Fail-fast workers must persist and surface failures with a
usable user retry path. Streaming and HTTP errors must give the same quota/auth
guidance, and one failed item must not block unrelated new work. Device-local failure
gates must survive process restart and clear only on explicit Retry; document deliberate
backup exclusions for network-specific state. Retain the last retry handle until a remote change succeeds; a failed synced-item deletion must not discard its local record.

## User-facing copy and controls

Spends remembers corrections only after explicit user review. Its generated analysis
prompts must be visible and editable in **Analysis Rules**; never regenerate over a
saved user edit. Persist rules and their version history in Finance's database and
backup payload. Rule changes apply to future captures; existing spends retain the
exact applied prompt versions and manual corrections. The rule editor exposes the
message format and full prompt, defaults to all four analysis fields, and omits
scope/sender/source/field/priority/example/test controls. Back while typing clears
focus and dismisses the keyboard before dismissing the editor. Analysis status must
follow persisted results without overwriting unsaved edits or showing conflicting
progress/failure/review banners.

The owner removed ChatGPT account sign-in from product UI (2026-10-07, ADR-011).
Show ChatGPT for OpenAI API-key access, alongside Gemini, Claude and Local.
Do not offer account login/consent controls or automatically replace a persisted
account selection with API billing. Existing selections/pinned jobs and encrypted
legacy credentials remain separate; changing providers requires an explicit choice.
Deleting a selected local model also retains its selection until the user downloads
it again or chooses another model. Never promise Free-plan inference entitlement.

Keep normal product UI focused on what a feature does, what the user needs to do,
and the visible consequence. Avoid exposing implementation details such as install
IDs, cryptographic keys/fingerprints, storage formats, queue mechanics, parser
internals, or similar jargon unless the user needs that detail for a concrete
decision or troubleshooting step. Technical detail belongs in engineering docs and
logs, not routine screen copy.

Spends home is intentionally **monthly-only in the visible UI for now**. Weekly
aggregation may remain dormant in the range logic, but do not re-add a Week/Month
control until the deferred roadmap follow-up is picked up.

Primary clickable controls inside Petu mini-apps (filled/outlined pill CTAs,
date/action pills, and floating action buttons) use the current theme accent rather
than hardcoded dark/neutral styling. Use the shared `PetuPillButton` for primary
actions and `PetuOutlinedPillButton` for secondary actions instead of hand-styling
screen-local pills. Even the outlined variant carries a light theme-tinted background
(rather than a bare white button), so primary/secondary actions feel like one system.
Destructive/back/navigation controls keep their semantic or neutral treatment.

Reuse same-purpose controls across mini-apps and the shell; follow the component
matrix in `docs/super-app/03-shared-infra.md` §3. Use `PetuSelectField`/`PetuSelectMenu`
with field-width popups, `PetuEditableRow` for inline value editing and
`PetuActionButton` for slot-based actions. Never present Save/Cancel/Retry/Download
as bare clickable text: use a visible themed button or a labelled icon button with
at least a 48dp hit area. Ordinary selectable/navigation rows and calendar cells
remain rows/cells. The root shell owns and consumes system/bottom-bar insets;
embedded Scaffolds use zero content insets and editable pages apply residual IME
padding once. Dialog/sheet windows own their insets. Check large fonts, theme accents,
RTL, keyboard geometry and accessibility on a phone for visual changes. Button
padding/icons participate in width measurement: wrap grouped controls rather than
clipping date-picker selectors/navigation to fit a narrow or large-font header.

Local capabilities describe the exact downloaded artifact and implemented runtime,
not the model family alone. Gemma 4 E2B supports text and image through LiteRT-LM's
native CPU vision path; other current local entries are text-only. Disable Nutrition
camera/gallery actions for a text-only selection, retaining text/voice/saved meals.
Validate capability again when queuing/executing; do not discard images or switch
providers on failure. Native phone inference remains a device acceptance check.
Vision requests may contain only images with instructions in the system prompt
(Nutrition's actual worker payload). Test that caller shape when adding capabilities;
do not invent a mandatory text part at the provider boundary.
Notifications use the shared alpha-only Petu small icon from `:core:common`, not
Android's generic sync/download/error icons. Normal backup import requires an
8-character minimum password before enabling replacement.

Every matching spend rule sends the base task instructions, exact saved editable
prompt and matching message format to AI, even when fixed directives are present.
Keep generated editable prompts brief (format introduction, Category/Direction and
relevant correction lines); never duplicate schema/unit boilerplate into them.
Compact only exact old app-generated boilerplate in an editor draft. Preserve custom
prose, original saved revisions and applied-spend snapshots until an explicit save.

All mini-app date selection uses the shared `PetuDatePickerDialog`. Keep its main
calendar surface white, title/accent interactions theme-colored, and month/year as
separate directly-scrollable selectors; do not fork mini-app-specific calendar
dialogs for normal date picking.

Treat hardware/media permissions as capability-specific, not as gates for the whole
screen. When a feature has a meaningful permissionless path (text entry, system file
or gallery picker, saved data), keep that path usable and ask for the permission only
when the user chooses the capability that needs it.

Nutrition voice entry reuses Android's system speech-recognition activity and feeds
the transcript through the existing text nutrition-analysis task. Do not create a
parallel voice nutrition pipeline or add a Petu-owned `RECORD_AUDIO` permission
unless the owner explicitly decides to replace the system recognizer. Because the OS
speech provider may be cloud-backed, never label this path offline by default.

Slow **AI analysis is durable background work**, not screen-owned work.
Nutrition analysis and Finance title/category enrichment persist a
pending row first, pin the exact selected model id plus an opaque job-generation id,
then run through foreground WorkManager. Every worker must re-read the row and match
that job id before applying a result; backup restore/retry creates a fresh generation
when needed so stale WorkManager executions cannot overwrite restored or newer data.
The unique WorkManager name includes the generation id for the same reason. Keep
local inference serialized inside `LocalLlmProvider` so separate feature workers do
not drive one LiteRT-LM engine concurrently.

Nutrition photos use the same durable queue with a vision-capable selected model;
local text-only models reject images. Favourite-meal logging bypasses AI. Finance
queues either the selected online model or a downloaded selected local model.
Pinned worker execution must still enforce task routing policies. Completion
notifications are contextual/best-effort: request
`POST_NOTIFICATIONS` when a user enables/queues the background feature, but the
durable job must still finish if notification permission is denied. Meal notification
taps read the current saved state: incomplete/failed meals open today's Daily
Nutrition; completed meals open nutrient details. Confirm before deleting a meal
whose analysis is queued/running/failed, then cancel its generation.

## Backup coverage is part of every persistence change

Any PR that adds or changes **durable user state** (Room entity/column/table,
DataStore preference, app-private user file, queue/outbox/receipt, or similar) must
update backup/export+import in the same PR. Do not leave this as a later cleanup.

For each durable change:
- update the owning `BackupContributor` payload/version/import defaults as needed;
- make automatic backup request a debounced `AutoBackupScheduler.requestBackup()`
  after the successful durable mutation (normally at the repository/persistence
  boundary so every caller is covered);
- add/extend a round-trip or restore regression test for the new state;
- document any deliberate exclusion. Device-bound secrets/credentials, backup
  password/folder permissions, downloaded local-model binaries, and caches are not
  backup payload data.
- after a successful import, automatic backup must represent the restored state too.

A feature is not complete merely because its Room migration is correct: its new
state must survive export -> app-data wipe/reinstall -> import.

## CI artifact promotion

PR verification builds the synthetic merge result and produces the unsigned
release/R8 candidate. When a PR merges, CI should promote/sign those exact bytes
only when its successful same-repository producer, exact PR head, build-source
fingerprint, planned version, baked-input fingerprint and APK checksum match.
Documentation outside shipped assets may differ; build inputs may not. Otherwise
it must fall back to a full cached rebuild and verification. Do not restore an unconditional duplicate
post-merge Gradle build.

## Release/versioning convention

Normal product releases are created automatically when a non-docs PR merges to
`main`. PR verification builds the exact semantic version that will be released,
and post-merge promotion signs/reuses that candidate when source + planned version
still match.

Version bump rules:
- `release:major`, `release:minor`, or `release:patch` labels explicitly override.
  A PR-body line `Release-Bump: major|minor|patch` is the equivalent override when
  those labels are not present.
- Otherwise a conventional breaking title (`type!:`) or `BREAKING CHANGE:` body
  marker is major.
- `feat:` is minor.
- Everything else (fix/refactor/test/docs/build/ci/dependency maintenance) is patch.
- Bump from the highest existing `vX.Y.Z` tag. Only a repository with no semantic
  history at all falls back to `v0.1.0`; never reset Petu's existing version line.
- Do not use changed-line counts as a SemVer signal: compatibility/product impact is
  what determines major/minor/patch.

Every non-doc PR should keep its `## Release notes` section brief and concrete:
features added, bugs fixed, and meaningful dependency/runtime upgrades. The merge
workflow publishes that section into the semantic `v*` GitHub Release (falling back
to the PR's What changed/Summary only when Release notes is blank). Avoid release
bodies that merely repeat the PR title.

Dependabot version updates are intentionally configured as one weekly
multi-ecosystem roll-up PR covering both Gradle and GitHub Actions. Do not split
routine version bumps back into one PR per dependency unless a specific dependency
needs isolation for debugging or security urgency.

## Working the roadmap

- `docs/super-app/05-roadmap.md` is the phase plan; `PROGRESS.md` tracks what's
  actually landed. Update `PROGRESS.md` in the **same PR** as the code it
  describes, not as a separate follow-up docs-only PR — otherwise the tracker
  drifts out of sync with what's actually merged, and it splits review across
  two PRs for one logical change.
- While a phase/sub-slice's PR is still open, keep pushing follow-up commits to
  that same branch/PR instead of opening a new one for every increment. Open a
  new PR when starting a genuinely new slice, or once the current one has
  merged — not for every small addition within one still-open unit of work.
- Phases (and PRs within a phase) should be **behavior-preserving** unless the
  roadmap explicitly says otherwise for that phase. Don't mix a refactor with a
  new feature in the same PR.
- When a phase is large (P4 has been: contract module, type-safe nav, mini-app
  wiring, Fitbit extraction, physical module move), split it into a stack of small
  PRs, each buildable and reviewable on its own. This has consistently worked better
  than one big PR — do it by default, not just when asked.
- Flag in the PR description anything that needs a **real on-device test** and can't
  be verified by CI alone (AI provider calls, OAuth flows, navigation changes,
  anything hitting a real external API). Don't merge those yourself — wait for
  confirmation.
  - Exception: when the user explicitly asks for an autonomous merge-and-continue run
    ("merge on CI regardless", "run the roadmap unattended"), that's a deliberate,
    one-time override for that run — merge on CI-green without waiting, and keep
    moving to the next phase without pausing between them. It does not change the
    default above. Outside of an explicitly-requested autonomous run, still flag and
    wait, even if a previous run merged without one.
- Don't add contract fields, abstractions, or dependencies for a phase that hasn't
  arrived yet (e.g. don't wire `WorkManager`/permissions/notifications into
  `:core:miniapp` until a phase actually needs them). Optional fields with sane
  defaults can be added later without breaking anything — that's cheaper than
  guessing the shape now.

## Parallel sessions

Most of this repo has been built by one continuously-running session working the
roadmap sequentially — that's a habit, not a constraint. `05-roadmap.md`'s
"Parallelization" note already lays out the rule: once a phase's `:core:*`
dependencies are actually merged (check `PROGRESS.md`, not just the roadmap doc),
independent `:feature:*` phases have no cross-dependency (rule 1, `00-overview.md`)
and can be handed to separate sessions/agents at the same time, each on its own
branch.

When more than one session is running at once:
- Give each one `AGENTS.md` + `PROGRESS.md` + the relevant `04-feature-specs/*.md`
  to start from — that's the full context handoff; no shared conversation history
  needed.
- Don't let a parallel session touch `settings.gradle.kts`'s `include(...)` or
  `app/build.gradle.kts`'s `implementation(project(...))`. Land the module fully in
  its own PR first; add those two registration lines as a separate, quick step once
  its CI is green. That's the only real shared-file collision between independent
  phases.
- `PROGRESS.md` is the other file every phase touches. Conflicts there are usually
  a trivial rebase (it's append-mostly, one row per phase), but confirm a phase's
  prerequisites are actually merged, not just in-progress, before starting a second
  session on top of it.
- The win is overlapping CI round-trips across independent features, not making any
  one feature build faster — CI is still the only build oracle (see above), so each
  session still pays its own several-minute feedback loop per push.

## Shipped mini-app scope (owner decision 2026-10-07)

Ship only Nutrition, Spends and Period. Todo, Notes and Net Worth/Investments were
removed completely, superseding the former keep-hidden-modules policy. Do not
restore their build edges, source, routes, listeners, workers or backup contributors
based on historical docs. Upgrade cleanup deletes only the known retired stores/sidecars
and consent files, preserves retained data and requests backup after deletion. Old identifiers may remain solely for upgrade cleanup and
old-backup compatibility tests; imports ignore unregistered domains. Verify all
remaining modules, rather than disabling any retained tests for CI savings.

## Runtime dependency compatibility

For native/runtime-heavy libraries such as LiteRT-LM, do not treat compile-green as
sufficient when bumping versions. Inspect the artifact's declared runtime
dependencies in the same PR and align any explicitly pinned Kotlin/coroutines/native
runtime versions. Keep a small regression test for any ABI that has previously
failed on-device; a `NoSuchMethodError`/linkage crash is a dependency-graph bug,
not a network/model-download failure.

## Delegating research to a background agent

Claude Code sessions already default to spawning a subagent (Explore for a pure
lookup, general-purpose for broader multi-step research) once a research task
would take more than a few file reads/greps, to keep the main thread's context
free for the actual roadmap work. In this repo, delegate by default rather than
inlining it for:
- Toolchain/dependency compatibility questions (e.g. "does litertlm-android
  0.14.0 support X", "what does AGP 9's new DSL change") — exactly the kind of
  investigation that produced the P8 toolchain findings in `PROGRESS.md`.
- Reconstructing why something is the way it is from `PROGRESS.md`/`LEARNINGS.md`/
  git history, when the answer isn't already in the doc you're reading.
- Searching for every usage of a pattern before changing it repo-wide (e.g. every
  `BaseViewModel` holdout, every hardcoded dependency version).
Keep it inline (don't delegate) for a targeted single-file read or a lookup you
already know the answer's location for — the point is protecting context on
genuinely open-ended digging, not adding ceremony to quick checks.

## Docs

- `docs/super-app/*.md` are living specs, not a one-time planning artifact. If an
  implementation deviates from what a doc says (and the deviation is real, not a
  typo), update the doc in the same PR.
- Prefer updating an existing doc over creating a new one. This repo already has a
  `docs/migration/` folder from an earlier, abandoned React Native exploration —
  don't repeat that pattern of parallel, drifting doc trees.
