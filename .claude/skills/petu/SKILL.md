---
name: petu
description: Workflow playbook for working on the Petu Android super-app repo (krishna15898/Petu) — the decision procedure for using Claude Code well on this specific codebase, layered on top of AGENTS.md's standing rules. Covers what to read before touching anything (including how to answer "what's next"/"what's the status" questions), whether a task is one session's job or safe to split across parallel sessions, when to delegate research to a background subagent instead of burning the main thread's context, and how to land work once you start it. Trigger this whenever picking up roadmap work, starting or resuming a mini-app phase (nutrition/finance/period), the user asks "what's next"/"what should I work on"/"where did we leave off"/"what's the status of Petu", deciding between one session or several for a batch of work, investigating a toolchain or dependency question in this repo, or on any request like "work on Petu," "continue the roadmap," "let's do the next phase," "what should I parallelize" — not only when the skill is named explicitly.
---

# Petu development playbook

## 0. The mandatory change loop

Use `TESTING.md` for the minimal distinct-behavior regression/phone-check matrix.
Keep `docs/threat-model.md` current when a trust boundary changes; accepted owner
exceptions must inform security review rather than silently changing product policy.
Bound test parallelism to the existing runner budget before adding runners; measure
suite durations as well as compilation/setup and total runner-minutes.

For **any** Petu change, not only roadmap phases:

1. Read `AGENTS.md`, this skill, current `PROGRESS.md`, and relevant feature/ADR docs.
2. Check live branch/PR/main state before trusting a hand-written status note.
3. Trace the production path end-to-end before editing: caller -> state/repository ->
   persistence/network/runtime -> backup/import -> tests.
4. Write down the invariants the change must preserve, then implement the smallest
   coherent change across every affected layer.
5. Run the fastest verification first, then the full CI gate; diagnose the exact
   failing step rather than patching around a red check. If a GitHub Actions job has
   no steps, no runner (`runner_id: 0`), and ends almost immediately, treat that as
   runner/account infrastructure until proven otherwise. Cross-check an unrelated
   workflow on the same commit; if it has the same zero-step failure, application
   code did not run and cannot be the cause.
6. Before finishing, run the **future-agent retention test**: would a fresh agent
   likely repeat a mistake, violate a user preference, or lose an architectural/
   workflow decision if this fact is not documented? If yes, update the durable docs
   in the same PR. Cross-cutting rules go to `AGENTS.md`; workflow procedure belongs
   here; architecture in ADR/shared-infra; feature behavior in the feature spec;
   current state in `PROGRESS.md`; measured workflow improvements in `LEARNINGS.md`.
7. Poll review comments/unresolved threads during CI/review and after each push.
   Implement relevant findings, verify the latest head, resolve satisfied threads,
   and repeat before finishing. Promote accepted generic feedback to AGENTS.md,
   this skill and applicable durable docs. A conflict with saved instructions needs
   an owner choice before implementing that feedback; keep independent work moving.
8. Default to draft/local work to conserve the owner's free Actions minutes.
   Finish the planned batch and resolve main conflicts, run local preflight/useful
   tests, then push once and mark ready. Return to draft/cancel the older PR run
   before another development batch; batch compatible review fixes rather than
   pushing each edit. Polling comments is read-only and does not justify new CI.
   Keep full latest-head CI at readiness and main promotion; do not cancel main
   publication. Measure total runner-minutes, not only parallel wall-clock time.
9. Do not declare done until the latest branch head has the required green checks,
   except when an external GitHub/runner/account condition prevents jobs from
   starting; in that case report the external blocker explicitly and do not pretend
   it is a code-green result.

When this process itself changes, update both this skill and the matching standing
rule in `AGENTS.md` so future agents receive the new workflow automatically.

Petu already has three living docs that are the actual source of truth — this
skill does not repeat their content, it tells you which one to reach for and
when. If this skill and one of those docs ever disagree, the doc wins; come
back and fix this skill.

- **`AGENTS.md`** — standing rules: module conventions, CI-is-the-only-oracle,
  PR slicing, docs-in-the-same-PR, parallel-session mechanics, research
  delegation.
- **`docs/super-app/PROGRESS.md`** — what's actually landed vs. still open.
  The "In progress" and "Remaining" sections are the real backlog; the
  roadmap doc below is the plan, this is the ground truth.
- **`docs/super-app/05-roadmap.md`** — the phase plan, including the
  "Parallelization" note this skill's second step leans on.

This is a pre-launch side project (`AGENTS.md`'s own framing) — use this skill
to move faster and avoid re-deriving things that are already settled, not to
add ceremony. If a step below feels like overhead for a one-line fix, skip it;
it exists for the "pick up a chunk of roadmap work" case.

Fail fast means retain the input, surface a useful error, and provide explicit
user retry. Credential renewal before a later attempt is allowed; replaying a
failed request is not. Keep HTTP/stream quota guidance consistent and failures
isolated to the item that failed. Preserve remote-operation retry handles until
success, including local records needed to retry failed synced-item deletion. Failure
gates must survive process restart; explicit Retry alone clears them. Inspect HTTP
status before decoding error bodies when the client does not throw on non-success.

For UI work, survey same-purpose controls across the shell and retained mini-apps
before editing. Reuse the component matrix in `03-shared-infra.md` §3; do not add
screen-local dropdowns, calendar dialogs, bare text actions or duplicate IME inset
ownership. Check selected-model capabilities and billing invariants separately from
visual changes. Current owner preference removes ChatGPT account sign-in from UI;
API-key use requires an explicit model selection. Compile/API checks do not prove
native photo inference or phone keyboard geometry; report those checks accurately.
For capability changes, trace and test the actual feature request shape, including
image-only Nutrition payloads with system instructions, not only mixed text/image fixtures.
When replacing compact controls with shared buttons, account for padding/icon widths;
use wrapping groups for narrow screens and long localized/large-font labels.

## 1. Before you touch anything (also: how to answer "what's next")

Read `AGENTS.md`, then `PROGRESS.md`'s "In progress"/"Remaining" sections,
then the relevant phase in `05-roadmap.md`. This takes a couple minutes and
replaces re-deriving architecture decisions from source, or worse, redoing
work someone already flagged as blocked for a reason (an unconfirmed package
id, a missing on-device pass, a real toolchain constraint). If the task
touches a specific mini-app, also skim its `docs/super-app/04-feature-specs/*.md`.

`PROGRESS.md` is the ground truth for *intent*, but it's hand-updated and can
lag `main` by a commit or two right after something merges — it's happened
before (an entry describing a PR as "not yet opened" after that PR had
already merged). If what you're about to do hinges on whether something
specific actually landed, check live state rather than trusting the doc alone:

- `git status` / `git branch --show-current` / `git log --oneline -10` on the
  current branch - does it match what PROGRESS.md's "In progress" section
  describes, or has more landed since the doc was last updated?
- If there's a designated feature branch for ongoing work, check whether its
  last PR already merged (GitHub MCP `pull_request_read` with method
  `get_check_runs` - not the legacy `get_status` method, which has been
  observed reporting "pending" on CI that had actually already succeeded). A
  merged PR means that branch's prior history is done - follow-up work
  restarts the branch from the latest default branch rather than stacking new
  commits on already-merged history (`AGENTS.md`'s git workflow section has
  the exact commands - check first whether the branch tip is already an
  ancestor of the latest default branch, since if so no restart is actually
  needed, just fast-forward and carry on).
- Any open PR still awaiting CI or review right now?

If the question is "why is this specific, recent thing the way it is" rather
than "what's the overall state," the commit that introduced it is often the
richer source — `PROGRESS.md`'s entries are compressed summaries (and can
even get silently truncated if you `grep` the file instead of reading it,
since some lines are very long), while `git show` on the actual commit has
the full reasoning.

**When the trigger is literally a "what's next"/"what's the status" question**,
this step *is* the answer — report it back rather than silently absorbing it
and moving on to unrelated work. Keep the report proportional to what actually
changed: a repo mid-feature with one open PR needs a short, specific answer,
not a full re-summary of the roadmap. A few lines on where things stand, then
a concrete recommendation - the single obvious next step if there is one, or
a short list of independent candidates if a few equally-valid options exist.
Name anything that's blocked and on what, rather than silently omitting it.

## 2. Is this one session's job, or several?

Default assumption: sequential, one session — most Petu work is a dependency
chain within a phase (schema → UI → backup contributor), and splitting a
chain across sessions just adds handoff overhead with no parallelism to gain.

Reach for a second, parallel session only when both hold:
- The work splits into genuinely independent `:feature:*` phases (no
  cross-feature dependency, per `00-overview.md` rule 1 — e.g. Nutrition vs. Spends
  vs. Period, not "schema for X" vs. "UI for X").
- Every `:core:*` module each phase needs is actually **merged**, not just
  in-progress — check `PROGRESS.md`, the roadmap doc's phase list is the plan,
  not the current state.

If both hold, follow `AGENTS.md`'s "Parallel sessions" section for the
mechanics (what context to hand each session, and the two shared build files
— `settings.gradle.kts`/`app/build.gradle.kts` — to keep out of parallel
branches until a module's own CI is green). The payoff is overlapping CI
round-trips across features, not making any single feature land faster — see
step 4.

Two things this test doesn't cover on its own, worth checking by hand:
- **A `:core:*`-only slice (e.g. leftover P8 output-strategy work) can pair
  with an unrelated `:feature:*` phase** the same way two feature phases
  pair — the criterion above is written around feature-vs-feature examples,
  but the actual requirement (no cross-dependency, deps already merged)
  applies just as well here.
- **"On-device verification" is not a second coding session's workload.** No
  sandbox in this repo has a device or emulator (`AGENTS.md`), so a phase
  whose only remaining item is an on-device pass isn't something a second
  Claude session can execute regardless of how cleanly it scores against the
  criteria above — that pass is the owner's own task. A second session's real
  role there is at most prepping the verification checklist beforehand or
  fixing whatever bugs the pass turns up afterward, not running the pass
  itself. And within one feature module, sub-phases (a bugfix slice vs. a new
  slice, both in `:feature:finance`, say) are far more likely to touch the
  same files than two different modules are — treat those as sequential by
  default even when they're numbered as separate phases.

## 3. Research: main thread, or a background agent?

Before inlining an open-ended investigation, ask whether it's a lookup with a
known destination (read this one file, check this one setting) or genuinely
open-ended digging. For the latter — the kind that produced the P8 toolchain
findings in `PROGRESS.md`, or "where else does this pattern show up" before a
repo-wide change — delegate to a background Explore/general-purpose subagent
instead of spending the main session's context on it. `AGENTS.md`'s
"Delegating research to a background agent" section has the concrete examples
for this repo. The main thread is carrying the roadmap's accumulated context;
protect it for the work that actually needs continuity.

**If the task is pure investigation with no code change at the end of it**
(e.g. "should we drop this guard now," "is there a newer version of X"),
steps 4 and 5 below mostly don't apply — skip to recording the conclusion.
Write the answer down somewhere durable even when it's "no, don't do this" or
"still blocked" — a line in `PROGRESS.md` or whichever doc raised the
question in the first place. A negative result with no PR to carry it is the
easiest kind of finding to lose, and the next session (or you, in six months)
will otherwise re-run the same investigation from scratch.

The owner's 2026-10-07 scope removes Todo, Notes and Net Worth entirely; only
Nutrition, Spends and Period ship. Historical phase/docs references do not authorize
restoring retired modules. Retain upgrade cleanup and old-backup compatibility.

## 4. Once you're building (skip if step 3 already ended the task)

- Standard hosted x64 (`ubuntu-24.04`) is the active Actions runner. Follow
  `.github/AGENTS.md` and `docs/super-app/CI-AUDIT-2026-10.md`; the legacy
  `PETU_RUNNER=codespace` variable no longer switches runner routing.
- A zero-step, zero-runner failure is an external Actions/account condition.
  Check a separate managed workflow before changing source. A quota reset is not
  proven until GitHub allocates a runner; do not repeatedly push speculative fixes.
- If Actions itself remains unavailable, use `bash scripts/codespaces-verify.sh`
  and describe it as local CI-equivalent verification, never "CI green."
- Once a runner executes, own the routine failure loop: read the actual
  compile/test/R8 report, patch the root cause, push, and rerun until the latest
  PR head passes. Do not stop and ask the owner to fix routine lint/compiler errors.
- Hosted lint is disabled by owner preference. Run `bash scripts/lint.sh` locally
  when useful. CI runs all module unit tests alongside debug/androidTest/release-R8
  builds; `verify-pr` requires both jobs. Do not restore a serial preflight or lint
  dependency in the hosted gate. See `.github/AGENTS.md` for cache ownership.
- Configuration-cache problems must fail. Verify actual reuse and invalidation;
  `ciUnitTest` also runs build-logic cache/guard regressions. CI version providers
  remain lazy; artifact checks require both APKs to match the planned version.
  Persistent hosted state needs the dedicated encryption secret, never a cached
  default keystore. Dependency submission runs separately with configuration
  caching disabled, restricted to main dependency/build-input changes.
- Repository Administration/Variables/billing settings are outside source commits
  and may be unavailable to integration tokens. Do not claim to have changed them
  through workflow edits.
- Treat the latest real hosted Actions run as the normal build oracle
  (`AGENTS.md`); keep manual fallback verification clearly distinguished.
- Slice the phase into small, independently-buildable PRs rather than one
  large diff — this has consistently worked better here (see `AGENTS.md`'s
  "Working the roadmap"), and it's what makes step 2's parallelization safe in
  the first place: small PRs are what keeps the shared-file collision to two
  lines.
- Flag anything needing a real on-device pass instead of merging it yourself
  — AI provider calls, OAuth, navigation, anything hitting a live external
  API — unless the user has explicitly authorized an autonomous
  merge-on-CI-green run for this session. That authorization is scoped to the
  run it was given for, not a standing default.

## 5. Landing it

- Update `PROGRESS.md` in the same PR as the code, not a follow-up docs PR —
  otherwise the tracker drifts from what's actually merged.
- If the change is a real, measured improvement to the build/dev-loop itself
  (CI time, tooling, sandbox workflow) rather than app functionality, log it
  in `docs/super-app/LEARNINGS.md` in the same PR, with the before/after
  numbers when you have them — an estimate is worth less than one real CI run.
- If you notice a recurring preference or workflow decision get made during
  the session that isn't captured in `AGENTS.md` yet, add it there in the same
  PR (that's `AGENTS.md`'s own standing instruction — this skill just makes
  sure you don't forget to check).
